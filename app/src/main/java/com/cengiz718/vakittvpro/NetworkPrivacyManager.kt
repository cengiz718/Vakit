package com.cengiz718.vakittvpro

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings

/**
 * Android's own Private DNS settings shortcut.
 * This app does not create a packet-forwarding VPN tunnel.
 */
object NetworkPrivacyManager {
    val dnsPresets = listOf(
        "Otomatik (Sistem)" to "",
        "Google (8.8.8.8)" to "8.8.8.8",
        "Cloudflare (1.1.1.1)" to "1.1.1.1",
        "AdGuard (94.140.14.14)" to "94.140.14.14",
        "Quad9 (9.9.9.9)" to "9.9.9.9"
    )

    fun isSystemVpnActive(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }

    fun privateDnsHostname(dnsIp: String): String = when (dnsIp) {
        "8.8.8.8" -> "dns.google"
        "1.1.1.1" -> "one.one.one.one"
        "94.140.14.14" -> "dns.adguard-dns.com"
        "9.9.9.9" -> "dns.quad9.net"
        else -> ""
    }

    fun openPrivateDnsSettings(context: Context) {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK
        runCatching {
            context.startActivity(Intent("android.settings.PRIVATE_DNS_SETTINGS").addFlags(flags))
        }.onFailure {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(flags))
            }
        }
    }
}
