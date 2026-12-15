package com.example

import com.example.domain.WebRuleParser
import com.example.service.DnsPacketCodec
import com.example.service.WebGuardVpnService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

class WebGuardUnitTest {

    @Test
    fun webRuleParserNormalizesUrlsAndPaths() {
        val shorts = WebRuleParser.parse("https://www.youtube.com/shorts/abc123?feature=share")
        assertNotNull(shorts)
        assertEquals("youtube.com", shorts!!.domain)
        assertEquals("/shorts/abc123", shorts.pathFilter)
        assertEquals("YouTube Shorts", shorts.label)

        val mobileIg = WebRuleParser.parse("m.instagram.com/reels/")
        assertNotNull(mobileIg)
        assertEquals("instagram.com", mobileIg!!.domain)
        assertEquals("/reels", mobileIg.pathFilter)
        assertEquals("Instagram Reels", mobileIg.label)

        val plain = WebRuleParser.parse("Reddit.com")
        assertNotNull(plain)
        assertEquals("reddit.com", plain!!.domain)
        assertEquals("", plain.pathFilter)

        assertNull(WebRuleParser.parse("not a domain"))
    }

    @Test
    fun hostMatchingMatchesExactAndSubdomainsOnly() {
        assertTrue(WebRuleParser.matchesHost("instagram.com", "instagram.com"))
        assertTrue(WebRuleParser.matchesHost("instagram.com", "www.instagram.com"))
        assertTrue(WebRuleParser.matchesHost("instagram.com", "i.instagram.com"))
        assertFalse(WebRuleParser.matchesHost("instagram.com", "myinstagram.com"))
        assertFalse(WebRuleParser.matchesHost("x.com", "netflix.com"))
    }

    @Test
    fun dnsCodecParsesIpv4UdpQueryAndBuildsValidNxDomainResponse() {
        val dnsQuery = buildSampleDnsQuery("www.instagram.com")
        val rawIpv4Udp = wrapSampleIpv4Udp(
            srcIp = byteArrayOf(10, 111, 222.toByte(), 1),
            dstIp = byteArrayOf(10, 111, 222.toByte(), 2),
            srcPort = 54321,
            dstPort = 53,
            payload = dnsQuery
        )

        val parsed = DnsPacketCodec.parseUdpDnsPacket(rawIpv4Udp, rawIpv4Udp.size)
        assertNotNull(parsed)
        assertEquals(4, parsed!!.ipVersion)
        assertEquals("www.instagram.com", parsed.queryDomain)
        assertEquals(54321, parsed.srcPort)
        assertEquals(53, parsed.dstPort)

        val nxDomainDns = DnsPacketCodec.buildNxDomainDnsPayload(parsed.dnsPayload, parsed.questionEndOffset)
        // QR = 1, RCODE = 3 (NXDOMAIN)
        assertTrue((nxDomainDns[2].toInt() and 0x80) != 0)
        assertEquals(3, nxDomainDns[3].toInt() and 0x0F)
        // TxID preserved
        assertEquals(dnsQuery[0], nxDomainDns[0])
        assertEquals(dnsQuery[1], nxDomainDns[1])

        val wrappedResponse = DnsPacketCodec.wrapUdpResponse(parsed, nxDomainDns)
        // Swapped src/dst IP and port (dstPort should now be 54321, srcPort 53)
        val respSrcPort = ((wrappedResponse[20].toInt() and 0xFF) shl 8) or (wrappedResponse[21].toInt() and 0xFF)
        val respDstPort = ((wrappedResponse[22].toInt() and 0xFF) shl 8) or (wrappedResponse[23].toInt() and 0xFF)
        assertEquals(53, respSrcPort)
        assertEquals(54321, respDstPort)
    }

