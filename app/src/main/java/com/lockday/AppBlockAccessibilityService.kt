package com.lockday

import android.accessibilityservice.AccessibilityService
import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.view.accessibility.AccessibilityEvent
import java.util.Calendar

class AppBlockAccessibilityService : AccessibilityService() {
    private var foregroundPackage: String? = null
    private val handler = Handler(Looper.getMainLooper())
    private val reminderCheck = object : Runnable {
        override fun run() {
            foregroundPackage?.let { pkg ->
                if (pkg != packageName && isSelected(pkg)) {
                    val remaining = remainingMillis(pkg)
                    if (remaining <= 0L) showBlock(pkg) else maybeNotify(pkg, remaining)
                }
            }
            handler.postDelayed(this, 60_000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        createNotificationChannel()
        handler.post(reminderCheck)
    }

    private fun isSelected(pkg: String) = getSharedPreferences("rules", 0).getBoolean("on_$pkg", false)

    private fun usedMillis(pkg: String): Long {
        val ops = getSystemService(APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        if (ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName) != AppOpsManager.MODE_ALLOWED) return 0L
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val manager = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
        return manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, System.currentTimeMillis())
            ?.firstOrNull { it.packageName == pkg }?.totalTimeInForeground ?: 0L
    }

    private fun remainingMillis(pkg: String): Long {
        val limit = getSharedPreferences("rules", 0).getInt("min_$pkg", 60).coerceIn(1, 1440) * 60_000L
        return (limit - usedMillis(pkg)).coerceAtLeast(0L)
    }

    private fun maybeNotify(pkg: String, remaining: Long) {
        val used = usedMillis(pkg)
        val milestone = (used / (20 * 60_000L))
        if (milestone < 1L) return
        val dayKey = Calendar.getInstance().get(Calendar.DAY_OF_YEAR).toString()
        val prefs = getSharedPreferences("reminders", 0)
        val key = "last_${dayKey}_$pkg"
        if (prefs.getLong(key, 0L) >= milestone) return
        val mins = (remaining + 59_999L) / 60_000L
        val appLabel = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) { pkg }
        val notification = if (Build.VERSION.SDK_INT >= 26) {
            android.app.Notification.Builder(this, "lockday_reminders")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("LockDay: $appLabel")
                .setContentText("$mins minutes remaining today")
                .setStyle(android.app.Notification.BigTextStyle().bigText("You've used about ${used / 60_000L} minutes in $appLabel. $mins minutes remain before it locks for today."))
                .setAutoCancel(true)
                .build()
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(this)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("LockDay: $appLabel")
                .setContentText("$mins minutes remaining today")
                .setAutoCancel(true)
                .build()
        }
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(pkg.hashCode(), notification)
        prefs.edit().putLong(key, milestone).apply()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel("lockday_reminders", "Usage reminders", NotificationManager.IMPORTANCE_DEFAULT)
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun showBlock(pkg: String) {
        try {
            startActivity(Intent(this, BlockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(BlockActivity.EXTRA_PACKAGE, pkg))
        } catch (_: Exception) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        foregroundPackage = pkg
        if (pkg != packageName && isSelected(pkg)) {
            val remaining = remainingMillis(pkg)
            if (remaining <= 0L) showBlock(pkg)
        }
    }

    override fun onInterrupt() {
        foregroundPackage = null
        handler.removeCallbacks(reminderCheck)
    }

    override fun onDestroy() {
        handler.removeCallbacks(reminderCheck)
        super.onDestroy()
    }
}
