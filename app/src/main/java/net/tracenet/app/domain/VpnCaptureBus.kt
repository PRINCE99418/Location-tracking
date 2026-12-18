package net.tracenet.app.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CapturedPeerIp(
    val ipAddress: String,
    val protocol: String,
    val port: Int,
    val capturedAt: Long = System.currentTimeMillis()
)

object VpnCaptureBus {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _capturedIps = MutableStateFlow<List<CapturedPeerIp>>(emptyList())
    val capturedIps: StateFlow<List<CapturedPeerIp>> = _capturedIps.asStateFlow()

    fun setRunning(running: Boolean) {
        _isRunning.value = running
    }

    fun emitIp(ip: String, protocol: String, port: Int) {
        if (isPrivateOrLoopback(ip)) return
        val current = _capturedIps.value.filterNot { it.ipAddress == ip }
        _capturedIps.value = (listOf(CapturedPeerIp(ip, protocol, port)) + current).take(25)
    }

    fun isCgnat(ip: String): Boolean {
        val parts = ip.split(".")
        if (parts.size != 4) return false
        val a = parts[0].toIntOrNull() ?: return false
        val b = parts[1].toIntOrNull() ?: return false
        return a == 100 && b in 64..127
    }

    fun isHostingAsn(asn: String, org: String): Boolean {
        val combined = "$asn $org".lowercase()
        val keywords = listOf(
            "amazon", "aws", "google cloud", "digitalocean", "hetzner", "ovh",
            "linode", "akamai", "cloudflare", "vultr", "mullvad", "nordvpn",
            "proton", "expressvpn", "hosting", "datacenter", "vps", "choopa"
        )
        return keywords.any { it in combined }
    }

    private fun isPrivateOrLoopback(ip: String): Boolean {
        return ip.startsWith("127.") ||
            ip.startsWith("10.") ||
            ip.startsWith("192.168.") ||
            ip.startsWith("169.254.") ||
            ip.startsWith("224.") ||
            ip.startsWith("255.") ||
            ip == "0.0.0.0" ||
            ip == "::1" ||
            ip.startsWith("fe80:")
    }
}
