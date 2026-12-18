package net.tracenet.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import net.tracenet.app.domain.VpnCaptureBus
import java.io.FileInputStream
import java.net.InetAddress

class TraceVpnService : VpnService() {

    companion object {
        const val ACTION_START = "net.tracenet.app.VPN_START"
        const val ACTION_STOP = "net.tracenet.app.VPN_STOP"
        private const val CHANNEL_ID = "tracenet_vpn_capture"
        private const val NOTIF_ID = 4091
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunInterface: ParcelFileDescriptor? = null
    private var readerJob: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopCapture()
                stopSelf()
            }
            else -> startCapture()
        }
        return START_NOT_STICKY
    }

    private fun startCapture() {
        if (tunInterface != null) return
        ensureNotificationChannel()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("TRACENET // IP INTEL")
            .setContentText("Local packet header capture active")
            .setOngoing(true)
            .build()
        startForeground(NOTIF_ID, notification)

        runCatching {
            val builder = Builder()
                .setSession("TraceNet-IpIntel")
                .addAddress("10.8.0.2", 32)
                .addRoute("0.0.0.0", 0)
                .addDisallowedApplication(packageName)
                .setMtu(1500)
            tunInterface = builder.establish()
        }.onSuccess {
            val fd = tunInterface ?: return
            VpnCaptureBus.setRunning(true)
            readerJob = scope.launch {
                val input = FileInputStream(fd.fileDescriptor)
                val packet = ByteArray(32767)
                while (isActive) {
                    val len = runCatching { input.read(packet) }.getOrElse { -1 }
                    if (len < 0) break
                    if (len >= 20) {
                        parseIpHeader(packet, len)
                    }
                }
            }
        }.onFailure {
            VpnCaptureBus.setRunning(false)
            stopSelf()
        }
    }

    private fun parseIpHeader(buf: ByteArray, length: Int) {
        val version = (buf[0].toInt() ushr 4) and 0xF
        if (version == 4 && length >= 20) {
            val ihl = (buf[0].toInt() and 0x0F) * 4
            val proto = buf[9].toInt() and 0xFF
            val dstBytes = buf.copyOfRange(16, 20)
            val dstIp = runCatching { InetAddress.getByAddress(dstBytes).hostAddress }.getOrNull() ?: return
            val dstPort = if ((proto == 6 || proto == 17) && length >= ihl + 4) {
                ((buf[ihl + 2].toInt() and 0xFF) shl 8) or (buf[ihl + 3].toInt() and 0xFF)
            } else {
                0
            }
            val protoLabel = when (proto) {
                6 -> "TCP"
                17 -> "UDP"
                else -> "IP/$proto"
            }
            VpnCaptureBus.emitIp(dstIp, protoLabel, dstPort)
        } else if (version == 6 && length >= 40) {
            val dstBytes = buf.copyOfRange(24, 40)
            val dstIp = runCatching { InetAddress.getByAddress(dstBytes).hostAddress }.getOrNull() ?: return
            VpnCaptureBus.emitIp(dstIp, "IPv6", 0)
        }
    }

    private fun stopCapture() {
        VpnCaptureBus.setRunning(false)
        readerJob?.cancel()
        readerJob = null
        runCatching { tunInterface?.close() }
        tunInterface = null
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        stopCapture()
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        val mgr = getSystemService(NotificationManager::class.java)
        if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
            mgr.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "TraceNet IP Capture",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }
}
