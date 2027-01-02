package com.nextgen.familysafety

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlin.concurrent.thread

/** Foreground service: periodic location, stored locally + synced to parent (V3). */
class LocationService : Service(), LocationListener {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        Sync.startChildSync(this)
        createChannel()
        startForeground(1, buildNotification())
        startUpdates()
        startGuardLoop()
    }

    /**
     * Every 5s: (1) restart website filter after Payment Mode expires,
     * (2) whole-app social block fallback via Usage Access, so Block NOW /
     * night lock / daily limit still work while the accessibility guard
     * is paused for payment. Section locks need the guard back ON.
     */
    private var lastLockAt = 0L
    private fun startGuardLoop() {
        thread(name = "guard-loop") {
            while (isRunning) {
                try {
                    if (!Prefs.paymentModeActive(this) &&
                        Prefs.websiteFilterWanted(this) && !DnsVpnService.isRunning &&
                        android.net.VpnService.prepare(this) == null &&
                        (Prefs.mode(this) == "child" || Sync.role(this) == "child")
                    ) {
                        startService(Intent(this, DnsVpnService::class.java))
                    }
                    val fg = foregroundPackage()
                    if (fg != null && fg in Rules.SOCIAL_PACKAGES &&
                        Rules.socialFullyBlocked(this) &&
                        System.currentTimeMillis() - lastLockAt > 5000
                    ) {
                        lastLockAt = System.currentTimeMillis()
                        Prefs.log(this, "APP_BLOCKED", "$fg blocked (usage fallback)")
                        startActivity(Intent(this, LockActivity::class.java).apply {
                            putExtra("reason", "Social media is locked by parent rules right now.")
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        })
                    }
                } catch (e: Exception) { /* keep loop alive */ }
                Thread.sleep(5000)
            }
        }
    }

    private fun foregroundPackage(): String? {
        return try {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE)
                as android.app.usage.UsageStatsManager
            val end = System.currentTimeMillis()
            val events = usm.queryEvents(end - 15000, end)
            val event = android.app.usage.UsageEvents.Event()
            var pkg: String? = null
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType ==
                    android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND
                ) pkg = event.packageName
            }
            pkg
        } catch (e: Exception) { null }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            isRunning = false
            try {
                val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
                lm.removeUpdates(this)
            } catch (e: Exception) { /* ignore */ }
            Prefs.log(this, "LOCATION_SERVICE_OFF", "Location service stopped by parent")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        isRunning = true
        startUpdates()
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }

    private fun startUpdates() {
        if (!ChildSetupActivity.hasLocationPermission(this)) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 60_000L, 25f, this)
            lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 60_000L, 25f, this)
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { onLocationChanged(it) }
        } catch (e: SecurityException) {
            Prefs.log(this, "LOCATION_ERROR", "Location permission missing")
        }
    }

    override fun onLocationChanged(location: Location) {
        Prefs.setLastLocation(this, location.latitude, location.longitude)
        Sync.updateChildStatus(this, location.latitude, location.longitude) // throttled 2 min
        checkGeofencePlaceholder(location)
    }

    /** TODO v2: parent sets home/school centre + radius; alert parent on exit (Firebase). */
    private fun checkGeofencePlaceholder(location: Location) {
        val homeLat = Prefs.getString(this, "home_lat").toDoubleOrNull() ?: return
        val homeLng = Prefs.getString(this, "home_lng").toDoubleOrNull() ?: return
        val radius = Prefs.getInt(this, "home_radius_m", 500)
        val results = FloatArray(1)
        Location.distanceBetween(homeLat, homeLng, location.latitude, location.longitude, results)
        val outside = results[0] > radius
        val wasOutside = Prefs.getBoolean(this, "was_outside_home", false)
        if (outside && !wasOutside) {
            Prefs.log(this, "GEOFENCE_EXIT", "Left home area (${results[0].toInt()}m)")
        }
        Prefs.putBoolean(this, "was_outside_home", outside)
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {
        Prefs.log(this, "LOCATION_OFF", "Location provider disabled: $provider")
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(
                NotificationChannel("family_safety", "Family Safety", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, "family_safety")
            .setContentTitle("Family Safety is on")
            .setContentText("Location and safety rules are active.")
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setOngoing(true)
            .build()

    companion object {
        const val ACTION_STOP = "com.nextgen.familysafety.STOP_LOCATION"
        @Volatile var isRunning: Boolean = false
    }
}
