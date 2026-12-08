package com.gitz.aieditor

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.activity.ComponentActivity

class SplashActivity : ComponentActivity() {
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep the launcher screen independent from Compose initialization.
        val root = FrameLayout(this).apply {
            setBackgroundColor(android.graphics.Color.rgb(9, 11, 16))
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.gitz_logo_mark)
            contentDescription = "Gitz AI Editor logo"
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val logoSize = (154 * resources.displayMetrics.density).toInt()
        root.addView(
            logo,
            FrameLayout.LayoutParams(logoSize, logoSize, Gravity.CENTER)
        )
        setContentView(root)

        mainHandler.postDelayed({
            if (!isFinishing && !isDestroyed) {
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            }
        }, 1200L)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
