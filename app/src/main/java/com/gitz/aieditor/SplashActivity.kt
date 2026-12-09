package com.gitz.aieditor

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView

/**
 * Minimal platform-native splash screen.
 *
 * Keep startup independent from Compose so the logo can be displayed before
 * the editor's Compose UI is initialized. This is intentionally API-27 safe.
 */
class SplashActivity : Activity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var launchEditor: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val density = resources.displayMetrics.density
        val logoSize = (154f * density).toInt()

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(9, 11, 16))
        }

        val logo = ImageView(this).apply {
            setImageResource(R.drawable.gitz_logo_mark)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Gitz AI Editor"
        }

        root.addView(
            logo,
            FrameLayout.LayoutParams(logoSize, logoSize, Gravity.CENTER)
        )
        setContentView(root)

        launchEditor = Runnable {
            if (!isFinishing && !isDestroyed) {
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            }
        }
        mainHandler.postDelayed(launchEditor!!, 1800L)
    }

    override fun onDestroy() {
        launchEditor?.let(mainHandler::removeCallbacks)
        launchEditor = null
        super.onDestroy()
    }
}
