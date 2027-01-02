package com.nextgen.familysafety

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Local storage for rules, PIN (hashed), and reports. No message content is ever stored. */
object Prefs {
    private fun sp(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("family_safety", Context.MODE_PRIVATE)

    fun getString(ctx: Context, key: String, def: String = ""): String =
        sp(ctx).getString(key, def) ?: def

    fun putString(ctx: Context, key: String, value: String) =
        sp(ctx).edit().putString(key, value).apply()

    fun getBoolean(ctx: Context, key: String, def: Boolean = false): Boolean =
        sp(ctx).getBoolean(key, def)

    fun putBoolean(ctx: Context, key: String, value: Boolean) =
        sp(ctx).edit().putBoolean(key, value).apply()

    fun getInt(ctx: Context, key: String, def: Int = 0): Int = sp(ctx).getInt(key, def)

    fun putInt(ctx: Context, key: String, value: Int) =
        sp(ctx).edit().putInt(key, value).apply()

    // ---- Mode / pairing ----
    fun mode(ctx: Context): String = getString(ctx, "mode", "")
    fun setMode(ctx: Context, mode: String) = putString(ctx, "mode", mode)
    fun isPaired(ctx: Context): Boolean = getBoolean(ctx, "paired", false)
    fun setPaired(ctx: Context, code: String) {
        putBoolean(ctx, "paired", true)
        putString(ctx, "pair_code", code)
    }

    // ---- Parent PIN (SHA-256 hashed, never stored in plain text) ----
    fun hasPin(ctx: Context): Boolean = getString(ctx, "pin_hash").isNotEmpty()
    fun setPin(ctx: Context, pin: String) = putString(ctx, "pin_hash", hash(pin))
    fun checkPin(ctx: Context, pin: String): Boolean =
        hasPin(ctx) && getString(ctx, "pin_hash") == hash(pin)

    private fun hash(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    // ---- Parent unlock window ----
    // After the parent enters the PIN (lock screen / dashboard / setup),
    // Settings screens for this app stay reachable for a few minutes so
    // setup can finish without the guard redirecting in a loop.
    // Without the PIN the guard stays fully active.
    fun grantParentUnlock(ctx: Context, minutes: Int = 10) {
        sp(ctx).edit()
            .putLong("parent_unlock_until", System.currentTimeMillis() + minutes * 60_000L)
            .apply()
    }

    fun parentUnlockActive(ctx: Context): Boolean =
        System.currentTimeMillis() < sp(ctx).getLong("parent_unlock_until", 0L)

    fun clearParentUnlock(ctx: Context) {
        sp(ctx).edit().putLong("parent_unlock_until", 0L).apply()
    }

    // ---- Rules (defaults) ----
    fun nightLock(ctx: Context) = getBoolean(ctx, "night_lock", true)
    fun blockNow(ctx: Context) = getBoolean(ctx, "block_now", false)
    fun dmLock(ctx: Context) = getBoolean(ctx, "dm_lock", true)
    fun storyLock(ctx: Context) = getBoolean(ctx, "story_lock", false)
    fun callLock(ctx: Context) = getBoolean(ctx, "call_lock", true)
    fun reelsOnlyNight(ctx: Context) = getBoolean(ctx, "reels_only_night", true)
    /** Block Instagram Reels whenever ON — any time of day, not only night. */
    fun reelsLock(ctx: Context) = getBoolean(ctx, "reels_lock", false)
    /** Parent wants the website filter kept on (auto-restart after reboot/update). */
    fun childName(ctx: Context) = getString(ctx, "child_name", "Child phone")
    fun setChildName(ctx: Context, name: String) = putString(ctx, "child_name", name)
    fun deviceId(ctx: Context): String {
        var id = getString(ctx, "device_id")
        if (id.isEmpty()) {
            id = java.util.UUID.randomUUID().toString().replace("-", "").take(16)
            putString(ctx, "device_id", id)
        }
        return id
    }
    fun grantPaymentMode(ctx: Context, minutes: Int = 15) {
        sp(ctx).edit().putLong("payment_mode_until",
            System.currentTimeMillis() + minutes * 60_000L).apply()
    }
    fun paymentModeActive(ctx: Context): Boolean =
        System.currentTimeMillis() < sp(ctx).getLong("payment_mode_until", 0L)
    fun websiteFilterWanted(ctx: Context) = getBoolean(ctx, "website_filter_wanted", true)
    fun setWebsiteFilterWanted(ctx: Context, on: Boolean) = putBoolean(ctx, "website_filter_wanted", on)
    fun dailyLimitMinutes(ctx: Context) = getInt(ctx, "daily_limit_min", 60)
    fun nightStartHour(ctx: Context) = getInt(ctx, "night_start", 23)
    fun nightEndHour(ctx: Context) = getInt(ctx, "night_end", 6)
    /** Minutes from midnight; falls back to the old hour-only values. */
    fun nightStartMin(ctx: Context) = getInt(ctx, "night_start_min", nightStartHour(ctx) * 60)
    fun nightEndMin(ctx: Context) = getInt(ctx, "night_end_min", nightEndHour(ctx) * 60)
    fun setNightStartMin(ctx: Context, v: Int) { putInt(ctx, "night_start_min", v); putInt(ctx, "night_start", v / 60) }
    fun setNightEndMin(ctx: Context, v: Int) { putInt(ctx, "night_end_min", v); putInt(ctx, "night_end", v / 60) }
    fun fmtTime(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

    // ---- Logs: attempts, domains, alerts. Domain names only, no page content. ----
    fun log(ctx: Context, type: String, detail: String) {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val line = "$time | $type | $detail"
        val old = getString(ctx, "log")
        val lines = (listOf(line) + old.lines().filter { it.isNotBlank() }).take(300)
        putString(ctx, "log", lines.joinToString("\n"))
        Sync.enqueueAlert(ctx, type, detail)
    }

    fun logText(ctx: Context): String = getString(ctx, "log", "No activity yet.")

    fun logDomain(ctx: Context, domain: String, blocked: Boolean) {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val line = "$time | ${if (blocked) "BLOCKED" else "visited"} | $domain"
        val old = getString(ctx, "domain_log")
        val lines = (listOf(line) + old.lines().filter { it.isNotBlank() }).take(300)
        putString(ctx, "domain_log", lines.joinToString("\n"))
    }

    fun domainLogText(ctx: Context): String = getString(ctx, "domain_log", "No domains yet.")

    fun setLastLocation(ctx: Context, lat: Double, lng: Double) {
        putString(ctx, "last_lat", lat.toString())
        putString(ctx, "last_lng", lng.toString())
        putString(
            ctx, "last_loc_time",
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        )
    }

    fun lastLocationText(ctx: Context): String {
        val lat = getString(ctx, "last_lat")
        val lng = getString(ctx, "last_lng")
        if (lat.isEmpty()) return "No location yet."
        return "$lat, $lng at ${getString(ctx, "last_loc_time")}"
    }
}
