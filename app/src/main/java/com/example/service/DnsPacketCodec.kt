package com.example.service

import java.nio.ByteBuffer
import java.util.Locale

/**
 * Pure Kotlin IPv4/IPv6 + UDP + DNS packet parser and response builder
 * used by the on-device local DNS VPN tunnel.
 */
object DnsPacketCodec {

    const val MAX_TUN_PACKET_BYTES = 4096
    const val MAX_DNS_QUERY_BYTES = 1232
    const val MAX_DNS_RESPONSE_BYTES = 2048
    private const val MIN_DNS_HEADER_BYTES = 12
    private const val MAX_DNS_LABEL_LENGTH = 63
    private const val MAX_DNS_DOMAIN_LENGTH = 253
    private const val MAX_DNS_QDCOUNT = 4
    private const val MAX_DNS_ANCOUNT = 64

    data class ParsedDnsPacket(
        val ipVersion: Int,
        val srcIp: ByteArray,
        val dstIp: ByteArray,
        val srcPort: Int,
        val dstPort: Int,
        val dnsPayload: ByteArray,
        val queryDomain: String,
        val questionEndOffset: Int
    )

    fun parseUdpDnsPacket(packet: ByteArray, length: Int): ParsedDnsPacket? {
        if (length < 28 || length > packet.size || length > MAX_TUN_PACKET_BYTES) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F

        val ipHeaderLen: Int
        val protocol: Int
        val totalLen: Int
        val srcIp: ByteArray
        val dstIp: ByteArray

        when (version) {
            4 -> {
                ipHeaderLen = (packet[0].toInt() and 0x0F) * 4
                if (ipHeaderLen < 20 || length < ipHeaderLen + 8) return null
                totalLen = readUShort(packet, 2)
                if (totalLen < ipHeaderLen + 8 || totalLen > length) return null
                protocol = packet[9].toInt() and 0xFF
                if (protocol != 17) return null // UDP only
                srcIp = packet.copyOfRange(12, 16)
                dstIp = packet.copyOfRange(16, 20)
            }
            6 -> {
                if (length < 48) return null
                ipHeaderLen = 40
                val payloadLen = readUShort(packet, 4)
                totalLen = 40 + payloadLen
                if (totalLen < 48 || totalLen > length) return null
                protocol = packet[6].toInt() and 0xFF
                if (protocol != 17) return null // UDP only
                srcIp = packet.copyOfRange(8, 24)
                dstIp = packet.copyOfRange(24, 40)
            }
            else -> return null
        }

        val srcPort = readUShort(packet, ipHeaderLen)
        val dstPort = readUShort(packet, ipHeaderLen + 2)
        if (dstPort != 53) return null

        val udpLen = readUShort(packet, ipHeaderLen + 4)
        if (udpLen < 20 || ipHeaderLen + udpLen > totalLen) return null
        val udpOffset = ipHeaderLen + 8
        val payloadEnd = minOf(totalLen, ipHeaderLen + udpLen)
        val dnsLen = payloadEnd - udpOffset
        if (dnsLen !in (MIN_DNS_HEADER_BYTES + 1)..MAX_DNS_QUERY_BYTES) return null

        val dnsPayload = packet.copyOfRange(udpOffset, payloadEnd)
        // Process standard DNS queries only (QR = 0, Opcode = 0)
        if ((dnsPayload[2].toInt() and 0xF8) != 0) return null

        val parsedQuestion = parseQueryDomain(dnsPayload) ?: return null
        if (parsedQuestion.first.isBlank()) return null

        return ParsedDnsPacket(
            ipVersion = version,
            srcIp = srcIp,
            dstIp = dstIp,
            srcPort = srcPort,
            dstPort = dstPort,
            dnsPayload = dnsPayload,
            queryDomain = parsedQuestion.first,
            questionEndOffset = parsedQuestion.second
        )
    }

