package com.example.service

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.OsConstants
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.StillnessApplication
import com.example.domain.WebMonitorCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InterruptedIOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/**
 * Local on-device DNS-only VpnService that filters blocked/timed website domains
 * without Accessibility permissions, keeping payment and banking apps untouched.
 * Only virtual DNS + known public DNS resolver IPs are routed through the TUN interface.
 */
class WebGuardVpnService : VpnService() {

    companion object {
        private const val ACTION_STOP = "com.example.action.STOP_WEB_VPN"
        private const val TUN_IPV4_ADDRESS = "10.111.222.1"
        private const val TUN_IPV4_DNS = "10.111.222.2"
        private const val TUN_IPV6_ADDRESS = "fd00:1:fd00::1"
        private const val TUN_IPV6_DNS = "fd00:1:fd00::2"
        private const val TIMED_DOMAIN_MAX_TTL_SECONDS = 15
        private const val UPSTREAM_TIMEOUT_MS = 1200
        private const val DNS_CACHE_TTL_MS = 5_000L
        private const val FIREFOX_DOH_CANARY_DOMAIN = "use-application-dns.net"

        private val PUBLIC_IPV4_DNS_ROUTES = listOf(
            "1.1.1.1",
            "1.0.0.1",
            "8.8.8.8",
            "8.8.4.4",
            "9.9.9.9",
            "149.112.112.112",
            "208.67.222.222",
            "208.67.220.220",
            "94.140.14.14",
            "94.140.15.15"
        )

        private val PUBLIC_IPV6_DNS_ROUTES = listOf(
            "2606:4700:4700::1111",
            "2606:4700:4700::1001",
            "2001:4860:4860::8888",
            "2001:4860:4860::8844",
            "2620:fe::fe",
            "2620:fe::9"
        )

        private val DISALLOWED_PAYMENT_PACKAGES = listOf(
            "com.google.android.apps.nbu.paisa.user",
            "com.google.android.apps.walletnfcrel"
        )

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var isTunnelLoopAlive: Boolean = false
            private set

        fun isVpnConsentGranted(context: Context): Boolean {
            return prepare(context) == null
        }

        fun syncState(context: Context, isWebGuardEnabled: Boolean) {
            if (isWebGuardEnabled && isVpnConsentGranted(context)) {
                val intent = Intent(context, WebGuardVpnService::class.java)
                runCatching { ContextCompat.startForegroundService(context, intent) }
            } else {
                val stopIntent = Intent(context, WebGuardVpnService::class.java).apply {
                    action = ACTION_STOP
                }
                if (isRunning) {
                    runCatching { context.startService(stopIntent) }
                } else {
                    runCatching { context.stopService(Intent(context, WebGuardVpnService::class.java)) }
                }
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunnelJob: Job? = null
    private var vpnInterface: ParcelFileDescriptor? = null
    private val tunWriteLock = Any()
    private val tunnelLifecycleLock = Any()

    @Volatile
    private var currentTunnelHasIpv6: Boolean = false

    @Volatile
    private var cachedUpstreamDns: List<InetAddress> = emptyList()

    @Volatile
    private var cachedUpstreamAtMs: Long = 0L

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            teardownTunnel()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        if (!startForegroundCompat()) {
            stopSelf()
            return START_NOT_STICKY
        }
        synchronized(tunnelLifecycleLock) {
            if (vpnInterface == null || tunnelJob?.isActive != true || !isTunnelLoopAlive) {
                teardownTunnelInternal()
                establishAndRunTunnel()
            } else {
                refreshPrivateDnsStatus()
            }
        }
        registerNetworkObserver()
        return START_STICKY
    }

    override fun onRevoke() {
        val app = application as StillnessApplication
        serviceScope.launch {
            runCatching { app.settingsRepository.setWebGuardEnabled(false) }
        }
        teardownTunnel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        unregisterNetworkObserver()
        teardownTunnel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat(): Boolean {
        val app = application as StillnessApplication
        val notification = app.notificationHelper.buildWebShieldNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        return runCatching {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.WEB_SHIELD_NOTIFICATION_ID,
                notification,
                fgsType
            )
            true
        }.getOrDefault(false)
    }

    private fun establishAndRunTunnel() {
        val enableIpv6 = hasUnderlyingIpv6Connectivity()
        currentTunnelHasIpv6 = enableIpv6
        cachedUpstreamDns = emptyList()
        cachedUpstreamAtMs = 0L

        val builder = Builder()
            .setSession("Stillness Web Shield")
            .setMtu(1500)
            .setBlocking(true)
            .addAddress(TUN_IPV4_ADDRESS, 32)
            .addDnsServer(TUN_IPV4_DNS)
            .addRoute(TUN_IPV4_DNS, 32)

        for (resolverIp in PUBLIC_IPV4_DNS_ROUTES) {
            runCatching { builder.addRoute(resolverIp, 32) }
        }

        if (enableIpv6) {
            builder
                .addAddress(TUN_IPV6_ADDRESS, 128)
                .addDnsServer(TUN_IPV6_DNS)
                .addRoute(TUN_IPV6_DNS, 128)
            for (resolverIp6 in PUBLIC_IPV6_DNS_ROUTES) {
                runCatching { builder.addRoute(resolverIp6, 128) }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        runCatching { builder.addDisallowedApplication(packageName) }
        for (paymentPkg in DISALLOWED_PAYMENT_PACKAGES) {
            runCatching { builder.addDisallowedApplication(paymentPkg) }
        }

        val pfd = runCatching { builder.establish() }.getOrNull()
        val app = application as StillnessApplication
        if (pfd == null) {
            isRunning = false
            isTunnelLoopAlive = false
            app.webCoordinator.setVpnRunning(false)
            stopSelf()
            return
        }

        runCatching { setUnderlyingNetworks(null) }
        vpnInterface = pfd
        isRunning = true
        isTunnelLoopAlive = true
        app.webCoordinator.setVpnRunning(true)
        refreshPrivateDnsStatus()

        tunnelJob?.cancel()
        tunnelJob = serviceScope.launch {
            val input = FileInputStream(pfd.fileDescriptor)
            val output = FileOutputStream(pfd.fileDescriptor)
            val buffer = ByteArray(4096)

            try {
                while (isRunning) {
                    val length = try {
                        input.read(buffer)
                    } catch (e: Throwable) {
                        if (isRunning && isTransientReadError(e)) {
                            delay(10L)
                            continue
                        }
                        throw e
                    }
                    if (length < 0) break
                    if (length == 0) continue

                    val packetCopy = buffer.copyOf(length)
                    launch {
                        handleTunPacket(packetCopy, length, output)
                    }
                }
            } catch (_: Throwable) {
                // Expected when VPN FD closes on stop/revoke
            } finally {
                isTunnelLoopAlive = false
                if (vpnInterface === pfd) {
                    isRunning = false
                    app.webCoordinator.setVpnRunning(false)
                }
            }
        }
    }

    private fun isTransientReadError(error: Throwable): Boolean {
        if (error is InterruptedIOException) return true
        var cause: Throwable? = error
        while (cause != null) {
            if (cause is ErrnoException) {
                val errno = cause.errno
                if (errno == OsConstants.EAGAIN || errno == OsConstants.EINTR) {
                    return true
                }
            }
            cause = cause.cause
        }
        return false
    }

    private fun handleTunPacket(
        packet: ByteArray,
        length: Int,
        output: FileOutputStream
    ) {
        // Reject DoT/DoH TCP attempts immediately so Android/Chrome fall back to UDP/53
        val tcpRst = DnsPacketCodec.buildTcpRstIfApplicable(packet, length)
        if (tcpRst != null) {
            writePacket(output, tcpRst)
            return
        }

        val parsed = DnsPacketCodec.parseUdpDnsPacket(packet, length) ?: return
        val coordinator = (application as StillnessApplication).webCoordinator
        coordinator.recordQueryProcessed()

        val responseDns: ByteArray = if (parsed.queryDomain == FIREFOX_DOH_CANARY_DOMAIN) {
            DnsPacketCodec.buildNxDomainDnsPayload(
                queryPayload = parsed.dnsPayload,
                questionEndOffset = parsed.questionEndOffset
            )
        } else {
                    val decision = coordinator.evaluateDomainQuery(parsed.queryDomain)
                    when (decision) {
                        WebMonitorCoordinator.DomainDecision.BLOCK -> {
                            DnsPacketCodec.buildNxDomainDnsPayload(
                                queryPayload = parsed.dnsPayload,
                                questionEndOffset = parsed.questionEndOffset
                            )
                        }
                        WebMonitorCoordinator.DomainDecision.ALLOW,
                        WebMonitorCoordinator.DomainDecision.ALLOW_TIMED -> {
                            val upstreamReply = forwardDnsQuery(parsed.dnsPayload)
                                ?: DnsPacketCodec.buildServFailDnsPayload(
                                    queryPayload = parsed.dnsPayload,
                                    questionEndOffset = parsed.questionEndOffset
                                )
                            if (decision == WebMonitorCoordinator.DomainDecision.ALLOW_TIMED) {
                                DnsPacketCodec.clampDnsResponseTtl(upstreamReply, TIMED_DOMAIN_MAX_TTL_SECONDS)
                            } else {
                                upstreamReply
                            }
                        }
                    }
        }

        val responsePacket = DnsPacketCodec.wrapUdpResponse(parsed, responseDns)
        writePacket(output, responsePacket)
    }

    private fun writePacket(output: FileOutputStream, responsePacket: ByteArray) {
        synchronized(tunWriteLock) {
            runCatching {
                output.write(responsePacket)
                output.flush()
            }
        }
    }

    private fun forwardDnsQuery(dnsQuery: ByteArray): ByteArray? {
        val dnsServers = getUpstreamDnsCached()
        for (server in dnsServers) {
            val reply = querySingleUpstream(server, dnsQuery)
            if (reply != null) return reply
        }
        return null
    }

    private fun querySingleUpstream(server: InetAddress, dnsQuery: ByteArray): ByteArray? {
        return runCatching {
            DatagramSocket().use { socket ->
                protect(socket)
                socket.soTimeout = UPSTREAM_TIMEOUT_MS
                val outPacket = DatagramPacket(dnsQuery, dnsQuery.size, server, 53)
                socket.send(outPacket)

                val receiveBuffer = ByteArray(2048)
                val inPacket = DatagramPacket(receiveBuffer, receiveBuffer.size)
                socket.receive(inPacket)
                receiveBuffer.copyOf(inPacket.length)
            }
        }.getOrNull()
    }

    private fun getUpstreamDnsCached(): List<InetAddress> {
        val now = System.currentTimeMillis()
        val existing = cachedUpstreamDns
        if (existing.isNotEmpty() && (now - cachedUpstreamAtMs) < DNS_CACHE_TTL_MS) {
            return existing
        }
        val discovered = discoverUpstreamDns()
        cachedUpstreamDns = discovered
        cachedUpstreamAtMs = now
        return discovered
    }

    private fun discoverUpstreamDns(): List<InetAddress> {
        val activeV4 = ArrayList<InetAddress>(3)
        val activeV6 = ArrayList<InetAddress>(3)
        val otherV4 = ArrayList<InetAddress>(3)
        val otherV6 = ArrayList<InetAddress>(3)
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm != null) {
            val activeNet = cm.activeNetwork
            @Suppress("DEPRECATION")
            val networks = cm.allNetworks
            for (network in networks) {
                val caps = cm.getNetworkCapabilities(network) ?: continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
                val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                val linkProps = cm.getLinkProperties(network) ?: continue
                val isPreferred = (network == activeNet) || validated
                for (dns in linkProps.dnsServers) {
                    if (dns.isLoopbackAddress) continue
                    if (dns is Inet4Address) {
                        if (isPreferred) activeV4.add(dns) else otherV4.add(dns)
                    } else if (dns is Inet6Address) {
                        if (isPreferred) activeV6.add(dns) else otherV6.add(dns)
                    }
                }
            }
        }
        val result = ArrayList<InetAddress>(10)
        result.addAll(activeV4)
        runCatching { result.add(InetAddress.getByName("1.1.1.1")) }
        runCatching { result.add(InetAddress.getByName("8.8.8.8")) }
        result.addAll(otherV4)
        if (currentTunnelHasIpv6) {
            result.addAll(activeV6)
            result.addAll(otherV6)
            runCatching { result.add(InetAddress.getByName("2606:4700:4700::1111")) }
            runCatching { result.add(InetAddress.getByName("2001:4860:4860::8888")) }
        }
        return result.distinct()
    }

    private fun hasUnderlyingIpv6Connectivity(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        @Suppress("DEPRECATION")
        for (network in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(network) ?: continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
            val linkProps = cm.getLinkProperties(network) ?: continue
            val hasGlobalV6Addr = linkProps.linkAddresses.any { linkAddr ->
                val addr = linkAddr.address
                addr is Inet6Address && !addr.isLinkLocalAddress && !addr.isLoopbackAddress
            }
            val hasV6Dns = linkProps.dnsServers.any { dns ->
                dns is Inet6Address && !dns.isLinkLocalAddress && !dns.isLoopbackAddress
            }
            if (hasGlobalV6Addr && hasV6Dns) return true
        }
        return false
    }

    private fun registerNetworkObserver() {
        if (networkCallback != null) return
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                onUnderlyingNetworkChanged()
            }

            override fun onLost(network: Network) {
                onUnderlyingNetworkChanged()
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                onUnderlyingNetworkChanged()
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }
    }

    private fun unregisterNetworkObserver() {
        val cb = networkCallback ?: return
        networkCallback = null
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    private fun onUnderlyingNetworkChanged() {
        cachedUpstreamDns = emptyList()
        cachedUpstreamAtMs = 0L
        runCatching { setUnderlyingNetworks(null) }
        refreshPrivateDnsStatus()

        if (!isRunning) return
        val ipv6Now = hasUnderlyingIpv6Connectivity()
        if (ipv6Now != currentTunnelHasIpv6) {
            serviceScope.launch {
                synchronized(tunnelLifecycleLock) {
                    if (isRunning && ipv6Now != currentTunnelHasIpv6) {
                        teardownTunnelInternal()
                        establishAndRunTunnel()
                    }
                }
            }
        }
    }

    private fun refreshPrivateDnsStatus() {
        val coordinator = (application as StillnessApplication).webCoordinator
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            coordinator.updateNetworkDnsStatus(isPrivateDnsActive = false, serverName = null)
            return
        }
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            coordinator.updateNetworkDnsStatus(isPrivateDnsActive = false, serverName = null)
            return
        }

        var privateActive = false
        var serverName: String? = null
        val candidateNetworks = buildList {
            cm.activeNetwork?.let { add(it) }
            @Suppress("DEPRECATION")
            cm.allNetworks.forEach { add(it) }
        }.distinct()

        for (network in candidateNetworks) {
            val caps = cm.getNetworkCapabilities(network) ?: continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
            val lp = cm.getLinkProperties(network) ?: continue
            if (lp.isPrivateDnsActive || !lp.privateDnsServerName.isNullOrBlank()) {
                privateActive = lp.isPrivateDnsActive
                serverName = lp.privateDnsServerName
                break
            }
        }
        coordinator.updateNetworkDnsStatus(isPrivateDnsActive = privateActive, serverName = serverName)
    }

    private fun teardownTunnel() {
        synchronized(tunnelLifecycleLock) {
            teardownTunnelInternal()
        }
    }

    private fun teardownTunnelInternal() {
        isRunning = false
        isTunnelLoopAlive = false
        tunnelJob?.cancel()
        tunnelJob = null
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        (application as StillnessApplication).webCoordinator.setVpnRunning(false)
    }
}
