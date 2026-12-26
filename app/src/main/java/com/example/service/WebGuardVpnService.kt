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
import android.util.Log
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
import java.util.concurrent.Semaphore

/**
 * Local on-device DNS-only VpnService that filters blocked/timed website domains
 * without Accessibility permissions, keeping payment and banking apps untouched.
 * Only virtual DNS + known public DNS resolver IPs are routed through the TUN interface.
 */
class WebGuardVpnService : VpnService() {

    companion object {
        private const val TAG = "WebGuardVpnService"
        private const val ACTION_STOP = "com.example.action.STOP_WEB_VPN"
        private const val ACTION_REFRESH = "com.example.action.REFRESH_WEB_VPN"
        private const val TUN_IPV4_ADDRESS = "10.111.222.1"
        private const val TUN_IPV4_DNS = "10.111.222.2"
        private const val TUN_IPV6_ADDRESS = "fd00:1:fd00::1"
        private const val TUN_IPV6_DNS = "fd00:1:fd00::2"
        private const val TIMED_DOMAIN_MAX_TTL_SECONDS = 15
        private const val UPSTREAM_TIMEOUT_MS = 1200
        private const val DNS_CACHE_TTL_MS = 5_000L
        private const val MAX_CONCURRENT_PACKET_TASKS = 64

        internal val DOH_CANARY_AND_BOOTSTRAP_DOMAINS = setOf(
            "use-application-dns.net",
            "_dns.resolver.arpa",
            "dns.google",
            "dns.google.com",
            "cloudflare-dns.com",
            "chrome.cloudflare-dns.com",
            "mozilla.cloudflare-dns.com",
            "security.cloudflare-dns.com",
            "family.cloudflare-dns.com",
            "one.one.one.one",
            "1dot1dot1dot1.cloudflare-dns.com",
            "dns.quad9.net",
            "dns9.quad9.net",
            "dns10.quad9.net",
            "dns11.quad9.net",
            "doh.opendns.com",
            "dns.opendns.com",
            "doh.familyshield.opendns.com",
            "dns.adguard.com",
            "dns.adguard-dns.com",
            "family.adguard-dns.com",
            "unfiltered.adguard-dns.com",
            "dns.nextdns.io",
            "doh.cleanbrowsing.org",
            "dns.switch.ch",
            "doh.dns.sb",
            "dns.alidns.com",
            "doh.pub",
            "dns.pub",
            "mask.icloud.com",
            "mask-h2.icloud.com"
        )

        internal fun isDohCanaryOrBootstrapDomain(queryDomain: String): Boolean {
            val clean = queryDomain.trim().trimEnd('.').lowercase()
            if (clean.isEmpty()) return false
            return DOH_CANARY_AND_BOOTSTRAP_DOMAINS.any { canary ->
                clean == canary || clean.endsWith(".$canary")
            }
        }

        private val PUBLIC_IPV4_DNS_ROUTES = listOf(
            // Cloudflare & Chrome DoH CDN endpoints
            "1.1.1.1",
            "1.0.0.1",
            "1.1.1.2",
            "1.0.0.2",
            "1.1.1.3",
            "1.0.0.3",
            "104.16.248.249",
            "104.16.249.249",
            "104.16.132.229",
            "104.16.133.229",
            // Google Public DNS
            "8.8.8.8",
            "8.8.4.4",
            // Quad9
            "9.9.9.9",
            "149.112.112.112",
            "9.9.9.10",
            "149.112.112.10",
            "9.9.9.11",
            "149.112.112.111",
            // OpenDNS
            "208.67.222.222",
            "208.67.220.220",
            "208.67.222.123",
            "208.67.220.123",
            // AdGuard
            "94.140.14.14",
            "94.140.15.15",
            "94.140.14.15",
            "94.140.15.16",
            // NextDNS / CleanBrowsing
            "45.90.28.0",
            "45.90.30.0",
            "185.228.168.9",
            "185.228.169.9"
        )

        private val PUBLIC_IPV6_DNS_ROUTES = listOf(
            "2606:4700:4700::1111",
            "2606:4700:4700::1001",
            "2606:4700:4700::1112",
            "2606:4700:4700::1002",
            "2606:4700:4700::1113",
            "2606:4700:4700::1003",
            "2606:4700::6810:f8f9",
            "2606:4700::6810:f9f9",
            "2001:4860:4860::8888",
            "2001:4860:4860::8844",
            "2620:fe::fe",
            "2620:fe::9",
            "2620:fe::10",
            "2620:fe::11",
            "2620:119:35::35",
            "2620:119:53::53",
            "2a10:50c0::ad1:ff",
            "2a10:50c0::ad2:ff"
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
            return runCatching { prepare(context) == null }.getOrDefault(false)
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

        fun refreshTunnel(context: Context) {
            if (!isRunning || !isVpnConsentGranted(context)) return
            val intent = Intent(context, WebGuardVpnService::class.java).apply {
                action = ACTION_REFRESH
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunnelJob: Job? = null
    private var vpnInterface: ParcelFileDescriptor? = null
    private val tunWriteLock = Any()
    private val tunnelLifecycleLock = Any()
    private val packetDispatchPermits = Semaphore(MAX_CONCURRENT_PACKET_TASKS)

    @Volatile
    private var currentTunnelHasIpv6: Boolean = false

    @Volatile
    private var routedUnderlyingPublicDns: Set<String> = emptySet()

    @Volatile
    private var cachedUpstreamDns: List<InetAddress> = emptyList()

    @Volatile
    private var cachedUpstreamAtMs: Long = 0L

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            teardownTunnel()
            runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return START_NOT_STICKY
        }

        if (!isVpnConsentGranted(this)) {
            Log.w(TAG, "VPN consent not granted; aborting tunnel startup.")
            teardownTunnel()
            runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return START_NOT_STICKY
        }

        if (!startForegroundCompat()) {
            stopSelf()
            return START_NOT_STICKY
        }
        val forceRefresh = intent?.action == ACTION_REFRESH
        synchronized(tunnelLifecycleLock) {
            if (!isVpnConsentGranted(this)) {
                teardownTunnelInternal()
                stopSelf()
                return START_NOT_STICKY
            }
            if (forceRefresh || vpnInterface == null || tunnelJob?.isActive != true || !isTunnelLoopAlive) {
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
        Log.w(TAG, "VPN permission revoked; shutting down tunnel.")
        val app = application as StillnessApplication
        serviceScope.launch {
            runCatching { app.settingsRepository.setWebGuardEnabled(false) }
        }
        teardownTunnel()
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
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
        val app = application as StillnessApplication
        if (!isVpnConsentGranted(this)) {
            Log.w(TAG, "Skipping tunnel establishment: VPN consent unavailable.")
            isRunning = false
            isTunnelLoopAlive = false
            app.webCoordinator.setVpnRunning(false)
            stopSelf()
            return
        }

        val wantIpv6 = hasUnderlyingIpv6Connectivity()
        val dynamicPublicDns = discoverUnderlyingPublicDnsAddresses()
        routedUnderlyingPublicDns = dynamicPublicDns.mapNotNull { it.hostAddress }.toSet()
        cachedUpstreamDns = emptyList()
        cachedUpstreamAtMs = 0L

        var enableIpv6 = wantIpv6
        var pfd = runCatching { buildTunnelBuilder(enableIpv6, dynamicPublicDns).establish() }
            .onFailure { Log.w(TAG, "Initial tunnel establish failed: ${it.javaClass.simpleName}") }
            .getOrNull()
        if (pfd == null && enableIpv6 && isVpnConsentGranted(this)) {
            enableIpv6 = false
            pfd = runCatching { buildTunnelBuilder(false, dynamicPublicDns).establish() }
                .onFailure { Log.w(TAG, "IPv4 fallback tunnel establish failed: ${it.javaClass.simpleName}") }
                .getOrNull()
        }
        currentTunnelHasIpv6 = enableIpv6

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
            val buffer = ByteArray(DnsPacketCodec.MAX_TUN_PACKET_BYTES)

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
                    if (length == 0 || length > DnsPacketCodec.MAX_TUN_PACKET_BYTES) continue

                    val packetCopy = buffer.copyOf(length)
                    if (!packetDispatchPermits.tryAcquire()) {
                        // Drop excess packets under burst load to protect memory and sockets
                        continue
                    }
                    launch {
                        try {
                            handleTunPacket(packetCopy, length, output)
                        } finally {
                            packetDispatchPermits.release()
                        }
                    }
                }
            } catch (_: Throwable) {
                // Expected when VPN FD closes on stop/revoke
            } finally {
                synchronized(tunnelLifecycleLock) {
                    if (vpnInterface === pfd) {
                        isTunnelLoopAlive = false
                        isRunning = false
                        runCatching { vpnInterface?.close() }
                        vpnInterface = null
                        app.webCoordinator.setVpnRunning(false)
                    }
                }
            }
        }
    }

    private fun buildTunnelBuilder(
        enableIpv6: Boolean,
        dynamicPublicDns: List<InetAddress>
    ): Builder {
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
        for (dns in dynamicPublicDns) {
            if (dns is Inet4Address) {
                runCatching { builder.addRoute(dns, 32) }
            }
        }

        if (enableIpv6) {
            builder
                .addAddress(TUN_IPV6_ADDRESS, 128)
                .addDnsServer(TUN_IPV6_DNS)
                .addRoute(TUN_IPV6_DNS, 128)
            for (resolverIp6 in PUBLIC_IPV6_DNS_ROUTES) {
                runCatching { builder.addRoute(resolverIp6, 128) }
            }
            for (dns in dynamicPublicDns) {
                if (dns is Inet6Address) {
                    runCatching { builder.addRoute(dns, 128) }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        runCatching { builder.addDisallowedApplication(packageName) }
        for (paymentPkg in DISALLOWED_PAYMENT_PACKAGES) {
            runCatching { builder.addDisallowedApplication(paymentPkg) }
        }
        return builder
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
        if (length <= 0 || length > packet.size || length > DnsPacketCodec.MAX_TUN_PACKET_BYTES) {
            return
        }

        // Reject DoT/DoH TCP attempts immediately so Android/Chrome fall back to UDP/53
        val tcpRst = DnsPacketCodec.buildTcpRstIfApplicable(packet, length)
        if (tcpRst != null) {
            writePacket(output, tcpRst)
            return
        }

        // Reject QUIC/DoH/DoQ UDP attempts (ports 443/853) immediately via ICMP Port Unreachable
        val udpUnreachable = DnsPacketCodec.buildUdpPortUnreachableIfApplicable(packet, length)
        if (udpUnreachable != null) {
            writePacket(output, udpUnreachable)
            return
        }

        val parsed = DnsPacketCodec.parseUdpDnsPacket(packet, length) ?: return
        if (parsed.queryDomain.isBlank()) return
        val coordinator = (application as StillnessApplication).webCoordinator
        coordinator.recordQueryProcessed()

        val responseDns: ByteArray = if (isDohCanaryOrBootstrapDomain(parsed.queryDomain)) {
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
        if (dnsQuery.size !in 12..DnsPacketCodec.MAX_DNS_QUERY_BYTES) return null
        val dnsServers = getUpstreamDnsCached()
        for (server in dnsServers) {
            val reply = querySingleUpstream(server, dnsQuery)
            if (reply != null) return reply
        }
        Log.w(TAG, "Upstream DNS forwarding failed across ${dnsServers.size} resolvers.")
        return null
    }

    private fun querySingleUpstream(server: InetAddress, dnsQuery: ByteArray): ByteArray? {
        if (server.isLoopbackAddress || server.isAnyLocalAddress || server.isMulticastAddress) {
            return null
        }
        return runCatching {
            DatagramSocket().use { socket ->
                if (!protect(socket)) {
                    Log.w(TAG, "Failed to protect upstream DNS socket; aborting query.")
                    return@runCatching null
                }
                socket.soTimeout = UPSTREAM_TIMEOUT_MS
                socket.connect(server, 53)
                val outPacket = DatagramPacket(dnsQuery, dnsQuery.size, server, 53)
                socket.send(outPacket)

                val receiveBuffer = ByteArray(DnsPacketCodec.MAX_DNS_RESPONSE_BYTES)
                val inPacket = DatagramPacket(receiveBuffer, receiveBuffer.size)
                socket.receive(inPacket)
                val receivedLength = inPacket.length
                if (receivedLength !in 12..receiveBuffer.size) {
                    Log.w(TAG, "Rejected upstream DNS reply with invalid length.")
                    return@runCatching null
                }
                val reply = receiveBuffer.copyOf(receivedLength)
                if (!DnsPacketCodec.isValidDnsResponse(dnsQuery, reply)) {
                    Log.w(TAG, "Rejected malformed or mismatched upstream DNS response.")
                    return@runCatching null
                }
                reply
            }
        }.onFailure { error ->
            Log.w(TAG, "Upstream DNS query error: ${error.javaClass.simpleName}")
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
                    if (dns.isLoopbackAddress || dns.isAnyLocalAddress || dns.isMulticastAddress) continue
                    if (dns is Inet4Address) {
                        if (isPreferred) activeV4.add(dns) else otherV4.add(dns)
                    } else if (dns is Inet6Address) {
                        if (isPreferred) activeV6.add(dns) else otherV6.add(dns)
                    }
                }
            }
        }
        val result = ArrayList<InetAddress>(14)
        result.addAll(activeV4)
        runCatching { result.add(InetAddress.getByName("1.1.1.1")) }
        runCatching { result.add(InetAddress.getByName("1.0.0.1")) }
        runCatching { result.add(InetAddress.getByName("8.8.8.8")) }
        runCatching { result.add(InetAddress.getByName("8.8.4.4")) }
        runCatching { result.add(InetAddress.getByName("9.9.9.9")) }
        result.addAll(otherV4)
        if (currentTunnelHasIpv6) {
            result.addAll(activeV6)
            result.addAll(otherV6)
            runCatching { result.add(InetAddress.getByName("2606:4700:4700::1111")) }
            runCatching { result.add(InetAddress.getByName("2001:4860:4860::8888")) }
            runCatching { result.add(InetAddress.getByName("2620:fe::fe")) }
        }
        return result.distinct()
    }

    private fun discoverUnderlyingPublicDnsAddresses(): List<InetAddress> {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return emptyList()
        val found = ArrayList<InetAddress>(8)
        @Suppress("DEPRECATION")
        for (network in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(network) ?: continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
            val linkProps = cm.getLinkProperties(network) ?: continue
            for (dns in linkProps.dnsServers) {
                if (dns.isLoopbackAddress ||
                    dns.isLinkLocalAddress ||
                    dns.isSiteLocalAddress ||
                    dns.isAnyLocalAddress ||
                    dns.isMulticastAddress
                ) {
                    continue
                }
                val ip = dns.hostAddress ?: continue
                if (ip == TUN_IPV4_DNS || ip == TUN_IPV6_DNS) continue
                found.add(dns)
            }
        }
        return found.distinct()
    }

    private fun hasUnderlyingIpv6Connectivity(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        @Suppress("DEPRECATION")
        for (network in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(network) ?: continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
            val linkProps = cm.getLinkProperties(network) ?: continue
            val hasV6Addr = linkProps.linkAddresses.any { linkAddr ->
                val addr = linkAddr.address
                addr is Inet6Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress
            }
            val hasAnyV6Dns = linkProps.dnsServers.any { dns ->
                dns is Inet6Address && !dns.isLoopbackAddress
            }
            if (hasV6Addr || hasAnyV6Dns) return true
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
        val publicDnsNow = discoverUnderlyingPublicDnsAddresses().mapNotNull { it.hostAddress }.toSet()
        if (ipv6Now != currentTunnelHasIpv6 || publicDnsNow != routedUnderlyingPublicDns) {
            serviceScope.launch {
                synchronized(tunnelLifecycleLock) {
                    if (!isVpnConsentGranted(this@WebGuardVpnService)) {
                        Log.w(TAG, "VPN consent lost on network change; tearing down tunnel.")
                        teardownTunnelInternal()
                        stopSelf()
                        return@synchronized
                    }
                    if (isRunning && (ipv6Now != currentTunnelHasIpv6 || publicDnsNow != routedUnderlyingPublicDns)) {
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
        cachedUpstreamDns = emptyList()
        cachedUpstreamAtMs = 0L
        routedUnderlyingPublicDns = emptySet()
        tunnelJob?.cancel()
        tunnelJob = null
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        (application as StillnessApplication).webCoordinator.setVpnRunning(false)
    }
}
