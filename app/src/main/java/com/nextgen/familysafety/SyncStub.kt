package com.nextgen.familysafety

import android.content.Context

/**
 * Firebase sync placeholder.
 *
 * The app compiles and runs WITHOUT google-services.json.
 * TODO (v2): add Firebase Auth + Firestore + FCM:
 *  1. Create Firebase project, register Android app with package
 *     com.nextgen.familysafety, download google-services.json into app/.
 *  2. Add google-services Gradle plugin + firebase-bom dependencies.
 *  3. Implement this interface: push queued alerts/reports, pull parent rules,
 *     send instant commands (night lock on/off, extra time) via FCM.
 * Until then, alerts are queued locally in SharedPreferences.
 */
object SyncStub {
    fun enqueueAlert(ctx: Context, type: String, detail: String) {
        val old = Prefs.getString(ctx, "alert_queue")
        val lines = (listOf("$type | $detail") + old.lines().filter { it.isNotBlank() }).take(200)
        // Avoid recursion through Prefs.log: write directly.
        ctx.getSharedPreferences("family_safety", Context.MODE_PRIVATE)
            .edit().putString("alert_queue", lines.joinToString("\n")).apply()
    }

    fun queuedAlerts(ctx: Context): String =
        Prefs.getString(ctx, "alert_queue", "No queued alerts.")
}
