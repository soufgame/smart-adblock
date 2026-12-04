package com.example.smartadblock.vpn

import java.nio.ByteBuffer
import java.nio.ByteOrder

data class ParsedDns(val domain: String, val dnsQuery: ByteArray, val ipHeaderLength: Int, val udpLength: Int)

object DnsPacket {
    fun parse(packet: ByteArray): ParsedDns? {
        if (packet.size < 28) return null
        val version = (packet[0].toInt() ushr 4) and 0xF
        if (version != 4) return null // MVP: IPv4 UDP DNS only
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (packet.size < ihl + 8 + 12) return null
        if ((packet[9].toInt() and 0xFF) != 17) return null // UDP only
        val udpOffset = ihl
        val destPort = u16(packet, udpOffset + 2)
        if (destPort != 53) return null
        val udpLength = u16(packet, udpOffset + 4)
        val dnsOffset = udpOffset + 8
        if (dnsOffset + 12 > packet.size || udpLength < 20) return null
        val dns = packet.copyOfRange(dnsOffset, minOf(packet.size, udpOffset + udpLength))
        val domain = decodeQuestionName(dns) ?: return null
        return ParsedDns(domain, dns, ihl, udpLength)
    }

    private fun decodeQuestionName(dns: ByteArray): String? {
        var i = 12
        val labels = mutableListOf<String>()
        while (i < dns.size) {
            val size = dns[i++].toInt() and 0xFF
            if (size == 0) break
            if ((size and 0xC0) != 0 || size > 63 || i + size > dns.size) return null
            labels += String(dns, i, size, Charsets.US_ASCII)
            i += size
        }
        return labels.takeIf { it.isNotEmpty() }?.joinToString(".")?.lowercase()
    }

    fun nxdomain(query: ByteArray): ByteArray {
        val response = query.copyOf()
        if (response.size >= 12) {
            response[2] = 0x81.toByte()
            response[3] = 0x83.toByte() // response + recursion available + NXDOMAIN
            response[6] = 0; response[7] = 0
            response[8] = 0; response[9] = 0
            response[10] = 0; response[11] = 0
        }
        return response
    }

    fun buildIpv4UdpResponse(request: ByteArray, ipHeaderLength: Int, udpLength: Int, dns: ByteArray): ByteArray {
        val requestUdp = ipHeaderLength
        val sourceIp = request.copyOfRange(12, 16)
        val destIp = request.copyOfRange(16, 20)
        val sourcePort = request.copyOfRange(requestUdp, requestUdp + 2)
        val destPort = request.copyOfRange(requestUdp + 2, requestUdp + 4)
        val udpLen = 8 + dns.size
        val totalLen = 20 + udpLen
        val out = ByteArray(totalLen)
        out[0] = 0x45
        out[1] = 0
        put16(out, 2, totalLen)
        put16(out, 4, 0)
        put16(out, 6, 0x4000)
        out[8] = 64
        out[9] = 17
        System.arraycopy(destIp, 0, out, 12, 4)
        System.arraycopy(sourceIp, 0, out, 16, 4)
        put16(out, 10, checksum(out, 0, 20))
        System.arraycopy(destPort, 0, out, 20, 2)
        System.arraycopy(sourcePort, 0, out, 22, 2)
        put16(out, 24, udpLen)
        System.arraycopy(dns, 0, out, 28, dns.size)
        // IPv4 UDP checksum 0 means checksum omitted and is valid.
        return out
    }

    private fun checksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        while (i < offset + length - 1) {
            sum += (((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)).toLong()
            i += 2
        }
        if (length % 2 == 1) sum += ((data[offset + length - 1].toInt() and 0xFF) shl 8).toLong()
        while ((sum ushr 16) != 0L) sum = (sum and 0xFFFF) + (sum ushr 16)
        return sum.inv().toInt() and 0xFFFF
    }

    private fun u16(a: ByteArray, i: Int) = ((a[i].toInt() and 0xFF) shl 8) or (a[i + 1].toInt() and 0xFF)
    private fun put16(a: ByteArray, i: Int, v: Int) { a[i] = (v ushr 8).toByte(); a[i + 1] = v.toByte() }
}
