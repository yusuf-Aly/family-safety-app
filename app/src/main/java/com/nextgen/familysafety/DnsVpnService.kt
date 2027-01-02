package com.nextgen.familysafety

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.concurrent.thread

/**
 * Local VPN DNS filter.
 * Only DNS traffic is routed here (10.0.0.1/32), so it works in every
 * browser including Incognito, without touching page content.
 * Blocked domains get NXDOMAIN. Others are forwarded to Cloudflare
 * for Families (1.1.1.3), which itself blocks adult/malware domains,
 * so adult sites are blocked even if not in our list. Known
 * DNS-over-HTTPS endpoints are blocked so browsers fall back to
 * this filter instead of bypassing it.
 * Report stores domain names only — never page content or search queries.
 */
class DnsVpnService : VpnService() {

    @Volatile private var running = false
    private var tun: ParcelFileDescriptor? = null
    private val seenVisited = HashSet<String>()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_PAUSE) {
            // Temporary Payment Mode pause: filter restarts automatically
            // after the window (website_filter_wanted stays true).
            running = false; isRunning = false
            try { tun?.close() } catch (e: Exception) { /* ignore */ }
            Prefs.log(this, "VPN_PAUSED", "Website filter paused for Payment Mode")
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP) {
            Prefs.setWebsiteFilterWanted(this, false)
            running = false; isRunning = false
            try { tun?.close() } catch (e: Exception) { /* ignore */ }
            Prefs.log(this, "VPN_OFF", "Website filter stopped by parent")
            stopSelf()
            return START_NOT_STICKY
        }
        if (running) return START_STICKY
        val builder = Builder()
            .setSession("Family Safety Filter")
            .addAddress("10.0.0.2", 32)
            .addDnsServer("10.0.0.1")
            .addRoute("10.0.0.1", 32)
        // Payment/banking apps bypass this filter completely.
        for (pkg in PAYMENT_PACKAGES) {
            try { builder.addDisallowedApplication(pkg) } catch (e: Exception) { /* not installed */ }
        }
        tun = builder.establish()
        if (tun == null) {
            Prefs.log(this, "VPN_ERROR", "Could not start website filter")
            stopSelf()
            return START_NOT_STICKY
        }
        running = true; isRunning = true
        Prefs.log(this, "VPN_ON", "Website filter started")
        thread(name = "dns-filter") { runLoop() }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false; isRunning = false
        try { tun?.close() } catch (e: Exception) { /* ignore */ }
        Prefs.log(this, "VPN_OFF", "Website filter stopped")
        super.onDestroy()
    }

    override fun onRevoke() {
        Prefs.setWebsiteFilterWanted(this, false)
        running = false; isRunning = false
        Prefs.log(this, "VPN_REVOKED", "Website filter permission revoked")
        super.onRevoke()
    }

    private fun runLoop() {
        val input = FileInputStream(tun!!.fileDescriptor)
        val output = FileOutputStream(tun!!.fileDescriptor)
        val buffer = ByteArray(32767)
        while (running) {
            val length = try { input.read(buffer) } catch (e: Exception) { -1 }
            if (length <= 0) continue
            try {
                handlePacket(buffer.copyOf(length), output)
            } catch (e: Exception) {
                // Ignore malformed packets.
            }
        }
    }

    private fun handlePacket(packet: ByteArray, output: FileOutputStream) {
        if (packet.size < 28) return
        val version = (packet[0].toInt() shr 4) and 0xF
        if (version != 4) return
        val ihl = (packet[0].toInt() and 0xF) * 4
        if (packet[9].toInt() != 17) return // UDP only
        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)
        val srcPort = u16(packet, ihl)
        val dstPort = u16(packet, ihl + 2)
        if (dstPort != 53) return
        val dns = packet.copyOfRange(ihl + 8, packet.size)
        val domain = parseQName(dns) ?: return

        if (Blocklist.isBlocked(domain)) {
            Prefs.logDomain(this, domain, blocked = true)
            val response = buildNxDomain(dns)
            output.write(buildUdpPacket(dstIp, srcIp, 53, srcPort, response))
            return
        }
        if (seenVisited.add(domain)) Prefs.logDomain(this, domain, blocked = false)

        // Forward to family-safe upstream DNS; try the secondary if the
        // primary times out, so one slow server does not break browsing
        // or push the browser to an unfiltered fallback.
        for (upstream in listOf("1.1.1.3", "1.0.0.3")) {
            val socket = DatagramSocket()
            try {
                protect(socket)
                socket.soTimeout = 2500
                socket.send(
                    DatagramPacket(dns, dns.size, InetAddress.getByName(upstream), 53)
                )
                val respBuffer = ByteArray(4096)
                val respPacket = DatagramPacket(respBuffer, respBuffer.size)
                socket.receive(respPacket)
                val response = respBuffer.copyOf(respPacket.length)
                output.write(buildUdpPacket(dstIp, srcIp, 53, srcPort, response))
                return
            } catch (e: Exception) {
                // Try next upstream.
            } finally {
                socket.close()
            }
        }
    }

    private fun parseQName(dns: ByteArray): String? {
        if (dns.size < 13) return null
        val labels = mutableListOf<String>()
        var i = 12
        while (i < dns.size) {
            val len = dns[i].toInt() and 0xFF
            if (len == 0) break
            if (i + 1 + len > dns.size) return null
            labels.add(String(dns, i + 1, len, Charsets.US_ASCII))
            i += 1 + len
        }
        return labels.joinToString(".").lowercase().ifEmpty { null }
    }

    private fun buildNxDomain(query: ByteArray): ByteArray {
        // Copy header + question, set response flags + NXDOMAIN (rcode 3).
        var end = 12
        while (end < query.size && query[end].toInt() != 0) {
            end += (query[end].toInt() and 0xFF) + 1
        }
        end = minOf(end + 5, query.size) // root label + qtype + qclass
        val resp = query.copyOf(end)
        resp[2] = 0x81.toByte()
        resp[3] = 0x83.toByte() // NXDOMAIN
        resp[6] = 0; resp[7] = 0 // ANCOUNT
        resp[8] = 0; resp[9] = 0 // NSCOUNT
        resp[10] = 0; resp[11] = 0 // ARCOUNT
        return resp
    }

    private fun buildUdpPacket(
        srcIp: ByteArray, dstIp: ByteArray, srcPort: Int, dstPort: Int, payload: ByteArray
    ): ByteArray {
        val total = 20 + 8 + payload.size
        val packet = ByteArray(total)
        packet[0] = 0x45
        packet[2] = (total shr 8).toByte(); packet[3] = total.toByte()
        packet[8] = 64 // TTL
        packet[9] = 17 // UDP
        System.arraycopy(srcIp, 0, packet, 12, 4)
        System.arraycopy(dstIp, 0, packet, 16, 4)
        val checksum = ipChecksum(packet, 20)
        packet[10] = (checksum shr 8).toByte(); packet[11] = checksum.toByte()
        packet[20] = (srcPort shr 8).toByte(); packet[21] = srcPort.toByte()
        packet[22] = (dstPort shr 8).toByte(); packet[23] = dstPort.toByte()
        val udpLen = 8 + payload.size
        packet[24] = (udpLen shr 8).toByte(); packet[25] = udpLen.toByte()
        // UDP checksum 0 is valid for IPv4.
        System.arraycopy(payload, 0, packet, 28, payload.size)
        return packet
    }

    private fun ipChecksum(data: ByteArray, length: Int): Int {
        var sum = 0
        var i = 0
        while (i < length - 1) {
            sum += ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            i += 2
        }
        while (sum shr 16 != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        return sum.inv() and 0xFFFF
    }

    private fun u16(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)

    companion object {
        const val ACTION_STOP = "com.nextgen.familysafety.STOP_VPN"
        const val ACTION_PAUSE = "com.nextgen.familysafety.PAUSE_VPN"
        val PAYMENT_PACKAGES = listOf(
            "com.phonepe.app", "com.google.android.apps.nbu.paisa.user",
            "net.one97.paytm", "in.org.npci.upiapp",
            "com.amazon.mShop.android.shopping", "com.whatsapp",
            "com.dreamplug.androidapp", "com.freecharge.android",
            "com.mobikwik_new", "in.amazon.mShop.android.shopping"
        )
        @Volatile var isRunning: Boolean = false
    }
}
