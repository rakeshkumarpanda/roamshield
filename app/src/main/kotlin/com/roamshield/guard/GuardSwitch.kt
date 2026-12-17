package com.roamshield.guard

import android.content.Context
import android.content.SharedPreferences

/**
 * Copy of the lock screen guard switch in device-protected storage. Android can read it right
 * after a restart, before the first unlock, which lets the guard work from the moment the
 * phone boots. The real setting lives in the app's normal settings and is mirrored here.
 */
object GuardSwitch {
    private const val FILE = "lock_guard"
    private const val KEY = "on"

    private fun prefs(context: Context): SharedPreferences =
        context.createDeviceProtectedStorageContext().getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun isOn(context: Context): Boolean = prefs(context).getBoolean(KEY, false)

    fun set(context: Context, on: Boolean) {
        if (isOn(context) != on) prefs(context).edit().putBoolean(KEY, on).apply()
    }

    /** Calls [onChange] whenever the switch changes. Keep the returned listener referenced. */
    fun listen(context: Context, onChange: (Boolean) -> Unit): SharedPreferences.OnSharedPreferenceChangeListener {
        val p = prefs(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key -> if (key == KEY) onChange(sp.getBoolean(KEY, false)) }
        p.registerOnSharedPreferenceChangeListener(listener)
        return listener
    }

    fun stopListening(context: Context, listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs(context).unregisterOnSharedPreferenceChangeListener(listener)
    }
}
