package com.lockday

import android.app.Activity
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("rules", Context.MODE_PRIVATE) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 2001)
        }
        draw()
    }
    override fun onResume() { super.onResume(); if (findViewById<LinearLayout?>(9001) != null) draw() }
    private fun draw() {
        val root = LinearLayout(this).apply { orientation=1; setPadding(22,22,22,16) }
        root.addView(TextView(this).apply { text="LockDay"; textSize=28f })
        root.addView(TextView(this).apply { text="Select apps and set their daily limit. Usage resets at local midnight."; textSize=15f })
        root.addView(Button(this).apply { text="Grant Usage Access"; setOnClickListener { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } })
        root.addView(Button(this).apply { text="Enable App Monitor"; setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } })
        val items = LinearLayout(this).apply { id=9001; orientation=1 }
        val scroll=ScrollView(this).apply { addView(items) }
        root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f)); setContentView(root)
        @Suppress("DEPRECATION")
        val launchables=packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }.distinctBy { it.first }.filter { it.first!=packageName }.sortedBy { it.second.lowercase() }
        launchables.forEach { (pkg,label) ->
            val row=LinearLayout(this).apply { orientation=1; setPadding(0,8,0,8) }
            val check=CheckBox(this).apply { text=label; isChecked=prefs.getBoolean("on_$pkg",false) }
            val mins=EditText(this).apply { hint="Daily minutes"; inputType=2; setText(prefs.getInt("min_$pkg",60).toString()); visibility=if(check.isChecked) android.view.View.VISIBLE else android.view.View.GONE }
            fun save() { prefs.edit().putBoolean("on_$pkg",check.isChecked).putInt("min_$pkg",(mins.text.toString().toIntOrNull()?:60).coerceIn(1,1440)).apply() }
            check.setOnCheckedChangeListener { _,on -> mins.visibility=if(on) android.view.View.VISIBLE else android.view.View.GONE; save() }
            mins.setOnFocusChangeListener { _,focus -> if(!focus) save() }
            row.addView(check); row.addView(mins); items.addView(row)
        }
    }
}
