package com.nextgen.familysafety

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * V3 Firebase remote sync (free Spark plan, Anonymous Auth + Firestore).
 *
 * Data layout (Firestore paths must alternate collection/document, so the
 * single "rules" and "childStatus" documents live under small subcollections):
 *   pairing/{6-digit code}                 -> { familyId, createdAt }
 *   families/{familyId}                    -> { createdAt, parentUid }
 *   families/{familyId}/rules/current      -> rule fields (see rulesMap)
 *   families/{familyId}/status/childStatus -> { lat, lng, lastSeen, ... }
 *   families/{familyId}/alerts/{autoId}    -> { type, detail, timeMillis }
 *
 * Only safety metadata is synced: rules, blocked-attempt/domain alert
 * types+details, location and usage minutes. Chat/message/notification
 * content is never read, stored or sent.
 *
 * Every operation is best-effort: if Firebase is unreachable the app keeps
 * working fully from local Prefs (offline/local fallback).
 */
object Sync {

    private const val TAG = "FamilySafetySync"

    // Firebase project "webdat" (Spark/free). Initialized manually with
    // FirebaseOptions — no google-services.json / plugin needed.
    // Note: this API key identifies the Firebase project; it is not a
    // password. Access control is via Firestore rules + familyId secrecy.
    private const val API_KEY = "AIzaSyBd_ix_J-Q-ICfjglatgevJJjwXIzFXYLM"
    private const val PROJECT_ID = "webdat-10b4c"
    private const val APPLICATION_ID = "1:344544144359:android:a0bc740185aedf2fb06b42"
    private const val SENDER_ID = "344544144359"
    private const val STORAGE_BUCKET = "webdat-10b4c.firebasestorage.app"

    @Volatile private var initialized = false
    @Volatile private var signingIn = false
    private val pendingAuthCallbacks = mutableListOf<(Boolean) -> Unit>()

    private var childRulesListener: ListenerRegistration? = null
    private var childRulesFamilyId: String = ""
    private var parentStatusListener: ListenerRegistration? = null
    private var parentAlertsListener: ListenerRegistration? = null

    @Volatile private var lastStatusPushAt: Long = 0L

