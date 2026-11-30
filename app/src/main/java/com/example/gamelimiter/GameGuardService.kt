package com.example.gamelimiter

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class GameGuardService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var inGame = false
    private var lastTick = 0L
    private val cache = HashMap<String, Boolean>()

    private var overlay: View? = null
    private var promptShowing = false
    private var failCount = 0
    private var lockUntil = 0L
    private var lastProtectCheck = 0L

    private val uiCtx by lazy { ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Light) }
    private val wm by lazy { getSystemService(Context.WINDOW_SERVICE) as WindowManager }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // ------------------------------------------------------------------
    // O'yin vaqtini hisoblash
    // ------------------------------------------------------------------

    private val tick = object : Runnable {
        override fun run() {
            if (!inGame) return
            accumulate()
            val used = Guard.usedMs(this@GameGuardService)
            if (used >= Guard.LIMIT_MS) {
                block()
                return
            }
            val left = Guard.LIMIT_MS - used
            for (w in Guard.WARN_MIN) {
                if (left <= w * 60_000L && !Guard.warned(this@GameGuardService, w)) {
                    Guard.markWarned(this@GameGuardService, w)
                    toast("Diqqat! O'yin vaqtingizdan $w daqiqa qoldi.")
                }
            }
            handler.postDelayed(this, 5000)
        }
    }

    /** Oxirgi tekshiruvdan beri o'tgan vaqtni qo'shadi (ekran o'chiq bo'lsa qo'shmaydi) */
    private fun accumulate() {
        val now = SystemClock.elapsedRealtime()
        val delta = now - lastTick
        lastTick = now
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (pm.isInteractive && delta in 1..60_000) Guard.addMs(this, delta)
    }

    private fun stopCounting() {
        if (inGame) {
            accumulate()
            inGame = false
            handler.removeCallbacks(tick)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        val isState = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED

        if (pkg == packageName) {
            if (isState) stopCounting()
            return
        }

        // Dasturni o'chirishdan himoya
        if (isProtectedPackage(pkg)) checkProtection()

        if (!isState || ignorable(pkg)) return

        if (isGame(pkg)) {
            if (Guard.usedMs(this) >= Guard.LIMIT_MS) {
                block()
                return
            }
            if (!inGame) {
                inGame = true
                lastTick = SystemClock.elapsedRealtime()
                handler.removeCallbacks(tick)
                handler.postDelayed(tick, 5000)
            }
        } else {
            stopCounting()
        }
    }

    private fun ignorable(pkg: String) =
        pkg == "com.android.systemui" || pkg == "android" ||
            pkg.contains("inputmethod") || pkg.contains("keyboard")

    @Suppress("DEPRECATION")
    private fun isGame(pkg: String): Boolean = cache.getOrPut(pkg) {
        if (pkg in Guard.EXTRA_GAMES) return@getOrPut true
        try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            ai.category == ApplicationInfo.CATEGORY_GAME ||
                (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0
        } catch (e: Exception) {
            false
        }
    }

    private fun block() {
        inGame = false
        handler.removeCallbacks(tick)
        performGlobalAction(GLOBAL_ACTION_HOME)
        showLimitDialog()
    }

    // ------------------------------------------------------------------
    // Parol bilan himoya (Sozlamalar / o'chirish oynalarida)
    // ------------------------------------------------------------------

    private fun isProtectedPackage(p: String) =
        p.contains("settings") || p.contains("packageinstaller") ||
            p.contains("permissioncontroller") || p.contains("securitycenter") ||
            p.startsWith("com.vivo") || p.startsWith("com.iqoo")

    private fun checkProtection() {
        if (!Security.hasPin(this) || Security.isUnlocked(this) || promptShowing) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastProtectCheck < 400) return
        lastProtectCheck = now
        try {
            val root = rootInActiveWindow ?: return
            if (containsText(root, "game limiter", 0)) showPinPrompt()
        } catch (e: Exception) {
            // e'tibor bermaymiz
        }
    }

    private fun containsText(n: AccessibilityNodeInfo?, q: String, depth: Int): Boolean {
        if (n == null || depth > 30) return false
        val t = n.text?.toString()?.lowercase()
        val d = n.contentDescription?.toString()?.lowercase()
        if ((t != null && t.contains(q)) || (d != null && d.contains(q))) return true
        for (i in 0 until n.childCount) {
            if (containsText(n.getChild(i), q, depth + 1)) return true
        }
        return false
    }

    // ------------------------------------------------------------------
    // Ekran ustidagi oynalar (overlay)
    // ------------------------------------------------------------------

    private fun showOverlay(v: View) {
        hideOverlay()
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        wm.addView(v, lp)
        overlay = v
    }

    private fun hideOverlay() {
        overlay?.let {
            try { wm.removeView(it) } catch (e: Exception) { }
        }
        overlay = null
        promptShowing = false
    }

    private fun label(t: String, size: Float, color: Int, bold: Boolean) = TextView(uiCtx).apply {
        text = t
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
    }

    private fun card(vararg views: View): View {
        val card = LinearLayout(uiCtx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(16).toFloat()
            }
        }
        views.forEach { card.addView(it) }
        val frame = FrameLayout(uiCtx).apply { setBackgroundColor(Color.argb(190, 0, 0, 0)) }
        frame.addView(
            card,
            FrameLayout.LayoutParams(dp(300), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )
        return frame
    }

    /** Vaqt tugaganda: faqat "OK" tugmasi bor oyna */
    private fun showLimitDialog() {
        val title = label("O'yin vaqti tugadi", 20f, Color.BLACK, true)
        val body = label(
            "Bugungi ${Guard.LIMIT_MIN} daqiqalik o'yin vaqti tugadi. Ertaga yana o'ynashingiz mumkin.",
            16f, Color.DKGRAY, false
        ).apply { setPadding(0, dp(12), 0, dp(12)) }
        val ok = Button(uiCtx).apply {
            text = "OK"
            setOnClickListener { hideOverlay() }
        }
        showOverlay(card(title, body, ok))
    }

    /** Raqamli klaviatura bilan parol so'rash oynasi */
    private fun showPinPrompt() {
        val sb = StringBuilder()
        val title = label("Parolni kiriting", 20f, Color.BLACK, true).apply { gravity = Gravity.CENTER }
        val dots = label(" ", 28f, Color.BLACK, false).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(4))
        }
        val msg = label(" ", 14f, Color.RED, false).apply { gravity = Gravity.CENTER }

        fun refresh() {
            dots.text = if (sb.isEmpty()) " " else "●".repeat(sb.length)
        }

        fun press(k: String) {
            when (k) {
                "⌫" -> if (sb.isNotEmpty()) sb.deleteCharAt(sb.length - 1)
                "OK" -> {
                    val now = SystemClock.elapsedRealtime()
                    if (now < lockUntil) {
                        msg.text = "Biroz kuting..."
                    } else if (Security.check(this, sb.toString())) {
                        Security.unlockFor(this, 120_000)
                        hideOverlay()
                        return
                    } else {
                        failCount++
                        if (failCount >= 5) {
                            failCount = 0
                            lockUntil = now + 30_000
                            msg.text = "5 marta xato. 30 soniya kuting."
                        } else {
                            msg.text = "Noto'g'ri parol"
                        }
                        sb.clear()
                    }
                }
                else -> if (sb.length < 8) sb.append(k)
            }
            refresh()
        }

        val keypad = LinearLayout(uiCtx).apply { orientation = LinearLayout.VERTICAL }
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("⌫", "0", "OK")
        ).forEach { row ->
            val r = LinearLayout(uiCtx)
            row.forEach { k ->
                val b = Button(uiCtx).apply {
                    text = k
                    setOnClickListener { press(k) }
                }
                r.addView(b, LinearLayout.LayoutParams(0, dp(52), 1f))
            }
            keypad.addView(r)
        }

        val cancel = Button(uiCtx).apply {
            text = "Bekor qilish"
            setOnClickListener {
                hideOverlay()
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }

        showOverlay(card(title, dots, msg, keypad, cancel))
        promptShowing = true
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        hideOverlay()
        super.onDestroy()
    }
}
