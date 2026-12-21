package com.lockday

import android.accessibilityservice.AccessibilityService
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.os.Process
import android.view.accessibility.AccessibilityEvent
import java.util.Calendar

class AppBlockAccessibilityService : AccessibilityService() {
    private fun allowed(pkg:String): Boolean {
        val p=getSharedPreferences("rules",0)
        if(!p.getBoolean("on_$pkg",false)) return true
        val ops=getSystemService(APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        if(ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),packageName)!=AppOpsManager.MODE_ALLOWED) return true
        val c=Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0) }
        val stats=getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
        val used=stats.queryUsageStats(UsageStatsManager.INTERVAL_DAILY,c.timeInMillis,System.currentTimeMillis()).firstOrNull { it.packageName==pkg }?.totalTimeInForeground ?: 0L
        return used < p.getInt("min_$pkg",60)*60_000L
    }
    override fun onAccessibilityEvent(e:AccessibilityEvent?) {
        if(e?.eventType!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg=e.packageName?.toString()?:return
        if(pkg==packageName || allowed(pkg)) return
        try { startActivity(Intent(this,BlockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)) }
        catch (_:Exception) { performGlobalAction(GLOBAL_ACTION_HOME) }
    }
    override fun onInterrupt() {}
}
