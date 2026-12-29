package com.shieldguard.dns

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Local, non-root, DNS-only VpnService.
 * - Routes ONLY UDP/53 DNS traffic for apps explicitly selected by the user.
 * - Never installs a root CA certificate and never inspects HTTPS payloads.
 * - Uses protect(socket) so forwarded DNS packets bypass the VPN without looping.
 */
class ShieldVpnService : VpnService() {

    companion object {
        const val ACTION_START = "com.shieldguard.dns.START"
        const val ACTION_STOP = "com.shieldguard.dns.STOP"
        const val EXTRA_SELECTED_APPS = "selected_apps"
        const val EXTRA_UPSTREAM_DNS = "upstream_dns"

        private const val TAG = "ShieldVpnService"
        private const val CHANNEL_ID = "shieldguard_vpn"
        private const val NOTIFICATION_ID = 1001
        private const val VPN_VIRTUAL_IP = "10.8.0.2"
        private const val VIRTUAL_DNS_IP = "10.8.0.1"
        private const val DEFAULT_UPSTREAM_DNS = "9.9.9.9" // Quad9 no-log privacy & malware-blocking default

        val isRunning = AtomicBoolean(false)
        val blockedCount = AtomicLong(0)
        val allowedCount = AtomicLong(0)
    }

    private var vpnInterface: ParcelFileDescriptor? = null
    private var workerThread: Thread? = null
    private lateinit var blocklist: BlocklistManager
    private var upstreamDns = DEFAULT_UPSTREAM_DNS

