package com.ckleaner.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.ckleaner.app.MainActivity
import com.ckleaner.app.core.Perms
import com.ckleaner.app.core.toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Automates the system App-info screen: opens it for each chosen app, then taps
 * "Storage" → "Clear cache" (cache mode) or "Force stop" → "OK" (hibernate mode).
 * Runs only when the user starts it from CKleaner.
 */
class CacheCleanerService : AccessibilityService() {

    enum class Mode { CLEAR_CACHE, FORCE_STOP }

    companion object {
        @Volatile private var instance: CacheCleanerService? = null
        private val _status = MutableStateFlow<String?>(null)
        val status: StateFlow<String?> = _status
        private val _finished = MutableStateFlow(0)
        val finished: StateFlow<Int> = _finished

        /** Returns false if the service is not enabled (user is sent to settings). */
        fun start(ctx: Context, pkgs: List<String>, mode: Mode): Boolean {
            val s = instance
            if (s == null || !Perms.hasAccessibility(ctx)) {
                ctx.toast("Accessibility-তে \"CKleaner অটো ক্লিন\" চালু করুন")
                ctx.startActivity(Perms.accessibilityIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return false
            }
            if (pkgs.isEmpty()) return true
            s.begin(pkgs, mode)
            return true
        }

        fun stop() { instance?.finish() }

        private val STORAGE = listOf("Storage & cache", "Storage and cache", "Storage", "স্টোরেজ ও ক্যাশে", "স্টোরেজ এবং ক্যাশে", "স্টোরেজ")
        private val CLEAR_CACHE = listOf("Clear cache", "CLEAR CACHE", "ক্যাশে সাফ করুন", "ক্যাশ সাফ করুন", "ক্যাশে মুছুন", "ক্যাশ মুছুন")
        private val FORCE_STOP = listOf("Force stop", "FORCE STOP", "জোর করে থামান", "বলপূর্বক থামান", "ফোর্স স্টপ")
        private val OK = listOf("OK", "Ok", "ঠিক আছে", "Force stop", "জোর করে থামান")
    }

    private val handler = Handler(Looper.getMainLooper())
    private val queue = ArrayDeque<String>()
    private var mode = Mode.CLEAR_CACHE
    private var current: String? = null
    private var step = 0
    private var attempts = 0
    private var total = 0

    override fun onServiceConnected() { instance = this }
    override fun onDestroy() { if (instance === this) instance = null; super.onDestroy() }
    override fun onInterrupt() {}

    private fun begin(pkgs: List<String>, m: Mode) {
        queue.clear(); queue.addAll(pkgs); mode = m; total = pkgs.size
        next()
    }

    private val timeout = Runnable { next() }
    private val tick = Runnable { act() }

    private fun next() {
        handler.removeCallbacks(timeout); handler.removeCallbacks(tick)
        val p = queue.removeFirstOrNull() ?: run { finish(); return }
        current = p; step = 0; attempts = 0
        val label = if (mode == Mode.CLEAR_CACHE) "ক্যাশ মুছছে" else "হাইবারনেট করছে"
        _status.value = "$label ${total - queue.size}/$total"
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$p"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        )
        handler.postDelayed(timeout, 9000)
        handler.postDelayed(tick, 900)
    }

    private fun finish() {
        handler.removeCallbacks(timeout); handler.removeCallbacks(tick)
        val wasRunning = current != null
        current = null; queue.clear()
        _status.value = null
        if (wasRunning) {
            _finished.value = _finished.value + 1
            startActivity(Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (current == null) return
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, 350)
    }

    private fun doneSoon() {
        step = 99
        handler.removeCallbacks(tick)
        handler.postDelayed({ next() }, 600)
    }

    private fun act() {
        if (current == null || step == 99) return
        val root = rootInActiveWindow ?: return
        attempts++
        when (mode) {
            Mode.CLEAR_CACHE -> when (step) {
                0 -> when (click(root, STORAGE)) {
                    Click.OK -> { step = 1; attempts = 0 }
                    else -> if (attempts % 3 == 0) scroll(root)
                }
                1 -> when (click(root, CLEAR_CACHE)) {
                    Click.OK, Click.DISABLED -> doneSoon()
                    else -> if (attempts % 3 == 0) scroll(root)
                }
            }
            Mode.FORCE_STOP -> when (step) {
                0 -> when (click(root, FORCE_STOP)) {
                    Click.OK -> { step = 1; attempts = 0 }
                    Click.DISABLED -> doneSoon() // already stopped
                    else -> {}
                }
                1 -> if (click(root, OK) == Click.OK) doneSoon()
            }
        }
        if (step != 99) handler.postDelayed(tick, 700)
    }

    private enum class Click { OK, DISABLED, NOT_FOUND }

    private fun click(root: AccessibilityNodeInfo, texts: List<String>): Click {
        for (t in texts) {
            val nodes = root.findAccessibilityNodeInfosByText(t) ?: continue
            for (n in nodes) {
                val txt = (n.text ?: n.contentDescription)?.toString()?.trim() ?: continue
                if (!txt.equals(t, ignoreCase = true)) continue
                var target: AccessibilityNodeInfo? = n
                while (target != null && !target.isClickable) target = target.parent
                val node = target ?: n
                if (!node.isEnabled || !n.isEnabled) return Click.DISABLED
                if (node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return Click.OK
            }
        }
        return Click.NOT_FOUND
    }

    private fun scroll(root: AccessibilityNodeInfo) {
        fun find(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
            if (n == null) return null
            if (n.isScrollable) return n
            for (i in 0 until n.childCount) find(n.getChild(i))?.let { return it }
            return null
        }
        find(root)?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
    }
}
