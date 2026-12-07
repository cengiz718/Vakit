package com.cengiz718.vakittvpro

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object NetworkPrivacyManager {

    val dnsPresets = listOf(
        "Otomatik (Sistem)" to "",
        "Cloudflare (1.1.1.1)" to "1.1.1.1",
        "Google (8.8.8.8)" to "8.8.8.8",
        "AdGuard (94.140.14.14)" to "94.140.14.14",
        "Quad9 (9.9.9.9)" to "9.9.9.9"
    )

    fun isSystemVpnActive(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    fun privateDnsHostname(dnsIp: String): String = when (dnsIp) {
        "8.8.8.8" -> "dns.google"
        "1.1.1.1" -> "one.one.one.one"
        "94.140.14.14" -> "dns.adguard-dns.com"
        "9.9.9.9" -> "dns.quad9.net"
        else -> ""
    }

    fun openPrivateDnsSettings(context: Context) {
        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Settings.ACTION_PRIVATE_DNS_SETTINGS
        } else {
            Settings.ACTION_WIRELESS_SETTINGS
        }
        runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun openSystemVpnSettings(context: Context) {
        val intent = Intent(Settings.ACTION_VPN_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun startDnsVpn(context: Context, dnsIp: String) {
        val intent = Intent(context, VakitDnsVpnService::class.java).apply {
            action = VakitDnsVpnService.ACTION_START
            putExtra(VakitDnsVpnService.EXTRA_DNS_IP, dnsIp.ifBlank { "1.1.1.1" })
        }
        context.startService(intent)
    }

    fun stopDnsVpn(context: Context) {
        val intent = Intent(context, VakitDnsVpnService::class.java).apply {
            action = VakitDnsVpnService.ACTION_STOP
        }
        context.startService(intent)
    }

    suspend fun resolveDoH(hostname: String, dnsIp: String = "1.1.1.1"): String? = withContext(Dispatchers.IO) {
        runCatching {
            val endpoint = when (dnsIp) {
                "8.8.8.8" -> "https://dns.google/resolve?name=$hostname&type=A"
                else -> "https://cloudflare-dns.com/dns-query?name=$hostname&type=A"
            }
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Accept", "application/dns-json")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val answers = JSONObject(body).optJSONArray("Answer") ?: return@runCatching null
            for (i in 0 until answers.length()) {
                val item = answers.optJSONObject(i) ?: continue
                if (item.optInt("type", -1) == 1) {
                    return@runCatching item.optString("data", "").ifBlank { null }
                }
            }
            null
        }.getOrNull()
    }
}

class VakitDnsVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpnTunnel()
                stopSelf()
            }
            ACTION_START -> {
                val dnsIp = intent.getStringExtra(EXTRA_DNS_IP)?.ifBlank { "1.1.1.1" } ?: "1.1.1.1"
                startVpnTunnel(dnsIp)
            }
        }
        return START_STICKY
    }

    private fun startVpnTunnel(dnsIp: String) {
        stopVpnTunnel()
        runCatching {
            val builder = Builder()
                .setSession("VakitTV DNS")
                .addAddress("10.111.222.1", 32)
                .addDnsServer(dnsIp)
            vpnInterface = builder.establish()
        }
    }

    private fun stopVpnTunnel() {
        runCatching { vpnInterface?.close() }
        vpnInterface = null
    }

    override fun onRevoke() {
        stopVpnTunnel()
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpnTunnel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.cengiz718.vakittvpro.DNS_VPN_START"
        const val ACTION_STOP = "com.cengiz718.vakittvpro.DNS_VPN_STOP"
        const val EXTRA_DNS_IP = "extra_dns_ip"
    }
}
