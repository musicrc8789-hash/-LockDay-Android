package com.lockday
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.*

class MainActivity : Activity() {
 private val prefs by lazy { getSharedPreferences("rules", Context.MODE_PRIVATE) }
 private val blue=Color.rgb(75,102,220); private val ink=Color.rgb(35,45,70)
 override fun onCreate(savedInstanceState:Bundle?) { super.onCreate(savedInstanceState)
  if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),2001)
  draw()
 }
 override fun onResume(){super.onResume(); if(findViewById<LinearLayout?>(9001)!=null) draw()}
 private fun cardBg(c:Int)=GradientDrawable().apply{setColor(c);cornerRadius=20f}
 private fun draw(){
  val root=LinearLayout(this).apply{orientation=1;setPadding(18,18,18,12);setBackgroundColor(Color.rgb(245,247,255))}
  val head=LinearLayout(this).apply{orientation=1;setPadding(20,20,20,20);background=GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,intArrayOf(Color.rgb(75,102,220),Color.rgb(139,82,214))).apply{cornerRadius=26f}}
  head.addView(TextView(this).apply{text="🔒  Strict Mode";textSize=28f;setTextColor(-1);setTypeface(null,1)})
  head.addView(TextView(this).apply{text="Your time. Your rules.";textSize=15f;setTextColor(-1);setPadding(0,6,0,0)})
  root.addView(head)
  root.addView(TextView(this).apply{text="Choose apps and set a daily allowance.";textSize=15f;setTextColor(ink);setPadding(2,16,2,10)})
  val actions=LinearLayout(this).apply{orientation=1;setPadding(10,8,10,8);background=cardBg(-1)}
  actions.addView(action("①  Grant Usage Access",Color.rgb(53,153,125)){startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))})
  actions.addView(action("②  Enable App Monitor",blue){startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))})
  root.addView(actions)
  root.addView(TextView(this).apply{text="DAILY APP LIMITS";textSize=13f;setTextColor(blue);setTypeface(null,1);setPadding(4,18,4,8)})
  val items=LinearLayout(this).apply{id=9001;orientation=1}
  root.addView(ScrollView(this).apply{addView(items)},LinearLayout.LayoutParams(-1,0,1f));setContentView(root)
  @Suppress("DEPRECATION")
  val apps=packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),PackageManager.MATCH_ALL).map{it.activityInfo.packageName to it.loadLabel(packageManager).toString()}.distinctBy{it.first}.filter{it.first!=packageName}.sortedBy{it.second.lowercase()}
  apps.forEach{(pkg,label)->
   val c=LinearLayout(this).apply{orientation=1;setPadding(14,10,14,12);background=cardBg(-1)}
   val check=CheckBox(this).apply{text=label;textSize=16f;setTextColor(ink);isChecked=prefs.getBoolean("on_$pkg",false);buttonTintList=android.content.res.ColorStateList.valueOf(blue)}
   val total=prefs.getInt("min_$pkg",60).coerceIn(1,1440)
   val h=field("Hours",(total/60).toString());val m=field("Minutes",(total%60).toString())
   val reminder=field("Remind every (min)",prefs.getInt("remind_$pkg",30).toString())
   val fields=LinearLayout(this).apply{orientation=1;visibility=if(check.isChecked)View.VISIBLE else View.GONE
    val limitRow=LinearLayout(this@MainActivity).apply{orientation=0;addView(h,LinearLayout.LayoutParams(0,48,1f));addView(Space(this@MainActivity),LinearLayout.LayoutParams(10,1));addView(m,LinearLayout.LayoutParams(0,48,1f))}
    addView(TextView(this@MainActivity).apply{text="Daily limit (hours + minutes)";textSize=12f;setTextColor(ink)})
    addView(limitRow);addView(TextView(this@MainActivity).apply{text="Usage reminder interval";textSize=12f;setTextColor(ink);setPadding(0,8,0,2)});addView(reminder)
   }
   fun save(){val hh=h.text.toString().toIntOrNull()?:return;val mm=m.text.toString().toIntOrNull()?:return;val total=(hh*60+mm).coerceIn(1,1440);val interval=(reminder.text.toString().toIntOrNull()?:prefs.getInt("remind_$pkg",30)).coerceIn(1,1440);prefs.edit().putBoolean("on_$pkg",check.isChecked).putInt("min_$pkg",total).putInt("remind_$pkg",interval).apply()}
   check.setOnCheckedChangeListener{_,on->fields.visibility=if(on)View.VISIBLE else View.GONE;save()}
   val watcher=object:android.text.TextWatcher{override fun beforeTextChanged(s:CharSequence?,st:Int,c:Int,a:Int){};override fun onTextChanged(s:CharSequence?,st:Int,b:Int,c:Int){save()};override fun afterTextChanged(e:android.text.Editable?){}}
   h.addTextChangedListener(watcher);m.addTextChangedListener(watcher);reminder.addTextChangedListener(watcher);c.addView(check);c.addView(fields)
   items.addView(c,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=8})
  }
 }
 private fun field(hintText:String,value:String)=EditText(this).apply{hint=hintText;inputType=InputType.TYPE_CLASS_NUMBER;setSingleLine();setText(value);textSize=15f;setPadding(12,8,12,8);background=cardBg(Color.rgb(242,245,255))}
 private fun action(label:String,color:Int,run:()->Unit)=Button(this).apply{text=label;setTextColor(-1);textSize=14f;isAllCaps=false;background=cardBg(color);setOnClickListener{run()}}
}