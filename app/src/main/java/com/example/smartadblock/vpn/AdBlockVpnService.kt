package com.example.smartadblock.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.smartadblock.data.AdBlockDatabase
import com.example.smartadblock.data.BlockLog
import kotlinx.coroutines.*
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

class AdBlockVpnService : VpnService() {
    companion object {
        const val ACTION_START = "com.example.smartadblock.START"
        private const val CHANNEL = "smart_adblock"
        @Volatile var customBlockedDomains: Set<String> = emptySet()
        private val knownAdDomains = setOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adservice.google.com", "adnxs.com", "adsrvr.org", "scorecardresearch.com",
            "app-measurement.com", "adcolony.com", "unityads.unity3d.com",
            "applovin.com", " ironsrc.com".trim(), "vungle.com", "outbrain.com",
            "taboola.com", "popads.net", "propellerads.com"
        )
    }

    private var vpnInterface: ParcelFileDescriptor? = null
    private var job: Job? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dao by lazy { AdBlockDatabase.get(this).logDao() }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_START) startProtection()
        return START_STICKY
    }

    private fun startProtection() {
        if (vpnInterface != null) return
        createNotificationChannel()
        startForeground(42, notification())
        try {
            vpnInterface = Builder()
                .setSession("Smart AdBlock")
                .addAddress("10.10.0.1", 32)
                .addDnsServer("10.10.0.1")
                .addRoute("10.10.0.1", 32)
                .setMtu(1500)
                .establish()
            val pfd = vpnInterface ?: return
            job = serviceScope.launch { readTun(pfd) }
        } catch (e: Exception) {
            stopSelf()
        }
    }

    private suspend fun readTun(pfd: ParcelFileDescriptor) {
        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val buffer = ByteArray(32767)
        while (currentCoroutineContext().isActive) {
            try {
                val length = input.read(buffer)
                if (length <= 0) continue
                val packet = buffer.copyOf(length)
                val parsed = DnsPacket.parse(packet) ?: continue
                val domain = parsed.domain
                val shouldBlock = isBlocked(domain)
                val dnsResponse = if (shouldBlock) DnsPacket.nxdomain(parsed.dnsQuery)
                                  else queryUpstream(parsed.dnsQuery)
                if (dnsResponse != null) {
                    val responsePacket = DnsPacket.buildIpv4UdpResponse(
                        packet, parsed.ipHeaderLength, parsed.udpLength, dnsResponse
                    )
                    output.write(responsePacket)
                }
                dao.insert(
                    BlockLog(
                        domain = domain,
                        blocked = shouldBlock,
                        reason = if (shouldBlock) "Liste de blocage" else "DNS transmis"
                    )
                )
            } catch (_: SocketTimeoutException) {
                continue
            } catch (_: Exception) {
                // Ignore malformed or unsupported packets; the VPN remains alive.
            }
        }
    }

    private fun isBlocked(domain: String): Boolean {
        val d = domain.trimEnd('.').lowercase()
        return customBlockedDomains.any { d == it || d.endsWith(".$it") } ||
            knownAdDomains.any { d == it || d.endsWith(".$it") }
    }

    private fun queryUpstream(query: ByteArray): ByteArray? {
        // protect() prevents the upstream DNS socket from looping back into this VPN.
        DatagramSocket().use { socket ->
            if (!protect(socket)) return null
            socket.soTimeout = 3500
            val address = InetAddress.getByName("1.1.1.1")
            socket.send(DatagramPacket(query, query.size, address, 53))
            val data = ByteArray(4096)
            val response = DatagramPacket(data, data.size)
            socket.receive(response)
            return data.copyOf(response.length)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL, "Smart AdBlock", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setContentTitle("Smart AdBlock actif")
            .setContentText("Filtrage DNS local en cours")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()

    override fun onDestroy() {
        job?.cancel()
        vpnInterface?.close()
        vpnInterface = null
        serviceScope.cancel()
        super.onDestroy()
    }
}
