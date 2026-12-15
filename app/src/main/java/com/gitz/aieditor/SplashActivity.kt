package com.gitz.aieditor

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView

/**
 * Minimal framework-only launcher activity.
 * Keep AndroidX/Compose initialization out of the first screen on Android 8.1.
 */
class SplashActivity : Activity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val launchMainRunnable = Runnable {
        if (!isFinishing) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(9, 11, 16)
        window.navigationBarColor = Color.rgb(9, 11, 16)

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(9, 11, 16))
        }

        // Add a safe text fallback first so drawable inflation cannot leave
        // the launcher with an empty screen.
        val fallback = TextView(this).apply {
            text = "GITZ"
            textSize = 34f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        root.addView(
            fallback,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        setContentView(root)

        runCatching {
            ImageView(this).apply {
                setImageResource(R.drawable.gitz_logo_mark)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "Gitz AI Editor logo"
            }
        }.onSuccess { logo ->
            val logoSize = (154f * resources.displayMetrics.density).toInt()
            root.removeView(fallback)
            root.addView(
                logo,
                FrameLayout.LayoutParams(logoSize, logoSize, Gravity.CENTER)
            )
        }

        mainHandler.postDelayed(launchMainRunnable, 1200L)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(launchMainRunnable)
        super.onDestroy()
    }
}