    @Test
    fun dnsCodecClampsHighTtlInAnswerRecord() {
        val dnsQuery = buildSampleDnsQuery("reddit.com")
        // Append 1 compressed answer RR (name ptr 0xC00C, type A=1, class IN=1, ttl=3600, rdlen=4, ip=1.2.3.4)
        val response = ByteArray(dnsQuery.size + 16)
        System.arraycopy(dnsQuery, 0, response, 0, dnsQuery.size)
        response[2] = 0x81.toByte()
        response[3] = 0x80.toByte()
        response[7] = 1 // ANCOUNT = 1

        val ansOffset = dnsQuery.size
        val buf = ByteBuffer.wrap(response)
        buf.position(ansOffset)
        buf.putShort(0xC00C.toShort()) // pointer to offset 12
        buf.putShort(1) // A
        buf.putShort(1) // IN
        buf.putInt(3600) // TTL = 3600s
        buf.putShort(4) // RDLENGTH
        buf.put(byteArrayOf(1, 2, 3, 4))

        val clamped = DnsPacketCodec.clampDnsResponseTtl(response, maxTtlSeconds = 15)
        val newTtl = ByteBuffer.wrap(clamped, ansOffset + 6, 4).int
        assertEquals(15, newTtl)
    }

    @Test
    fun dnsCodecHandlesEdns0QueryAndServFailAndRejectsResponses() {
        val baseQuery = buildSampleDnsQuery("youtube.com", qtype = 65) // HTTPS RR
        // Append 11-byte EDNS0 OPT pseudo-RR (root=0, type=41, payload=1232, extRcode=0, rdlen=0)
        val ednsQuery = ByteArray(baseQuery.size + 11)
        System.arraycopy(baseQuery, 0, ednsQuery, 0, baseQuery.size)
        ednsQuery[11] = 1 // ARCOUNT = 1
        ednsQuery[baseQuery.size] = 0
        ednsQuery[baseQuery.size + 2] = 41

        val raw = wrapSampleIpv4Udp(
            srcIp = byteArrayOf(10, 111, 222.toByte(), 1),
            dstIp = byteArrayOf(8, 8, 8, 8),
            srcPort = 41234,
            dstPort = 53,
            payload = ednsQuery
        )
        val parsed = DnsPacketCodec.parseUdpDnsPacket(raw, raw.size)
        assertNotNull(parsed)
        assertEquals("youtube.com", parsed!!.queryDomain)

        val servFail = DnsPacketCodec.buildServFailDnsPayload(parsed.dnsPayload, parsed.questionEndOffset)
        assertEquals(2, servFail[3].toInt() and 0x0F)

        // DNS packet with QR=1 (response) must be ignored
        val responseAsInput = ednsQuery.copyOf()
        responseAsInput[2] = (responseAsInput[2].toInt() or 0x80).toByte()
        val rawResp = wrapSampleIpv4Udp(
            srcIp = byteArrayOf(8, 8, 8, 8),
            dstIp = byteArrayOf(10, 111, 222.toByte(), 1),
            srcPort = 53,
            dstPort = 41234,
            payload = responseAsInput
        )
        assertNull(DnsPacketCodec.parseUdpDnsPacket(rawResp, rawResp.size))
    }

