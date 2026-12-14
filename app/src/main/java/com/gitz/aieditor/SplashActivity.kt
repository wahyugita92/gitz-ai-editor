package com.gitz.aieditor

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.activity.ComponentActivity

/**
 * Lightweight native splash screen.
 * Avoids initializing Compose before the main editor is opened, which is
 * especially helpful on older Android devices.
 */
class SplashActivity : ComponentActivity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var launchMainRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.rgb(9, 11, 16)
        window.navigationBarColor = Color.rgb(9, 11, 16)

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(9, 11, 16))
        }

        val logo = ImageView(this).apply {
            setImageResource(R.drawable.gitz_logo_mark)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Gitz AI Editor logo"
        }

        val logoSize = (154f * resources.displayMetrics.density).toInt()
        val params = FrameLayout.LayoutParams(logoSize, logoSize, Gravity.CENTER)
        root.addView(logo, params)
        setContentView(root)

        launchMainRunnable = Runnable {
            if (!isFinishing && !isDestroyed) {
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            }
        }
        mainHandler.postDelayed(launchMainRunnable!!, 1200L)
    }

    override fun onDestroy() {
        launchMainRunnable?.let(mainHandler::removeCallbacks)
        launchMainRunnable = null
        super.onDestroy()
    }
}
