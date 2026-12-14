package com.frerox.toolz.util.network

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Android 17 Local Network Protection gate. For apps targeting API 37+, any
 * socket traffic to or from a local address (subnet sweep, mDNS, WoL UDP)
 * requires [PERMISSION]; below 37 the INTERNET permission implicitly covers
 * it. Internet traffic and port-53 traffic to a local DNS server are exempt
 * on the platform — callers must gate only LAN operations, never both.
 */
object LocalNetworkAccess {

    /** Literal kept (not Manifest.permission.*) so minSdk 26 runtimes never touch the API 37 field. */
    const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

    fun isRequired(): Boolean = Build.VERSION.SDK_INT >= 37

    fun isGranted(context: Context): Boolean {
        if (!isRequired()) return true
        return ContextCompat.checkSelfPermission(context, PERMISSION) ==
            PackageManager.PERMISSION_GRANTED
    }

    /** RFC1918 / link-local / CGNAT / loopback / multicast / broadcast, v4 and v6 forms. */
    fun isLanAddress(ip: String): Boolean {
        val v4 = ip.substringBefore('%').split('.')
        if (v4.size == 4 && v4.all { it.toIntOrNull() in 0..255 }) {
            val a = v4[0].toInt()
            val b = v4[1].toInt()
            return a == 10 || a == 127 || a == 0 ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 169 && b == 254) ||
                (a == 100 && b in 64..127) ||
                a >= 224
        }
        val v6 = ip.substringBefore('%').lowercase()
        return v6 == "::1" ||
            v6.startsWith("fe8") || v6.startsWith("fe9") ||
            v6.startsWith("fea") || v6.startsWith("feb") ||
            v6.startsWith("fc") || v6.startsWith("fd") ||
            v6.startsWith("ff")
    }
}
