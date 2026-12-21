package com.lockday
import android.accessibilityservice.AccessibilityService
import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.view.accessibility.AccessibilityEvent
import android.view.WindowManager
import android.view.Gravity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Button
import android.view.View
import java.util.Calendar

class AppBlockAccessibilityService:AccessibilityService(){
 private var foregroundPackage:String?=null
 private var reminderOverlay:View?=null
 private val handler=Handler(Looper.getMainLooper())
 private val reminderCheck=object:Runnable{override fun run(){
  foregroundPackage?.let{pkg->if(pkg!=packageName&&isSelected(pkg)){val left=remainingMillis(pkg);if(left<=0L)showBlock(pkg) else maybeNotify(pkg,left)}}
  handler.postDelayed(this,5_000L)
 }}
 override fun onServiceConnected(){super.onServiceConnected();createNotificationChannel();handler.removeCallbacks(reminderCheck);handler.post(reminderCheck)}
 private fun isSelected(pkg:String)=getSharedPreferences("rules",0).getBoolean("on_$pkg",false)
 private fun hasUsageAccess():Boolean{
  val ops=getSystemService(APP_OPS_SERVICE) as AppOpsManager
  @Suppress("DEPRECATION")
  return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),packageName)==AppOpsManager.MODE_ALLOWED
 }
 private fun dayStart():Long=Calendar.getInstance().apply{set(Calendar.HOUR_OF_DAY,0);set(Calendar.MINUTE,0);set(Calendar.SECOND,0);set(Calendar.MILLISECOND,0)}.timeInMillis
 // Calculate foreground time from the event timeline instead of summing daily buckets.
 // This avoids counting stale/overlapping UsageStats buckets more than once.
 private fun usedMillis(pkg:String):Long{
  if(!hasUsageAccess())return 0L
  val start=dayStart();val now=System.currentTimeMillis()
  val mgr=getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
  val events=mgr.queryEvents(start,now)?:return 0L
  val event=UsageEvents.Event()
  var active:String?=null
  var activeSince=0L
  var total=0L
  while(events.hasNextEvent()){
   events.getNextEvent(event)
   val name=event.packageName?:continue
   val t=event.timeStamp
   val resumed=if(Build.VERSION.SDK_INT>=29)event.eventType==UsageEvents.Event.ACTIVITY_RESUMED else event.eventType==UsageEvents.Event.MOVE_TO_FOREGROUND
   val paused=if(Build.VERSION.SDK_INT>=29)event.eventType==UsageEvents.Event.ACTIVITY_PAUSED else event.eventType==UsageEvents.Event.MOVE_TO_BACKGROUND
   if(resumed){
    if(active!=null&&active==pkg)total+=(t-activeSince).coerceAtLeast(0L)
    active=name;activeSince=t
   }else if(paused&&active==name){
    if(active==pkg)total+=(t-activeSince).coerceAtLeast(0L)
    active=null;activeSince=0L
   }else if(Build.VERSION.SDK_INT>=28&&event.eventType==UsageEvents.Event.SCREEN_NON_INTERACTIVE){
    if(active==pkg)total+=(t-activeSince).coerceAtLeast(0L)
    active=null;activeSince=0L
   }
  }
  if(active==pkg&&activeSince>0L)total+=(now-activeSince).coerceAtLeast(0L)
  return total
 }
 private fun remainingMillis(pkg:String):Long{
  val limitMinutes=getSharedPreferences("rules",0).getInt("min_$pkg",60).coerceIn(1,1440)
  return(limitMinutes*60_000L-usedMillis(pkg)).coerceAtLeast(0L)
 }
 private fun maybeNotify(pkg:String,left:Long){
  val used=usedMillis(pkg)
  val prefs=getSharedPreferences("reminders",0)
  val day=dayStart().toString()
  val rules=getSharedPreferences("rules",0)
  val interval=rules.getInt("remind_"+pkg,30).coerceIn(1,1440)
  val milestone=(used/(interval*60_000L)).toInt()
  val intervalKey="interval_"+day+"_"+pkg
  val previous=prefs.getInt(intervalKey,0)
  val finalKey="five_min_"+day+"_"+pkg
  val finalWarning=left in 1..(5*60_000L)&&!prefs.getBoolean(finalKey,false)
  if(milestone<=previous&&!finalWarning)return
  val label=try{packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg,0)).toString()}catch(_:Exception){pkg}
  val title=if(finalWarning)"$label: 5 minutes left" else "$label usage reminder"
  val message=if(finalWarning)"Your daily limit is almost over." else "You've used about "+(milestone*interval)+" minutes. Take a short break."
  showReminderOnScreen(title,message)
  if(milestone>previous)prefs.edit().putInt(intervalKey,milestone).apply()
  if(finalWarning)prefs.edit().putBoolean(finalKey,true).apply()
 }
 private fun showReminderOnScreen(title:String,message:String){
  if(reminderOverlay!=null)return
  val panel=LinearLayout(this).apply{
   orientation=LinearLayout.VERTICAL
   setPadding(22,20,22,18)
   background=GradientDrawable().apply{setColor(Color.rgb(255,255,255));cornerRadius=28f;setStroke(2,Color.rgb(91,105,220))}
   elevation=18f
  }
  panel.addView(TextView(this).apply{text="⏱  Strict Mode";textSize=17f;setTextColor(Color.rgb(83,103,220));setTypeface(null,1)})
  panel.addView(TextView(this).apply{text=title;textSize=20f;setTextColor(Color.rgb(35,45,70));setTypeface(null,1);setPadding(0,12,0,6)})
  panel.addView(TextView(this).apply{text=message;textSize=15f;setTextColor(Color.rgb(65,72,92))})
  panel.addView(Button(this).apply{
   text="Got it";isAllCaps=false;setTextColor(Color.WHITE)
   background=GradientDrawable().apply{setColor(Color.rgb(83,103,220));cornerRadius=18f}
   setOnClickListener{dismissReminderOverlay()}
  },LinearLayout.LayoutParams(-1,-2).apply{topMargin=14})
  val params=WindowManager.LayoutParams(
   (resources.displayMetrics.widthPixels*0.88f).toInt(),
   WindowManager.LayoutParams.WRAP_CONTENT,
   WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
   WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
   android.graphics.PixelFormat.TRANSLUCENT
  ).apply{gravity=Gravity.CENTER}
  try{
   (getSystemService(WINDOW_SERVICE) as WindowManager).addView(panel,params)
   reminderOverlay=panel
  }catch(_:Exception){reminderOverlay=null}
 }
 private fun dismissReminderOverlay(){
  val view=reminderOverlay?:return
  try{(getSystemService(WINDOW_SERVICE) as WindowManager).removeView(view)}catch(_:Exception){}
  reminderOverlay=null
 }
 private fun createNotificationChannel(){if(Build.VERSION.SDK_INT>=26){val ch=NotificationChannel("lockday_reminders","Usage reminders",NotificationManager.IMPORTANCE_DEFAULT);(getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)}}
 private fun showBlock(pkg:String){performGlobalAction(GLOBAL_ACTION_HOME)}
 override fun onAccessibilityEvent(event:AccessibilityEvent?){
  if(event?.eventType!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)return
  val pkg=event.packageName?.toString()?:return
  foregroundPackage=pkg
  if(pkg!=packageName&&isSelected(pkg)){
   val left=remainingMillis(pkg)
   if(left<=0L)showBlock(pkg) else maybeNotify(pkg,left)
  }
 }
 override fun onInterrupt(){foregroundPackage=null;handler.removeCallbacks(reminderCheck)}
 override fun onDestroy(){handler.removeCallbacks(reminderCheck);dismissReminderOverlay();super.onDestroy()}
}