package com.fanix.connect.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import java.net.Inet4Address
import java.net.NetworkInterface

data class NetState(
    val wifi: Boolean,
    val ssid: String?,
    val ip: String?,
    val internet: Boolean,
    val localOk: Boolean,
)

object NetInfo {

    @Suppress("DEPRECATION")
    fun read(ctx: Context): NetState {
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            var wifi = false
            var wifiValidated = false
            for (n in cm.allNetworks) {
                val c = cm.getNetworkCapabilities(n) ?: continue
                if (c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    wifi = true
                    if (c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) wifiValidated = true
                }
            }
            val ip = localIp()
            val active = cm.activeNetwork
            val activeCaps = if (active != null) cm.getNetworkCapabilities(active) else null
            val internet = if (wifi) wifiValidated
            else activeCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            NetState(
                wifi = wifi || ip != null,
                ssid = ssid(ctx),
                ip = ip,
                internet = internet,
                localOk = ip != null,
            )
        } catch (e: Exception) {
            NetState(false, null, null, false, false)
        }
    }

    @Suppress("DEPRECATION")
    private fun ssid(ctx: Context): String? {
        return try {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val raw = wm.connectionInfo?.ssid ?: return null
            val s = raw.trim('"')
            if (s.isBlank() || s == "<unknown ssid>") null else s
        } catch (e: Exception) {
            null
        }
    }

    /** Adresse IPv4 locale du Wi-Fi (ou du point d'accès si ce téléphone partage sa connexion). */
    private fun localIp(): String? {
        return try {
            val all = NetworkInterface.getNetworkInterfaces()?.toList() ?: return null
            val up = all.filter { it.isUp && !it.isLoopback }
            val preferred = up.filter {
                val n = it.name
                n.startsWith("wlan") || n.startsWith("p2p") || n.startsWith("ap") || n.startsWith("swlan") || n.startsWith("eth")
            }
            for (itf in preferred) {
                val ip = itf.inetAddresses.toList()
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { it.isSiteLocalAddress }
                    ?.hostAddress
                if (ip != null) return ip
            }
            null
        } catch (e: Exception) {
            null
        }
    }
}
