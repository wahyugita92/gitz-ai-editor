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
 *
 * Keep startup independent from Compose so a Compose initialization/rendering
 * issue cannot prevent the launcher screen from appearing.
 */
class SplashActivity : ComponentActivity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val openMainActivity = Runnable {
        if (!isFinishing && !isDestroyed) {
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
        val logo = ImageView(this).apply {
            contentDescription = "Gitz AI Editor logo"
            scaleType = ImageView.ScaleType.FIT_CENTER
            // If the optional logo resource cannot be decoded, keep the splash
            // screen alive and continue to the main activity instead of crashing.
            runCatching { setImageResource(R.drawable.gitz_logo_mark) }
        }
        val logoSize = (154f * resources.displayMetrics.density).toInt()
        root.addView(
            logo,
            FrameLayout.LayoutParams(logoSize, logoSize, Gravity.CENTER)
        )
        setContentView(root)

        mainHandler.postDelayed(openMainActivity, 1200L)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(openMainActivity)
        super.onDestroy()
    }
}