    @Test
    fun tcpRstBuilderRespondsToDotAndDohSynPacketsOnly() {
        val syn853 = buildSampleIpv4TcpSyn(
            srcIp = byteArrayOf(10, 111, 222.toByte(), 1),
            dstIp = byteArrayOf(1, 1, 1, 1),
            srcPort = 50001,
            dstPort = 853,
            flags = 0x02, // SYN
            seq = 1000L
        )
        val rst = DnsPacketCodec.buildTcpRstIfApplicable(syn853, syn853.size)
        assertNotNull(rst)
        assertEquals(40, rst!!.size)
        assertEquals(6, rst[9].toInt() and 0xFF) // TCP
        val rstSrcPort = ((rst[20].toInt() and 0xFF) shl 8) or (rst[21].toInt() and 0xFF)
        val rstDstPort = ((rst[22].toInt() and 0xFF) shl 8) or (rst[23].toInt() and 0xFF)
        assertEquals(853, rstSrcPort)
        assertEquals(50001, rstDstPort)
        assertEquals(0x14, rst[33].toInt() and 0xFF) // RST + ACK
        val ackNum = ByteBuffer.wrap(rst, 28, 4).int.toLong() and 0xFFFFFFFFL
        assertEquals(1001L, ackNum)

        // Incoming RST must not generate another RST
        val incomingRst = buildSampleIpv4TcpSyn(
            srcIp = byteArrayOf(10, 111, 222.toByte(), 1),
            dstIp = byteArrayOf(1, 1, 1, 1),
            srcPort = 50001,
            dstPort = 443,
            flags = 0x04, // RST
            seq = 1000L
        )
        assertNull(DnsPacketCodec.buildTcpRstIfApplicable(incomingRst, incomingRst.size))

        // Non-DNS port (80) must be ignored
        val httpSyn = buildSampleIpv4TcpSyn(
            srcIp = byteArrayOf(10, 111, 222.toByte(), 1),
            dstIp = byteArrayOf(1, 1, 1, 1),
            srcPort = 50001,
            dstPort = 80,
            flags = 0x02,
            seq = 1000L
        )
        assertNull(DnsPacketCodec.buildTcpRstIfApplicable(httpSyn, httpSyn.size))
    }

    @Test
    fun udpPortUnreachableRejectsQuicAndDoqPortsOnly() {
        val quic443 = wrapSampleIpv4Udp(
            srcIp = byteArrayOf(10, 111, 222.toByte(), 1),
            dstIp = byteArrayOf(8, 8, 8, 8),
            srcPort = 51000,
            dstPort = 443,
            payload = ByteArray(24)
        )
        val icmpV4 = DnsPacketCodec.buildUdpPortUnreachableIfApplicable(quic443, quic443.size)
        assertNotNull(icmpV4)
        // Outer IPv4 ICMP (protocol 1), Type 3 Code 3, quoting 20 + 8 = 28 bytes
        assertEquals(1, icmpV4!![9].toInt() and 0xFF)
        assertEquals(3, icmpV4[20].toInt() and 0xFF)
        assertEquals(3, icmpV4[21].toInt() and 0xFF)
        assertEquals(20 + 8 + 28, icmpV4.size)

        // UDP port 53 (standard DNS) and port 80 must be ignored by ICMP rejector
        val dns53 = wrapSampleIpv4Udp(
            srcIp = byteArrayOf(10, 111, 222.toByte(), 1),
            dstIp = byteArrayOf(10, 111, 222.toByte(), 2),
            srcPort = 51000,
            dstPort = 53,
            payload = buildSampleDnsQuery("reddit.com")
        )
        assertNull(DnsPacketCodec.buildUdpPortUnreachableIfApplicable(dns53, dns53.size))

        // IPv6 UDP/853 (DoQ) produces ICMPv6 Type 1 Code 4 (nextHeader = 58)
        val quicV6 = wrapSampleIpv6Udp(
            srcIp = ByteArray(16) { if (it == 15) 1 else 0 },
            dstIp = ByteArray(16) { if (it == 0) 0x20 else if (it == 15) 8 else 0 },
            srcPort = 52000,
            dstPort = 853,
            payload = ByteArray(20)
        )
        val icmpV6 = DnsPacketCodec.buildUdpPortUnreachableIfApplicable(quicV6, quicV6.size)
        assertNotNull(icmpV6)
        assertEquals(58, icmpV6!![6].toInt() and 0xFF)
        assertEquals(1, icmpV6[40].toInt() and 0xFF)
        assertEquals(4, icmpV6[41].toInt() and 0xFF)
        assertEquals(40 + 8 + 48, icmpV6.size)
    }

