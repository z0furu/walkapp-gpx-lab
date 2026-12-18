package org.routelab.manual.steps

import android.content.SharedPreferences

interface KeyValueStorage {
    fun getString(key: String): String?
    fun getLong(key: String, default: Long): Long
    fun putString(key: String, value: String)
    fun putLong(key: String, value: Long)
}

class SharedPrefsStorage(
    private val prefs: SharedPreferences,
) : KeyValueStorage {
    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun getLong(key: String, default: Long): Long = prefs.getLong(key, default)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun putLong(key: String, value: Long) {
        prefs.edit().putLong(key, value).apply()
    }
}