    data class RemoteAlert(
        val type: String, val detail: String, val timeMillis: Long,
        val childName: String = ""
    ) {
        fun displayLine(): String {
            val time = if (timeMillis > 0) {
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(timeMillis))
            } else "unknown time"
            val who = if (childName.isNotEmpty()) "$childName | " else ""
            return "$time | $who$type | $detail"
        }
    }

    // ------------------------------------------------------------------ ids
    fun familyId(ctx: Context): String = Prefs.getString(ctx, "family_id")
    fun role(ctx: Context): String = Prefs.getString(ctx, "role")
    fun lastPairingCode(ctx: Context): String = Prefs.getString(ctx, "last_pairing_code")

    private fun rulesDoc(ctx: Context) =
        FirebaseFirestore.getInstance()
            .collection("families").document(familyId(ctx))
            .collection("rules").document("current")

    private fun statusCollection(ctx: Context) =
        FirebaseFirestore.getInstance()
            .collection("families").document(familyId(ctx))
            .collection("status")

    /** One status document per child phone, keyed by that phone's device id. */
    private fun childStatusDoc(ctx: Context) =
        statusCollection(ctx).document(Prefs.deviceId(ctx))

    private fun alertsCollection(ctx: Context) =
        FirebaseFirestore.getInstance()
            .collection("families").document(familyId(ctx))
            .collection("alerts")

    // ------------------------------------------------------------- auth/init
    @Synchronized
    private fun initApp(ctx: Context): Boolean {
        if (initialized) return true
        return try {
            if (FirebaseApp.getApps(ctx).isEmpty()) {
                val options = FirebaseOptions.Builder()
                    .setApiKey(API_KEY)
                    .setProjectId(PROJECT_ID)
                    .setApplicationId(APPLICATION_ID)
                    .setGcmSenderId(SENDER_ID)
                    .setStorageBucket(STORAGE_BUCKET)
                    .build()
                FirebaseApp.initializeApp(ctx.applicationContext, options)
            }
            initialized = true
            true
        } catch (e: Exception) {
            Log.w(TAG, "Firebase init failed", e)
            false
        }
    }

    /**
     * Ensures Firebase is initialized and anonymously signed in.
     * Callback receives true on success, false if unreachable/offline.
     * Never throws.
     */
    fun ensureAuth(ctx: Context, onReady: (Boolean) -> Unit) {
        val appCtx = ctx.applicationContext
        if (!initApp(appCtx)) {
            onReady(false)
            return
        }
        try {
            val auth = FirebaseAuth.getInstance()
            if (auth.currentUser != null) {
                onReady(true)
                return
            }
            synchronized(pendingAuthCallbacks) {
                pendingAuthCallbacks.add(onReady)
                if (signingIn) return
                signingIn = true
            }
            auth.signInAnonymously().addOnCompleteListener { task ->
                val callbacks: List<(Boolean) -> Unit>
                synchronized(pendingAuthCallbacks) {
                    signingIn = false
                    callbacks = pendingAuthCallbacks.toList()
                    pendingAuthCallbacks.clear()
                }
                if (!task.isSuccessful) {
                    Log.w(TAG, "Anonymous sign-in failed", task.exception)
                }
                callbacks.forEach { cb ->
                    try { cb(task.isSuccessful) } catch (e: Exception) {
                        Log.w(TAG, "auth callback failed", e)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "ensureAuth failed", e)
            synchronized(pendingAuthCallbacks) {
                signingIn = false
                pendingAuthCallbacks.clear()
            }
            onReady(false)
        }
    }

    // --------------------------------------------------------------- pairing
    /**
     * Parent: create (or reuse) the family and generate a fresh 6-digit
     * pairing code. Callback: (code, null) on success, (null, error) else.
     */
    fun createPairing(ctx: Context, onResult: (String?, String?) -> Unit) {
        ensureAuth(ctx) { ok ->
            if (!ok) {
                onResult(null, "Could not reach Firebase. Check internet and try again.")
                return@ensureAuth
            }
            try {
                val existing = familyId(ctx)
                val famId = if (existing.isNotEmpty()) existing else randomHex(32)
                val code = (100000 + SecureRandom().nextInt(900000)).toString()
                val db = FirebaseFirestore.getInstance()
                val uid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
                val batch = db.batch()
                batch.set(
                    db.collection("families").document(famId),
                    mapOf(
                        "createdAt" to FieldValue.serverTimestamp(),
                        "parentUid" to uid
                    ),
                    SetOptions.merge()
                )
                batch.set(
                    db.collection("families").document(famId)
                        .collection("rules").document("current"),
                    rulesMap(ctx),
                    SetOptions.merge()
                )
                batch.set(
                    db.collection("pairing").document(code),
                    mapOf(
                        "familyId" to famId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit()
                    .addOnSuccessListener {
                        Prefs.putString(ctx, "family_id", famId)
                        Prefs.putString(ctx, "role", "parent")
                        Prefs.putString(ctx, "last_pairing_code", code)
                        Prefs.putBoolean(ctx, "paired", true)
                        onResult(code, null)
                    }
                    .addOnFailureListener { e ->
                        Log.w(TAG, "createPairing failed", e)
                        onResult(null, "Pairing failed: ${e.message ?: "unknown error"}")
                    }
            } catch (e: Exception) {
                Log.w(TAG, "createPairing exception", e)
                onResult(null, "Pairing failed: ${e.message ?: "unknown error"}")
            }
        }
    }

    /**
     * Child: look up a 6-digit pairing code. On success saves family_id +
     * role=child and starts the live rules listener.
     * Callback: (true, message) / (false, error message).
     */
    fun pairChild(ctx: Context, code: String, onResult: (Boolean, String) -> Unit) {
        ensureAuth(ctx) { ok ->
            if (!ok) {
                onResult(false, "Could not reach Firebase. Check internet and try again.")
                return@ensureAuth
            }
            try {
                FirebaseFirestore.getInstance()
                    .collection("pairing").document(code)
                    .get()
                    .addOnSuccessListener { snap ->
                        val famId = snap.getString("familyId") ?: ""
                        if (!snap.exists() || famId.isEmpty()) {
                            onResult(false, "❌ Wrong pairing code. Check the code on the parent phone and try again.")
                        } else {
                            Prefs.putString(ctx, "family_id", famId)
                            Prefs.putString(ctx, "role", "child")
                            Prefs.setMode(ctx, "child")
                            Prefs.setPaired(ctx, code)
                            startChildSync(ctx)
                            updateChildStatus(ctx, force = true)
                            onResult(true, "✅ Phone paired with parent. Remote rules are now live.")
                        }
                    }
                    .addOnFailureListener { e ->
                        Log.w(TAG, "pairChild lookup failed", e)
                        onResult(false, "Pairing failed: ${e.message ?: "unknown error"}")
                    }
            } catch (e: Exception) {
                Log.w(TAG, "pairChild exception", e)
                onResult(false, "Pairing failed: ${e.message ?: "unknown error"}")
            }
        }
    }

    private fun randomHex(bytes: Int): String {
        val buf = ByteArray(bytes)
        SecureRandom().nextBytes(buf)
        return buf.joinToString("") { "%02x".format(it) }
    }

    // ----------------------------------------------------------------- rules
    fun rulesMap(ctx: Context): Map<String, Any> = mapOf(
        "block_now" to Prefs.blockNow(ctx),
        "night_lock" to Prefs.nightLock(ctx),
        "reels_only_night" to Prefs.reelsOnlyNight(ctx),
        "reels_lock" to Prefs.reelsLock(ctx),
        "dm_lock" to Prefs.dmLock(ctx),
        "story_lock" to Prefs.storyLock(ctx),
        "call_lock" to Prefs.callLock(ctx),
        "daily_limit_min" to Prefs.dailyLimitMinutes(ctx),
        "night_start_min" to Prefs.nightStartMin(ctx),
        "night_end_min" to Prefs.nightEndMin(ctx),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    /** Parent: push the full current rule set to the child phone (merge). */
    fun pushRules(ctx: Context, onDone: ((Boolean) -> Unit)? = null) {
        if (familyId(ctx).isEmpty()) {
            onDone?.invoke(false)
            return
        }
        ensureAuth(ctx) { ok ->
            if (!ok) {
                onDone?.invoke(false)
                return@ensureAuth
            }
            try {
                rulesDoc(ctx).set(rulesMap(ctx), SetOptions.merge())
                    .addOnSuccessListener { onDone?.invoke(true) }
                    .addOnFailureListener { e ->
                        Log.w(TAG, "pushRules failed", e)
                        onDone?.invoke(false)
                    }
            } catch (e: Exception) {
                Log.w(TAG, "pushRules exception", e)
                onDone?.invoke(false)
            }
        }
    }

    private fun applyRemoteRules(ctx: Context, snap: DocumentSnapshot) {
        snap.getBoolean("block_now")?.let { Prefs.putBoolean(ctx, "block_now", it) }
        snap.getBoolean("night_lock")?.let { Prefs.putBoolean(ctx, "night_lock", it) }
        snap.getBoolean("reels_only_night")?.let { Prefs.putBoolean(ctx, "reels_only_night", it) }
        snap.getBoolean("reels_lock")?.let { Prefs.putBoolean(ctx, "reels_lock", it) }
        snap.getBoolean("dm_lock")?.let { Prefs.putBoolean(ctx, "dm_lock", it) }
        snap.getBoolean("story_lock")?.let { Prefs.putBoolean(ctx, "story_lock", it) }
        snap.getBoolean("call_lock")?.let { Prefs.putBoolean(ctx, "call_lock", it) }
        snap.getLong("daily_limit_min")?.let {
            Prefs.putInt(ctx, "daily_limit_min", it.toInt().coerceIn(0, 1440))
        }
        snap.getLong("night_start_min")?.let { Prefs.setNightStartMin(ctx, it.toInt()) }
        snap.getLong("night_end_min")?.let { Prefs.setNightEndMin(ctx, it.toInt()) }
        Log.i(TAG, "Remote rules applied")
    }

    /**
     * Child: listen live for parent rule changes and apply them to local
     * Prefs immediately. Safe to call repeatedly (MainActivity, ChildSetup,
     * BootReceiver, LocationService). No-op on the parent phone / unpaired.
     * Note: without FCM, the listener needs this app's process alive —
     * the foreground LocationService normally keeps it alive.
     */
    fun startChildSync(ctx: Context) {
        val famId = familyId(ctx)
        if (famId.isEmpty() || role(ctx) == "parent") return
        if (childRulesListener != null && childRulesFamilyId == famId) return
        val appCtx = ctx.applicationContext
        ensureAuth(appCtx) { ok ->
            if (!ok) {
                Log.w(TAG, "startChildSync: auth unavailable, local rules stay active")
                return@ensureAuth
            }
            try {
                childRulesListener?.remove()
                childRulesFamilyId = famId
                childRulesListener = rulesDoc(appCtx).addSnapshotListener { snap, error ->
                    if (error != null) {
                        Log.w(TAG, "rules listener error", error)
                        return@addSnapshotListener
                    }
                    if (snap != null && snap.exists()) {
                        applyRemoteRules(appCtx, snap)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "startChildSync exception", e)
            }
        }
    }

    // ---------------------------------------------------------------- alerts
    /**
     * Called from Prefs.log(): keeps the local alert queue (offline history)
     * and best-effort writes the alert to Firestore for the parent phone.
     * Parent-role phones do not send alerts (their own PIN events etc.).
     */
    fun enqueueAlert(ctx: Context, type: String, detail: String) {
        val old = Prefs.getString(ctx, "alert_queue")
        val lines = (listOf("$type | $detail") + old.lines().filter { it.isNotBlank() }).take(200)
        // Avoid recursion through Prefs.log: write directly.
        ctx.getSharedPreferences("family_safety", Context.MODE_PRIVATE)
            .edit().putString("alert_queue", lines.joinToString("\n")).apply()
        sendAlert(ctx, type, detail)
    }

    fun queuedAlerts(ctx: Context): String =
        Prefs.getString(ctx, "alert_queue", "No queued alerts.")

    fun sendAlert(ctx: Context, type: String, detail: String) {
        if (familyId(ctx).isEmpty() || role(ctx) == "parent") return
        val appCtx = ctx.applicationContext
        ensureAuth(appCtx) { ok ->
            if (!ok) return@ensureAuth
            try {
                alertsCollection(appCtx).add(
                    mapOf(
                        "type" to type,
                        "detail" to detail,
                        "childName" to Prefs.childName(appCtx),
                        "deviceId" to Prefs.deviceId(appCtx),
                        "timeMillis" to System.currentTimeMillis(),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).addOnFailureListener { e -> Log.w(TAG, "sendAlert failed", e) }
            } catch (e: Exception) {
                Log.w(TAG, "sendAlert exception", e)
            }
        }
    }

    // ------------------------------------------------------------ child status
    /**
     * Child: publish last location / usage / protection steps for the parent
     * dashboard. Throttled to at most once every 2 minutes unless forced.
     */
    fun updateChildStatus(
        ctx: Context,
        lat: Double? = null,
        lng: Double? = null,
        force: Boolean = false
    ) {
        if (familyId(ctx).isEmpty() || role(ctx) == "parent") return
        val now = System.currentTimeMillis()
        if (!force && now - lastStatusPushAt < 120_000L) return
        lastStatusPushAt = now
        val appCtx = ctx.applicationContext
        ensureAuth(appCtx) { ok ->
            if (!ok) return@ensureAuth
            try {
                val data = mutableMapOf<String, Any>(
                    "childName" to Prefs.childName(appCtx),
                    "deviceId" to Prefs.deviceId(appCtx),
                    "lastSeen" to System.currentTimeMillis(),
                    "socialMinutesToday" to Rules.socialMinutesToday(appCtx),
                    "protectionStepsDone" to PermissionStatus.doneCount(appCtx),
                    "protectionStepsTotal" to PermissionStatus.totalCount(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val useLat = lat ?: Prefs.getString(appCtx, "last_lat").toDoubleOrNull()
                val useLng = lng ?: Prefs.getString(appCtx, "last_lng").toDoubleOrNull()
                if (useLat != null && useLng != null) {
                    data["lat"] = useLat
                    data["lng"] = useLng
                }
                childStatusDoc(appCtx).set(data, SetOptions.merge())
                    .addOnFailureListener { e -> Log.w(TAG, "updateChildStatus failed", e) }
            } catch (e: Exception) {
                Log.w(TAG, "updateChildStatus exception", e)
            }
        }
    }

    // --------------------------------------------------------- parent listeners
    /**
     * Parent: live child status. Callback gets a ready-to-display summary,
     * or null if no child has reported yet / Firebase unreachable.
     */
    fun listenChildStatus(ctx: Context, onUpdate: (String?) -> Unit) {
        if (familyId(ctx).isEmpty()) {
            onUpdate(null)
            return
        }
        val appCtx = ctx.applicationContext
        ensureAuth(appCtx) { ok ->
            if (!ok) {
                onUpdate(null)
                return@ensureAuth
            }
            try {
                parentStatusListener?.remove()
                parentStatusListener = statusCollection(appCtx)
                    .addSnapshotListener { snap, error ->
                        if (error != null) {
                            Log.w(TAG, "childStatus listener error", error)
                            onUpdate(null)
                            return@addSnapshotListener
                        }
                        val docs = snap?.documents?.filter {
                            it.getLong("lastSeen") != null
                        } ?: emptyList()
                        if (docs.isEmpty()) {
                            onUpdate(null)
                            return@addSnapshotListener
                        }
                        val text = docs.sortedBy {
                            it.getString("childName") ?: "Child phone"
                        }.joinToString("\n\n") { doc ->
                            val name = doc.getString("childName") ?: "Child phone"
                            val lastSeen = doc.getLong("lastSeen") ?: 0L
                            val seenText = if (lastSeen > 0) {
                                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                                    .format(Date(lastSeen))
                            } else "unknown"
                            val lat = doc.getDouble("lat")
                            val lng = doc.getDouble("lng")
                            val locText = if (lat != null && lng != null) {
                                "%.5f, %.5f".format(Locale.US, lat, lng)
                            } else "no location yet"
                            val minutes = doc.getLong("socialMinutesToday") ?: 0L
                            val steps = doc.getLong("protectionStepsDone") ?: 0L
                            val stepsTotal = doc.getLong("protectionStepsTotal") ?: 9L
                            "📱 $name\n" +
                                "Last seen: $seenText\n" +
                                "Location: $locText\n" +
                                "Social minutes today: $minutes\n" +
                                "Protection steps: $steps/$stepsTotal"
                        }
                        onUpdate(text)
                    }
            } catch (e: Exception) {
                Log.w(TAG, "listenChildStatus exception", e)
                onUpdate(null)
            }
        }
    }

    /** Parent: latest ~10 child alerts, newest first. */
    fun listenAlerts(ctx: Context, onUpdate: (List<RemoteAlert>) -> Unit) {
        if (familyId(ctx).isEmpty()) {
            onUpdate(emptyList())
            return
        }
        val appCtx = ctx.applicationContext
        ensureAuth(appCtx) { ok ->
            if (!ok) {
                onUpdate(emptyList())
                return@ensureAuth
            }
            try {
                parentAlertsListener?.remove()
                parentAlertsListener = alertsCollection(appCtx)
                    .orderBy("timeMillis", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .limit(10)
                    .addSnapshotListener { snap, error ->
                        if (error != null) {
                            Log.w(TAG, "alerts listener error", error)
                            onUpdate(emptyList())
                            return@addSnapshotListener
                        }
                        val alerts = snap?.documents?.map { doc ->
                            RemoteAlert(
                                type = doc.getString("type") ?: "ALERT",
                                detail = doc.getString("detail") ?: "",
                                timeMillis = doc.getLong("timeMillis") ?: 0L,
                                childName = doc.getString("childName") ?: ""
                            )
                        } ?: emptyList()
                        onUpdate(alerts)
                    }
            } catch (e: Exception) {
                Log.w(TAG, "listenAlerts exception", e)
                onUpdate(emptyList())
            }
        }
    }

    fun stopParentListeners() {
        try { parentStatusListener?.remove() } catch (e: Exception) { /* ignore */ }
        try { parentAlertsListener?.remove() } catch (e: Exception) { /* ignore */ }
        parentStatusListener = null
        parentAlertsListener = null
    }
}
