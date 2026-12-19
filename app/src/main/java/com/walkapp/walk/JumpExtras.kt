package com.walkapp.walk

import android.content.Context
import android.content.Intent
import com.walkapp.geo.LatLng

internal class JumpSettings(context: Context) {
    private val prefs = context.getSharedPreferences("jump_settings", Context.MODE_PRIVATE)

    var allowAdb: Boolean
        get() = prefs.getBoolean("allow_adb", false)
        set(value) = prefs.edit().putBoolean("allow_adb", value).apply()
}

internal fun Intent.hasJumpCoordinates() = hasExtra("lat") || hasExtra("lon")

@Suppress("DEPRECATION") // Check exact types without Bundle's type mismatch warnings.
internal fun Intent.jumpCoordinates(): LatLng? {
    val values = extras ?: return null
    val lat = values.get("lat") as? Double ?: return null
    val lon = values.get("lon") as? Double ?: return null
    if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
    return LatLng(lat, lon)
}
