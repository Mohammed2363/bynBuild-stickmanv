package com.gokux.stickwarrior

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Toast

/**
 * نقطة الدخول الوحيدة للتطبيق. اللعبة بالكامل مرسومة داخل [GameView]
 * عبر Canvas API فقط، بدون أي مكتبات خارجية.
 */
class MainActivity : Activity() {

    private lateinit var gameView: GameView

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // إبقاء الشاشة مضاءة أثناء اللعب
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        
        // دعم الشاشات اللي فيها نوتش (Notch) عشان اللعبة متتقصش
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        hideSystemBars()
        
        gameView = GameView(this)
        setContentView(gameView)
        
        // رسالة ترحيبية بسيطة عند فتح اللعبة
        Toast.makeText(this, "GokuX Stick Warrior - Ready!", Toast.LENGTH_SHORT).show()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    /** إخفاء أشرطة النظام للحصول على تجربة ملء الشاشة (Full Immersive) */
    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // الطريقة الحديثة لأندرويد 11 وأحدث
            window.setDecorFitsSystemWindows(false)
            val controller = window.insetsController
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            // الطريقة القديمة لأندرويد 10 وأقدم
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                )
        }
    }

    // --- إدارة دورة حياة اللعبة (Game Loop) ---

    override fun onResume() {
        super.onResume()
        // هنا بنبلغ الـ GameView إن اللعبة رجعت للشاشة (عشان يستأنف الرسم والتحديث)
        // تأكد إن دالة resume() موجودة في GameView
        // gameView.resume() 
    }

    override fun onPause() {
        super.onPause()
        // هنا بنبلغ الـ GameView إن اللعبة اتقفلت أو دخلت في الخلفية (عشان يوقف الرسم ويوقف الأصوات)
        // تأكد إن دالة pause() موجودة في GameView
        // gameView.pause()
    }

    override fun onDestroy() {
        super.onDestroy()
        // تنظيف الموارد لو محتاج
    }
}