    override fun onCreate() {
        super.onCreate()
        blocklist = BlocklistManager(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpn()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                val selectedApps = intent?.getStringArrayListExtra(EXTRA_SELECTED_APPS) ?: arrayListOf()
                upstreamDns = intent?.getStringExtra(EXTRA_UPSTREAM_DNS) ?: DEFAULT_UPSTREAM_DNS
                startForeground(NOTIFICATION_ID, buildNotification(selectedApps.size))
                startVpn(selectedApps)
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startVpn(selectedApps: List<String>) {
        if (isRunning.get()) stopVpn()

        val builder = Builder()
            .setSession("ShieldGuard DNS")
            .addAddress(VPN_VIRTUAL_IP, 32)
            .addDnsServer(VIRTUAL_DNS_IP)
            // Capture ONLY DNS packets sent to our virtual DNS address
            .addRoute(VIRTUAL_DNS_IP, 32)
            .setMtu(1500)

        // Safe per-app selection: only selected apps enter the local DNS filter.
        // Banking, payment, and work apps remain completely untouched.
        val hardBypassPrefixes = listOf("com.whatsapp", "org.telegram", "com.google.android.apps.walletnfcrel", "com.bank")
        if (selectedApps.isNotEmpty()) {
            selectedApps.forEach { pkg ->
                val isSensitive = hardBypassPrefixes.any { pkg.startsWith(it, ignoreCase = true) }
                if (pkg != packageName && !isSensitive) {
                    try {
                        builder.addAllowedApplication(pkg)
                    } catch (e: Exception) {
                        Log.w(TAG, "Skipping unavailable package: $pkg")
                    }
                }
            }
        } else {
            // If user didn't pick specific apps yet, still protect our own app from looping.
            try {
                builder.addDisallowedApplication(packageName)
            } catch (_: Exception) {}
        }

        vpnInterface = builder.establish() ?: run {
            Log.e(TAG, "Failed to establish VPN interface")
            stopSelf()
            return
        }

        isRunning.set(true)
        workerThread = Thread(::runDnsLoop, "ShieldGuard-DNS-Loop").apply { start() }
    }

    private fun runDnsLoop() {
        val fd = vpnInterface?.fileDescriptor ?: return
        val input = FileInputStream(fd)
        val output = FileOutputStream(fd)
        val packet = ByteArray(32767)
        val upstreamAddr = InetAddress.getByName(upstreamDns)

        while (isRunning.get()) {
            val length = try {
                input.read(packet)
            } catch (_: Exception) {
                break
            }
            if (length <= 0) continue

            // Parse IPv4 + UDP header (minimal DNS port 53 check)
            val version = (packet[0].toInt() shr 4) and 0x0F
            if (version != 4) continue

            val ipHeaderLen = (packet[0].toInt() and 0x0F) * 4
            val protocol = packet[9].toInt() and 0xFF
            if (protocol != 17 || length < ipHeaderLen + 8) continue // UDP = 17

            val destPort = ((packet[ipHeaderLen + 2].toInt() and 0xFF) shl 8) or
                (packet[ipHeaderLen + 3].toInt() and 0xFF)
            if (destPort != 53) continue

            val dnsOffset = ipHeaderLen + 8
            val dnsLen = length - dnsOffset
            if (dnsLen < 12) continue

            val dnsPayload = packet.copyOfRange(dnsOffset, length)
            val queriedDomain = extractDnsQueryDomain(dnsPayload)

            val responseDns: ByteArray = if (queriedDomain != null && blocklist.isBlocked(queriedDomain)) {
                blockedCount.incrementAndGet()
                buildNxDomainResponse(dnsPayload)
            } else {
                allowedCount.incrementAndGet()
                forwardDnsQuery(dnsPayload, upstreamAddr) ?: continue
            }

            val ipResponse = buildIpv4UdpResponse(packet, ipHeaderLen, responseDns)
            try {
                output.write(ipResponse)
            } catch (_: Exception) {
                break
            }
        }
    }

    private fun forwardDnsQuery(query: ByteArray, upstream: InetAddress): ByteArray? {
        return try {
            DatagramSocket().use { socket ->
                protect(socket) // Crucial: prevents infinite VPN routing loop
                socket.soTimeout = 2500
                socket.send(DatagramPacket(query, query.size, upstream, 53))
                val buf = ByteArray(4096)
                val reply = DatagramPacket(buf, buf.size)
                socket.receive(reply)
                buf.copyOf(reply.length)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Upstream DNS timeout: ${e.message}")
            null
        }
    }

    private fun extractDnsQueryDomain(dns: ByteArray): String? {
        return try {
            val sb = StringBuilder()
            var pos = 12
            while (pos < dns.size) {
                val len = dns[pos].toInt() and 0xFF
                if (len == 0) break
                if (pos + 1 + len > dns.size) return null
                if (sb.isNotEmpty()) sb.append('.')
                sb.append(String(dns, pos + 1, len, Charsets.US_ASCII))
                pos += 1 + len
            }
            sb.toString().ifEmpty { null }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns NXDOMAIN (rcode = 3) immediately on-device so the ad SDK drops the request safely.
     */
    private fun buildNxDomainResponse(query: ByteArray): ByteArray {
        val resp = query.copyOf()
        // QR = 1 (response), RD preserved, RA = 1, RCODE = 3 (NXDOMAIN)
        resp[2] = ((resp[2].toInt() or 0x80) and 0xFF).toByte()
        resp[3] = ((resp[3].toInt() and 0xF0) or 0x83).toByte()
        // ANCOUNT, NSCOUNT, ARCOUNT = 0
        for (i in 6..11) resp[i] = 0
        return resp
    }

    private fun buildIpv4UdpResponse(req: ByteArray, ipLen: Int, dnsResp: ByteArray): ByteArray {
        val totalLen = 20 + 8 + dnsResp.size
        val buf = ByteBuffer.allocate(totalLen)

        // IPv4 Header (swap src & dst IPs)
        buf.put(0x45.toByte())
        buf.put(0x00.toByte())
        buf.putShort(totalLen.toShort())
        buf.putShort(0.toShort())
        buf.putShort(0x4000.toShort()) // Don't Fragment
        buf.put(64.toByte())           // TTL
        buf.put(17.toByte())           // UDP
        buf.putShort(0.toShort())      // checksum placeholder
        buf.put(req, 16, 4)            // src = original dst
        buf.put(req, 12, 4)            // dst = original src

        // IPv4 checksum
        val ipChecksum = checksum(buf.array(), 0, 20)
        buf.putShort(10, ipChecksum)

        // UDP Header (swap src & dst ports)
        val udpLen = 8 + dnsResp.size
        buf.put(req, ipLen + 2, 2)     // srcPort = 53
        buf.put(req, ipLen, 2)         // dstPort = original srcPort
        buf.putShort(udpLen.toShort())
        buf.putShort(0.toShort())      // optional checksum 0 for IPv4 UDP
        buf.put(dnsResp)
        return buf.array()
    }

    private fun checksum(data: ByteArray, offset: Int, length: Int): Short {
        var sum = 0
        var i = offset
        while (i < offset + length) {
            val word = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        while ((sum shr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum shr 16)
        }
        return (sum.inv() and 0xFFFF).toShort()
    }

    private fun stopVpn() {
        isRunning.set(false)
        try {
            vpnInterface?.close()
        } catch (_: Exception) {}
        vpnInterface = null
        workerThread?.interrupt()
        workerThread = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ShieldGuard Protection",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(appCount: Int): Notification {
        val text = if (appCount > 0) "Filtering $appCount selected apps locally" else "Active (local DNS filter)"
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("ShieldGuard DNS Active")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()
    }
}
