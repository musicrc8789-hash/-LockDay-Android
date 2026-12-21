package com.lockday
import android.accessibilityservice.AccessibilityService
import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.usage.UsageStatsManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.view.accessibility.AccessibilityEvent
import java.util.Calendar

class AppBlockAccessibilityService:AccessibilityService(){
 private var foregroundPackage:String?=null
 private val handler=Handler(Looper.getMainLooper())
 private val reminderCheck=object:Runnable{override fun run(){
  foregroundPackage?.let{pkg->if(pkg!=packageName&&isSelected(pkg)){val left=remainingMillis(pkg);if(left<=0L)showBlock(pkg) else maybeNotify(pkg,left)}}
  handler.postDelayed(this,30_000L)
 }}
 override fun onServiceConnected(){super.onServiceConnected();createNotificationChannel();handler.post(reminderCheck)}
 private fun isSelected(pkg:String)=getSharedPreferences("rules",0).getBoolean("on_$pkg",false)
 private fun usedMillis(pkg:String):Long{
  val ops=getSystemService(APP_OPS_SERVICE) as AppOpsManager
  @Suppress("DEPRECATION")
  if(ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),packageName)!=AppOpsManager.MODE_ALLOWED)return 0L
  val start=Calendar.getInstance().apply{set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)}.timeInMillis
  val mgr=getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
  return mgr.queryUsageStats(UsageStatsManager.INTERVAL_DAILY,start,System.currentTimeMillis())?.filter{it.packageName==pkg}?.sumOf{it.totalTimeInForeground}?:0L
 }
 private fun remainingMillis(pkg:String):Long{val limit=getSharedPreferences("rules",0).getInt("min_$pkg",60).coerceIn(1,1440)*60_000L;return(limit-usedMillis(pkg)).coerceAtLeast(0L)}
 private fun maybeNotify(pkg:String,left:Long){
  val used=usedMillis(pkg)
  val prefs=getSharedPreferences("reminders",0)
  val day=Calendar.getInstance().get(Calendar.DAY_OF_YEAR).toString()
  val rules=getSharedPreferences("rules",0)
  val interval=rules.getInt("remind_"+pkg,30).coerceIn(1,1440)
  val milestone=(used/(interval*60_000L)).toInt()
  val intervalKey="interval_"+day+"_"+pkg
  val previous=prefs.getInt(intervalKey,0)
  val finalKey="five_min_"+day+"_"+pkg
  val finalWarning=left in 1..(5*60_000L) && !prefs.getBoolean(finalKey,false)
  if(milestone<=previous && !finalWarning)return
  val label=try{packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg,0)).toString()}catch(_:Exception){pkg}
  val title=if(finalWarning) "$label: 5 minutes left" else "$label: usage reminder"
  val message=if(finalWarning) "Your daily limit is almost over." else "You have used about "+(milestone*interval)+" minutes in this app."
  val n=if(Build.VERSION.SDK_INT>=26)android.app.Notification.Builder(this,"lockday_reminders").setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(title).setContentText(message).setAutoCancel(true).build() else{
   @Suppress("DEPRECATION")
   android.app.Notification.Builder(this).setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(title).setContentText(message).setAutoCancel(true).build()
  }
  (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(pkg.hashCode(),n)
  if(milestone>previous)prefs.edit().putInt(intervalKey,milestone).apply()
  if(finalWarning)prefs.edit().putBoolean(finalKey,true).apply()
 }
 private fun createNotificationChannel(){if(Build.VERSION.SDK_INT>=26){val ch=NotificationChannel("lockday_reminders","Usage reminders",NotificationManager.IMPORTANCE_DEFAULT);(getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)}}
 private fun showBlock(pkg:String){performGlobalAction(GLOBAL_ACTION_HOME)}
 override fun onAccessibilityEvent(event:AccessibilityEvent?){if(event?.eventType!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return;val pkg=event.packageName?.toString()?:return;foregroundPackage=pkg;if(pkg!=packageName&&isSelected(pkg)){val left=remainingMillis(pkg);if(left<=0L)showBlock(pkg)else maybeNotify(pkg,left)}}
 override fun onInterrupt(){foregroundPackage=null;handler.removeCallbacks(reminderCheck)}
 override fun onDestroy(){handler.removeCallbacks(reminderCheck);super.onDestroy()}
}