    fun parseQueryDomain(dnsPayload: ByteArray): Pair<String, Int>? {
        if (dnsPayload.size <= MIN_DNS_HEADER_BYTES || dnsPayload.size > MAX_DNS_QUERY_BYTES) return null
        val qdCount = readUShort(dnsPayload, 4)
        if (qdCount !in 1..MAX_DNS_QDCOUNT) return null

        val sb = StringBuilder()
        var offset = MIN_DNS_HEADER_BYTES
        var guard = 0
        var terminated = false
        while (offset < dnsPayload.size && guard < 128) {
            guard++
            val len = dnsPayload[offset].toInt() and 0xFF
            if (len == 0) {
                offset += 1
                terminated = true
                break
            }
            if ((len and 0xC0) != 0 || len > MAX_DNS_LABEL_LENGTH) {
                // Unexpected pointer or oversized label in question; bail safely
                return null
            }
            offset += 1
            if (offset + len > dnsPayload.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            if (sb.length + len > MAX_DNS_DOMAIN_LENGTH) return null
            for (i in 0 until len) {
                val byteVal = dnsPayload[offset + i].toInt() and 0xFF
                if (!isValidDnsLabelChar(byteVal)) return null
                sb.append(byteVal.toChar())
            }
            offset += len
        }

        if (!terminated || sb.isEmpty() || offset + 4 > dnsPayload.size) return null
        val normalized = sb.toString().trimEnd('.').lowercase(Locale.US)
        if (normalized.length !in 1..MAX_DNS_DOMAIN_LENGTH) return null
        val questionEnd = offset + 4 // QTYPE (2) + QCLASS (2)
        return normalized to questionEnd
    }

    fun isValidDnsResponse(query: ByteArray, response: ByteArray): Boolean {
        if (query.size < MIN_DNS_HEADER_BYTES || response.size !in MIN_DNS_HEADER_BYTES..MAX_DNS_RESPONSE_BYTES) {
            return false
        }
        // Transaction ID must match the outgoing query
        if (query[0] != response[0] || query[1] != response[1]) return false
        // QR bit (MSB of byte 2) must indicate a DNS response (1)
        if ((response[2].toInt() and 0x80) == 0) return false
        // Opcode must match the outgoing query
        if ((response[2].toInt() and 0x78) != (query[2].toInt() and 0x78)) return false
        // Guard against nonsensical question counts
        val queryQdCount = readUShort(query, 4)
        val respQdCount = readUShort(response, 4)
        if (respQdCount > MAX_DNS_QDCOUNT) return false
        if (queryQdCount >= 1) {
            if (respQdCount < 1) return false
            val queryQ = parseQuestionTuple(query, MIN_DNS_HEADER_BYTES) ?: return false
            val respQ = parseQuestionTuple(response, MIN_DNS_HEADER_BYTES) ?: return false
            if (!queryQ.name.equals(respQ.name, ignoreCase = true)) return false
            if (queryQ.qType != respQ.qType || queryQ.qClass != respQ.qClass) return false
        }
        return true
    }

    private data class DnsQuestionTuple(val name: String, val qType: Int, val qClass: Int)

    private fun parseQuestionTuple(data: ByteArray, startOffset: Int): DnsQuestionTuple? {
        val (name, afterName) = readDnsName(data, startOffset) ?: return null
        if (afterName + 4 > data.size) return null
        return DnsQuestionTuple(
            name = name,
            qType = readUShort(data, afterName),
            qClass = readUShort(data, afterName + 2)
        )
    }

    private fun readDnsName(data: ByteArray, startOffset: Int): Pair<String, Int>? {
        if (startOffset < 0 || startOffset >= data.size) return null
        val sb = StringBuilder()
        var offset = startOffset
        var endOffset = -1
        var jumped = false
        var jumps = 0
        var guard = 0
        while (offset < data.size && guard < 128) {
            guard++
            val len = data[offset].toInt() and 0xFF
            if (len == 0) {
                if (!jumped) endOffset = offset + 1
                break
            }
            if ((len and 0xC0) == 0xC0) {
                if (offset + 2 > data.size) return null
                val pointer = ((len and 0x3F) shl 8) or (data[offset + 1].toInt() and 0xFF)
                if (pointer >= data.size || pointer >= offset) {
                    // Reject out-of-bounds or forward pointers to prevent loops
                    return null
                }
                if (++jumps > 16) return null
                if (!jumped) {
                    endOffset = offset + 2
                    jumped = true
                }
                offset = pointer
                continue
            }
            if ((len and 0xC0) != 0 || len > MAX_DNS_LABEL_LENGTH) return null
            offset += 1
            if (offset + len > data.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            if (sb.length + len > MAX_DNS_DOMAIN_LENGTH) return null
            for (i in 0 until len) {
                val byteVal = data[offset + i].toInt() and 0xFF
                if (!isValidDnsLabelChar(byteVal)) return null
                sb.append(byteVal.toChar())
            }
            offset += len
        }
        if (endOffset < 0 || sb.isEmpty()) return null
        return sb.toString().trimEnd('.').lowercase(Locale.US) to endOffset
    }

    private fun isValidDnsLabelChar(byteVal: Int): Boolean {
        return (byteVal in 'a'.code..'z'.code) ||
            (byteVal in 'A'.code..'Z'.code) ||
            (byteVal in '0'.code..'9'.code) ||
            byteVal == '-'.code ||
            byteVal == '_'.code
    }

    fun buildNxDomainDnsPayload(queryPayload: ByteArray, questionEndOffset: Int): ByteArray {
        return buildErrorDnsPayload(queryPayload, questionEndOffset, rcode = 3)
    }

    fun buildServFailDnsPayload(queryPayload: ByteArray, questionEndOffset: Int): ByteArray {
        return buildErrorDnsPayload(queryPayload, questionEndOffset, rcode = 2)
    }

    private fun buildErrorDnsPayload(
        queryPayload: ByteArray,
        questionEndOffset: Int,
        rcode: Int
    ): ByteArray {
        val safeEnd = questionEndOffset.coerceIn(12, queryPayload.size)
        val out = ByteArray(safeEnd)
        // Copy Transaction ID
        out[0] = queryPayload[0]
        out[1] = queryPayload[1]
        // QR = 1 (response), Opcode = 0, AA = 0, TC = 0, copy RD bit
        val rdBit = queryPayload[2].toInt() and 0x01
        out[2] = (0x80 or rdBit).toByte()
        // RA = 1 (0x80), RCODE
        out[3] = (0x80 or (rcode and 0x0F)).toByte()
        // QDCOUNT = 1, ANCOUNT = 0, NSCOUNT = 0, ARCOUNT = 0
        out[4] = 0x00
        out[5] = 0x01
        for (i in 6 until 12) out[i] = 0x00
        // Copy Question bytes
        System.arraycopy(queryPayload, 12, out, 12, safeEnd - 12)
        return out
    }

    fun clampDnsResponseTtl(dnsResponse: ByteArray, maxTtlSeconds: Int): ByteArray {
        if (dnsResponse.size !in MIN_DNS_HEADER_BYTES..MAX_DNS_RESPONSE_BYTES || maxTtlSeconds <= 0) {
            return dnsResponse
        }
        val qdCount = readUShort(dnsResponse, 4)
        val anCount = readUShort(dnsResponse, 6)
        if (qdCount !in 1..MAX_DNS_QDCOUNT || anCount !in 1..MAX_DNS_ANCOUNT) return dnsResponse

        val copy = dnsResponse.copyOf()
        var offset = MIN_DNS_HEADER_BYTES

        // Skip questions
        for (q in 0 until qdCount) {
            offset = skipDnsName(copy, offset) ?: return dnsResponse
            if (offset + 4 > copy.size) return dnsResponse
            offset += 4 // QTYPE + QCLASS
        }

        // Clamp Answer RRs TTL
        for (a in 0 until anCount) {
            offset = skipDnsName(copy, offset) ?: return copy
            if (offset + 10 > copy.size) return copy
            val rdLen = readUShort(copy, offset + 8)
            val currentTtl = ((copy[offset + 4].toInt() and 0xFF) shl 24) or
                ((copy[offset + 5].toInt() and 0xFF) shl 16) or
                ((copy[offset + 6].toInt() and 0xFF) shl 8) or
                (copy[offset + 7].toInt() and 0xFF)
            if (currentTtl > maxTtlSeconds || currentTtl < 0) {
                copy[offset + 4] = ((maxTtlSeconds ushr 24) and 0xFF).toByte()
                copy[offset + 5] = ((maxTtlSeconds ushr 16) and 0xFF).toByte()
                copy[offset + 6] = ((maxTtlSeconds ushr 8) and 0xFF).toByte()
                copy[offset + 7] = (maxTtlSeconds and 0xFF).toByte()
            }
            if (rdLen > copy.size - (offset + 10)) return copy
            offset += 10 + rdLen
        }
        return copy
    }

    fun wrapUdpResponse(request: ParsedDnsPacket, responseDnsPayload: ByteArray): ByteArray {
        return if (request.ipVersion == 6) {
            wrapIpv6Udp(
                srcIp = request.dstIp,
                dstIp = request.srcIp,
                srcPort = request.dstPort,
                dstPort = request.srcPort,
                payload = responseDnsPayload
            )
        } else {
            wrapIpv4Udp(
                srcIp = request.dstIp,
                dstIp = request.srcIp,
                srcPort = request.dstPort,
                dstPort = request.srcPort,
                payload = responseDnsPayload
            )
        }
    }

    /**
     * Immediately rejects TCP probes to DoT (853) or DoH (443) endpoints routed into
     * the TUN so Android Automatic Private DNS and Chrome Secure DNS fall back to local
     * filtered DNS (UDP/53) without waiting for connection timeouts.
     */
    fun buildTcpRstIfApplicable(packet: ByteArray, length: Int): ByteArray? {
        if (length < 40 || length > packet.size || length > MAX_TUN_PACKET_BYTES) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F

        val ipHeaderLen: Int
        val protocol: Int
        val totalLen: Int
        val srcIp: ByteArray
        val dstIp: ByteArray

        when (version) {
            4 -> {
                ipHeaderLen = (packet[0].toInt() and 0x0F) * 4
                if (ipHeaderLen < 20 || length < ipHeaderLen + 20) return null
                totalLen = readUShort(packet, 2)
                if (totalLen < ipHeaderLen + 20 || totalLen > length) return null
                protocol = packet[9].toInt() and 0xFF
                if (protocol != 6) return null // TCP only
                srcIp = packet.copyOfRange(12, 16)
                dstIp = packet.copyOfRange(16, 20)
            }
            6 -> {
                if (length < 60) return null
                ipHeaderLen = 40
                val payloadLen = readUShort(packet, 4)
                totalLen = 40 + payloadLen
                if (totalLen < 60 || totalLen > length) return null
                protocol = packet[6].toInt() and 0xFF
                if (protocol != 6) return null // TCP only
                srcIp = packet.copyOfRange(8, 24)
                dstIp = packet.copyOfRange(24, 40)
            }
            else -> return null
        }

        val srcPort = readUShort(packet, ipHeaderLen)
        val dstPort = readUShort(packet, ipHeaderLen + 2)
        if (dstPort != 853 && dstPort != 443) return null

        val tcpDataOffsetBytes = ((packet[ipHeaderLen + 12].toInt() ushr 4) and 0x0F) * 4
        if (tcpDataOffsetBytes < 20 || totalLen < ipHeaderLen + tcpDataOffsetBytes) return null

        val flags = packet[ipHeaderLen + 13].toInt() and 0xFF
        // Do not respond to RST packets to avoid RST loops
        if ((flags and 0x04) != 0) return null

        val incomingSeq = readUInt(packet, ipHeaderLen + 4)
        val incomingAck = readUInt(packet, ipHeaderLen + 8)
        val hasAck = (flags and 0x10) != 0
        val hasSyn = (flags and 0x02) != 0
        val hasFin = (flags and 0x01) != 0
        val tcpPayloadLen = (totalLen - ipHeaderLen - tcpDataOffsetBytes).coerceAtLeast(0)
        val seqIncrement = tcpPayloadLen + (if (hasSyn) 1 else 0) + (if (hasFin) 1 else 0)

        val replySeq = if (hasAck) incomingAck else 0L
        val replyAck = (incomingSeq + seqIncrement.coerceAtLeast(1)) and 0xFFFFFFFFL
        val replyFlags = if (hasAck) 0x04 else 0x14 // RST or RST+ACK

        return if (version == 6) {
            wrapIpv6TcpRst(
                srcIp = dstIp,
                dstIp = srcIp,
                srcPort = dstPort,
                dstPort = srcPort,
                seq = replySeq,
                ack = replyAck,
                flags = replyFlags
            )
        } else {
            wrapIpv4TcpRst(
                srcIp = dstIp,
                dstIp = srcIp,
                srcPort = dstPort,
                dstPort = srcPort,
                seq = replySeq,
                ack = replyAck,
                flags = replyFlags
            )
        }
    }

    /**
     * Immediately rejects UDP probes to QUIC/DoH (443) or DoQ (853) endpoints routed into
     * the TUN using ICMP Port Unreachable so Chrome falls back instantly to filtered UDP/53.
     */
    fun buildUdpPortUnreachableIfApplicable(packet: ByteArray, length: Int): ByteArray? {
        if (length < 28 || length > packet.size || length > MAX_TUN_PACKET_BYTES) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F

        val ipHeaderLen: Int
        val protocol: Int
        val totalLen: Int
        val srcIp: ByteArray
        val dstIp: ByteArray

        when (version) {
            4 -> {
                ipHeaderLen = (packet[0].toInt() and 0x0F) * 4
                if (ipHeaderLen < 20 || length < ipHeaderLen + 8) return null
                totalLen = readUShort(packet, 2)
                if (totalLen < ipHeaderLen + 8 || totalLen > length) return null
                protocol = packet[9].toInt() and 0xFF
                if (protocol != 17) return null // UDP only
                srcIp = packet.copyOfRange(12, 16)
                dstIp = packet.copyOfRange(16, 20)
            }
            6 -> {
                if (length < 48) return null
                ipHeaderLen = 40
                val payloadLen = readUShort(packet, 4)
                totalLen = 40 + payloadLen
                if (totalLen < 48 || totalLen > length) return null
                protocol = packet[6].toInt() and 0xFF
                if (protocol != 17) return null // UDP only
                srcIp = packet.copyOfRange(8, 24)
                dstIp = packet.copyOfRange(24, 40)
            }
            else -> return null
        }

        val dstPort = readUShort(packet, ipHeaderLen + 2)
        if (dstPort != 443 && dstPort != 853) return null

        val quotedLen = minOf(totalLen, ipHeaderLen + 8)
        return if (version == 6) {
            wrapIpv6PortUnreachable(
                srcIp = dstIp,
                dstIp = srcIp,
                originalPacket = packet,
                quotedLen = quotedLen
            )
        } else {
            wrapIpv4PortUnreachable(
                srcIp = dstIp,
                dstIp = srcIp,
                originalPacket = packet,
                quotedLen = quotedLen
            )
        }
    }

    private fun wrapIpv4PortUnreachable(
        srcIp: ByteArray,
        dstIp: ByteArray,
        originalPacket: ByteArray,
        quotedLen: Int
    ): ByteArray {
        val icmpLen = 8 + quotedLen
        val totalLen = 20 + icmpLen
        val packet = ByteArray(totalLen)
        val buf = ByteBuffer.wrap(packet)

        // Outer IPv4 header
        buf.put(0x45.toByte())
        buf.put(0x00)
        buf.putShort(totalLen.toShort())
        buf.putShort(0)
        buf.putShort(0x4000.toShort())
        buf.put(64.toByte())
        buf.put(1.toByte()) // ICMP
        buf.putShort(0)
        buf.put(srcIp, 0, 4)
        buf.put(dstIp, 0, 4)

        val ipChecksum = onesComplementChecksum(packet, 0, 20)
        packet[10] = ((ipChecksum ushr 8) and 0xFF).toByte()
        packet[11] = (ipChecksum and 0xFF).toByte()

        // ICMP Type 3 (Destination Unreachable), Code 3 (Port Unreachable)
        buf.position(20)
        buf.put(3.toByte())
        buf.put(3.toByte())
        buf.putShort(0) // Checksum placeholder
        buf.putInt(0) // Unused
        buf.put(originalPacket, 0, quotedLen)

        val icmpChecksum = onesComplementChecksum(packet, 20, icmpLen)
        packet[22] = ((icmpChecksum ushr 8) and 0xFF).toByte()
        packet[23] = (icmpChecksum and 0xFF).toByte()

        return packet
    }

    private fun wrapIpv6PortUnreachable(
        srcIp: ByteArray,
        dstIp: ByteArray,
        originalPacket: ByteArray,
        quotedLen: Int
    ): ByteArray {
        val icmpLen = 8 + quotedLen
        val totalLen = 40 + icmpLen
        val packet = ByteArray(totalLen)
        val buf = ByteBuffer.wrap(packet)

        // Outer IPv6 header
        buf.put(0x60.toByte())
        buf.put(0x00)
        buf.putShort(0)
        buf.putShort(icmpLen.toShort())
        buf.put(58.toByte()) // Next header ICMPv6
        buf.put(64.toByte())
        buf.put(srcIp, 0, 16)
        buf.put(dstIp, 0, 16)

        // ICMPv6 Type 1 (Destination Unreachable), Code 4 (Port Unreachable)
        buf.put(1.toByte())
        buf.put(4.toByte())
        buf.putShort(0) // Checksum placeholder
        buf.putInt(0) // Unused
        buf.put(originalPacket, 0, quotedLen)

        val icmpChecksum = computeIpv6TransportChecksum(
            srcIp = srcIp,
            dstIp = dstIp,
            protocol = 58L,
            packet = packet,
            transportOffset = 40,
            transportLen = icmpLen,
            zeroAsAllOnes = false
        )
        packet[42] = ((icmpChecksum ushr 8) and 0xFF).toByte()
        packet[43] = (icmpChecksum and 0xFF).toByte()

        return packet
    }

    private fun wrapIpv4Udp(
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

        // IPv4 header
        buf.put(0x45.toByte()) // Version 4, IHL 5
        buf.put(0x00) // DSCP/ECN
        buf.putShort(totalLen.toShort())
        buf.putShort(0) // Identification
        buf.putShort(0x4000.toShort()) // Don't Fragment
        buf.put(64.toByte()) // TTL
        buf.put(17.toByte()) // Protocol UDP
        buf.putShort(0) // Checksum placeholder
        buf.put(srcIp, 0, 4)
        buf.put(dstIp, 0, 4)

        val ipChecksum = onesComplementChecksum(packet, 0, 20)
        packet[10] = ((ipChecksum ushr 8) and 0xFF).toByte()
        packet[11] = (ipChecksum and 0xFF).toByte()

        // UDP header
        buf.position(20)
        buf.putShort(srcPort.toShort())
        buf.putShort(dstPort.toShort())
        buf.putShort(udpLen.toShort())
        buf.putShort(0) // Checksum placeholder
        buf.put(payload)

        val udpChecksum = computeIpv4UdpChecksum(srcIp, dstIp, packet, 20, udpLen)
        packet[26] = ((udpChecksum ushr 8) and 0xFF).toByte()
        packet[27] = (udpChecksum and 0xFF).toByte()

        return packet
    }

    private fun wrapIpv6Udp(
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

        // IPv6 header
        buf.put(0x60.toByte())
        buf.put(0x00)
        buf.putShort(0)
        buf.putShort(udpLen.toShort())
        buf.put(17.toByte()) // Next header UDP
        buf.put(64.toByte()) // Hop limit
        buf.put(srcIp, 0, 16)
        buf.put(dstIp, 0, 16)

        // UDP header
        buf.putShort(srcPort.toShort())
        buf.putShort(dstPort.toShort())
        buf.putShort(udpLen.toShort())
        buf.putShort(0)
        buf.put(payload)

        val udpChecksum = computeIpv6TransportChecksum(srcIp, dstIp, 17L, packet, 40, udpLen, zeroAsAllOnes = true)
        packet[46] = ((udpChecksum ushr 8) and 0xFF).toByte()
        packet[47] = (udpChecksum and 0xFF).toByte()

        return packet
    }

    private fun wrapIpv4TcpRst(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        seq: Long,
        ack: Long,
        flags: Int
    ): ByteArray {
        val tcpLen = 20
        val totalLen = 20 + tcpLen
        val packet = ByteArray(totalLen)
        val buf = ByteBuffer.wrap(packet)

        // IPv4 header
        buf.put(0x45.toByte())
        buf.put(0x00)
        buf.putShort(totalLen.toShort())
        buf.putShort(0)
        buf.putShort(0x4000.toShort())
        buf.put(64.toByte())
        buf.put(6.toByte()) // TCP
        buf.putShort(0)
        buf.put(srcIp, 0, 4)
        buf.put(dstIp, 0, 4)

        val ipChecksum = onesComplementChecksum(packet, 0, 20)
        packet[10] = ((ipChecksum ushr 8) and 0xFF).toByte()
        packet[11] = (ipChecksum and 0xFF).toByte()

        // TCP header (20 bytes)
        buf.position(20)
        buf.putShort(srcPort.toShort())
        buf.putShort(dstPort.toShort())
        buf.putInt(seq.toInt())
        buf.putInt(ack.toInt())
        buf.put(0x50.toByte()) // data offset = 5 (20 bytes)
        buf.put(flags.toByte())
        buf.putShort(0) // window = 0
        buf.putShort(0) // checksum placeholder
        buf.putShort(0) // urgent pointer = 0

        val tcpChecksum = computeIpv4TransportChecksum(srcIp, dstIp, 6L, packet, 20, tcpLen, zeroAsAllOnes = false)
        packet[36] = ((tcpChecksum ushr 8) and 0xFF).toByte()
        packet[37] = (tcpChecksum and 0xFF).toByte()

        return packet
    }

    private fun wrapIpv6TcpRst(
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        seq: Long,
        ack: Long,
        flags: Int
    ): ByteArray {
        val tcpLen = 20
        val totalLen = 40 + tcpLen
        val packet = ByteArray(totalLen)
        val buf = ByteBuffer.wrap(packet)

        // IPv6 header
        buf.put(0x60.toByte())
        buf.put(0x00)
        buf.putShort(0)
        buf.putShort(tcpLen.toShort())
        buf.put(6.toByte()) // Next header TCP
        buf.put(64.toByte())
        buf.put(srcIp, 0, 16)
        buf.put(dstIp, 0, 16)

        // TCP header (20 bytes)
        buf.putShort(srcPort.toShort())
        buf.putShort(dstPort.toShort())
        buf.putInt(seq.toInt())
        buf.putInt(ack.toInt())
        buf.put(0x50.toByte())
        buf.put(flags.toByte())
        buf.putShort(0)
        buf.putShort(0)
        buf.putShort(0)

        val tcpChecksum = computeIpv6TransportChecksum(srcIp, dstIp, 6L, packet, 40, tcpLen, zeroAsAllOnes = false)
        packet[56] = ((tcpChecksum ushr 8) and 0xFF).toByte()
        packet[57] = (tcpChecksum and 0xFF).toByte()

        return packet
    }

    private fun skipDnsName(data: ByteArray, startOffset: Int): Int? {
        if (startOffset < 0 || startOffset >= data.size) return null
        var offset = startOffset
        var guard = 0
        while (offset < data.size && guard < 128) {
            guard++
            val len = data[offset].toInt() and 0xFF
            if (len == 0) return offset + 1
            if ((len and 0xC0) == 0xC0) {
                return if (offset + 2 <= data.size) offset + 2 else null
            }
            if ((len and 0xC0) != 0 || len > MAX_DNS_LABEL_LENGTH) return null
            if (offset + 1 + len > data.size) return null
            offset += 1 + len
        }
        return null
    }

    private fun readUShort(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
    }

    private fun readUInt(data: ByteArray, offset: Int): Long {
        return ((data[offset].toLong() and 0xFF) shl 24) or
            ((data[offset + 1].toLong() and 0xFF) shl 16) or
            ((data[offset + 2].toLong() and 0xFF) shl 8) or
            (data[offset + 3].toLong() and 0xFF)
    }

    private fun onesComplementChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var idx = offset
        val end = offset + length
        while (idx + 1 < end) {
            sum += readUShort(data, idx)
            idx += 2
        }
        if (idx < end) {
            sum += (data[idx].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return (sum.inv() and 0xFFFF).toInt()
    }

    private fun computeIpv4UdpChecksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        packet: ByteArray,
        udpOffset: Int,
        udpLen: Int
    ): Int {
        return computeIpv4TransportChecksum(srcIp, dstIp, 17L, packet, udpOffset, udpLen, zeroAsAllOnes = true)
    }

    private fun computeIpv4TransportChecksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        protocol: Long,
        packet: ByteArray,
        transportOffset: Int,
        transportLen: Int,
        zeroAsAllOnes: Boolean
    ): Int {
        var sum = 0L
        sum += readUShort(srcIp, 0)
        sum += readUShort(srcIp, 2)
        sum += readUShort(dstIp, 0)
        sum += readUShort(dstIp, 2)
        sum += protocol
        sum += transportLen.toLong()

        var idx = transportOffset
        val end = transportOffset + transportLen
        while (idx + 1 < end) {
            sum += readUShort(packet, idx)
            idx += 2
        }
        if (idx < end) {
            sum += (packet[idx].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        val result = (sum.inv() and 0xFFFF).toInt()
        return if (zeroAsAllOnes && result == 0) 0xFFFF else result
    }

    private fun computeIpv6TransportChecksum(
        srcIp: ByteArray,
        dstIp: ByteArray,
        protocol: Long,
        packet: ByteArray,
        transportOffset: Int,
        transportLen: Int,
        zeroAsAllOnes: Boolean
    ): Int {
        var sum = 0L
        for (i in 0 until 16 step 2) sum += readUShort(srcIp, i)
        for (i in 0 until 16 step 2) sum += readUShort(dstIp, i)
        sum += transportLen.toLong()
        sum += protocol

        var idx = transportOffset
        val end = transportOffset + transportLen
        while (idx + 1 < end) {
            sum += readUShort(packet, idx)
            idx += 2
        }
        if (idx < end) {
            sum += (packet[idx].toInt() and 0xFF) shl 8
        }
        while ((sum ushr 16) != 0L) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        val result = (sum.inv() and 0xFFFF).toInt()
        return if (zeroAsAllOnes && result == 0) 0xFFFF else result
    }
}
