package com.nextgen.familysafety

import android.app.usage.UsageStatsManager
import android.content.Context
import java.util.Calendar

object Rules {
    val SOCIAL_PACKAGES = setOf(
        "com.instagram.android",
        "com.instagram.lite",
        "com.facebook.katana",
        "com.facebook.lite",
        "com.twitter.android",
        "com.twitter.android.lite",
        "com.instagram.barcelona", // Threads
        "com.snapchat.android"
    )

    const val INSTAGRAM = "com.instagram.android"

    fun isNight(ctx: Context): Boolean {
        val cal = Calendar.getInstance()
        val now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val start = Prefs.nightStartMin(ctx)
        val end = Prefs.nightEndMin(ctx)
        if (start == end) return false
        return if (start > end) now >= start || now < end else now in start until end
    }

    /** Social apps fully blocked right now? (night lock without reels-only, or daily limit hit) */
    fun socialFullyBlocked(ctx: Context): Boolean {
        if (Prefs.blockNow(ctx)) return true
        if (Prefs.nightLock(ctx) && isNight(ctx) && !Prefs.reelsOnlyNight(ctx)) return true
        return dailyLimitReached(ctx)
    }

    fun dailyLimitReached(ctx: Context): Boolean {
        val limitMin = Prefs.dailyLimitMinutes(ctx)
        if (limitMin <= 0) return false
        return socialMinutesToday(ctx) >= limitMin
    }

    fun socialMinutesToday(ctx: Context): Long {
        return try {
            val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
            }
            val stats = usm.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY, cal.timeInMillis, System.currentTimeMillis()
            ) ?: return 0
            var totalMs = 0L
            for (s in stats) {
                if (s.packageName in SOCIAL_PACKAGES) totalMs += s.totalTimeInForeground
            }
            totalMs / 60000
        } catch (e: Exception) {
            0
        }
    }
}
