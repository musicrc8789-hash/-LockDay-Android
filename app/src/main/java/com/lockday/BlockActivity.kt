package com.lockday

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

class BlockActivity : Activity() {
    companion object {
        const val EXTRA_PACKAGE = "blocked_package"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply {
            text = "Daily limit reached. This app unlocks after midnight."
            textSize = 24f
            gravity = Gravity.CENTER
            setPadding(28, 28, 28, 28)
        })
    }
}