    @Test
    fun dohCanaryAndBootstrapDomainsBlockEncryptedResolverDiscoveryWithoutAffectingWebsites() {
        assertTrue(WebGuardVpnService.isDohCanaryOrBootstrapDomain("use-application-dns.net"))
        assertTrue(WebGuardVpnService.isDohCanaryOrBootstrapDomain("chrome.cloudflare-dns.com"))
        assertTrue(WebGuardVpnService.isDohCanaryOrBootstrapDomain("dns.google"))
        assertTrue(WebGuardVpnService.isDohCanaryOrBootstrapDomain("_dns.resolver.arpa"))
        assertTrue(WebGuardVpnService.isDohCanaryOrBootstrapDomain("abc123.dns.nextdns.io"))

        assertFalse(WebGuardVpnService.isDohCanaryOrBootstrapDomain("www.google.com"))
        assertFalse(WebGuardVpnService.isDohCanaryOrBootstrapDomain("reddit.com"))
        assertFalse(WebGuardVpnService.isDohCanaryOrBootstrapDomain("www.cloudflare.com"))
    }

    private fun buildSampleDnsQuery(domain: String, qtype: Int = 1): ByteArray {
        val labels = domain.split('.')
        val bodySize = labels.sumOf { 1 + it.length } + 1 + 4
        val packet = ByteArray(12 + bodySize)
        packet[0] = 0x12
        packet[1] = 0x34
        packet[2] = 0x01 // RD
        packet[5] = 0x01 // QDCOUNT = 1

        var offset = 12
        for (label in labels) {
            packet[offset++] = label.length.toByte()
            for (ch in label) {
                packet[offset++] = ch.code.toByte()
            }
        }
        packet[offset++] = 0 // end of QNAME
        packet[offset++] = ((qtype ushr 8) and 0xFF).toByte()
        packet[offset++] = (qtype and 0xFF).toByte()
        packet[offset++] = 0
        packet[offset] = 1 // QCLASS = IN
        return packet
    }

    private fun wrapSampleIpv4Udp(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val udpLen = 8 + payload.size
        val totalLen = 20 + udpLen
        val packet = ByteArray(totalLen)
        val buf = ByteBuffer.wrap(packet)
        buf.put(0x45.toByte())
        buf.put(0x00)
        buf.putShort(totalLen.toShort())
        buf.putShort(1)
        buf.putShort(0x4000.toShort())
        buf.put(64.toByte())
        buf.put(17.toByte())
        buf.putShort(0)
        buf.put(srcIp)
        buf.put(dstIp)
        buf.putShort(srcPort.toShort())
        buf.putShort(dstPort.toShort())
        buf.putShort(udpLen.toShort())
        buf.putShort(0)
        buf.put(payload)
        return packet
    }

    private fun wrapSampleIpv6Udp(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val udpLen = 8 + payload.size
        val totalLen = 40 + udpLen
        val packet = ByteArray(totalLen)
        val buf = ByteBuffer.wrap(packet)
        buf.put(0x60.toByte())
        buf.put(0x00)
        buf.putShort(0)
        buf.putShort(udpLen.toShort())
        buf.put(17.toByte()) // UDP
        buf.put(64.toByte())
        buf.put(srcIp)
        buf.put(dstIp)
        buf.putShort(srcPort.toShort())
        buf.putShort(dstPort.toShort())
        buf.putShort(udpLen.toShort())
        buf.putShort(0)
        buf.put(payload)
        return packet
    }

    private fun buildSampleIpv4TcpSyn(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        flags: Int,
        seq: Long
    ): ByteArray {
        val totalLen = 40
        val packet = ByteArray(totalLen)
        val buf = ByteBuffer.wrap(packet)
        buf.put(0x45.toByte())
        buf.put(0x00)
        buf.putShort(totalLen.toShort())
        buf.putShort(1)
        buf.putShort(0x4000.toShort())
        buf.put(64.toByte())
        buf.put(6.toByte()) // TCP
        buf.putShort(0)
        buf.put(srcIp)
        buf.put(dstIp)
        buf.putShort(srcPort.toShort())
        buf.putShort(dstPort.toShort())
        buf.putInt(seq.toInt())
        buf.putInt(0)
        buf.put(0x50.toByte())
        buf.put(flags.toByte())
        buf.putShort(65535.toShort())
        buf.putShort(0)
        buf.putShort(0)
        return packet
    }
}
