package com.arrbisto.izanami.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.arrbisto.izanami.jni.NativeIzanamiBridge

class IzanamiAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: IzanamiAccessibilityService? = null
            private set

        fun isEnabled(): Boolean = instance != null
    }

    private var lastEventTimeMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val now = System.currentTimeMillis()
        if (now - lastEventTimeMs < 16L) return // 16 ms frame debounce
        lastEventTimeMs = now

        val pkg = event?.packageName?.toString().orEmpty()
        val root = rootInActiveWindow ?: return
        val summary = StringBuilder()
        var count = 0
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null || count >= 40) return
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val text = node.text?.toString().orEmpty().ifBlank { node.contentDescription?.toString().orEmpty() }
            if ((node.isClickable || node.isEditable || text.isNotBlank()) && rect.width() > 0 && rect.height() > 0) {
                count++
                if (summary.length < 180) {
                    summary.append("[$count] \"${text.take(20)}\" (${rect.centerX()},${rect.centerY()}) ")
                }
            }
            for (i in 0 until node.childCount) {
                if (count >= 40) break
                walk(node.getChild(i))
            }
        }
        walk(root)
        NativeIzanamiBridge.pushScreenState(pkg, summary.toString())
        drainGestureRing()
    }

    fun drainGestureRing(maxPerTick: Int = 8): Int {
        var processed = 0
        while (processed < maxPerTick) {
            val action = NativeIzanamiBridge.ringPopGesture() ?: break
            when (action.actionType) {
                1 -> dispatchTap(action.x1, action.y1, action.durationMs.toLong().coerceIn(32L, 400L))
                2 -> dispatchSwipe(action.x1, action.y1, action.x2, action.y2, action.durationMs.toLong().coerceIn(80L, 1200L))
                4 -> performGlobalAction(GLOBAL_ACTION_BACK)
                5 -> performGlobalAction(GLOBAL_ACTION_HOME)
            }
            processed++
        }
        return processed
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event != null) {
            val isDown = event.action == KeyEvent.ACTION_DOWN
            val isUp = event.action == KeyEvent.ACTION_UP
            if (isDown || isUp) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_BUTTON_L1,
                    KeyEvent.KEYCODE_BUTTON_L2 -> {
                        NativeIzanamiBridge.onAirTriggerEvent(0, isDown)
                    }
                    KeyEvent.KEYCODE_BUTTON_R1,
                    KeyEvent.KEYCODE_BUTTON_R2 -> {
                        NativeIzanamiBridge.onAirTriggerEvent(1, isDown)
                    }
                }
            }
        }
        return super.onKeyEvent(event)
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
    }

    fun dispatchTap(x: Float, y: Float, durationMs: Long = 56L) {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        dispatchGesture(gesture, null, null)
    }

    fun dispatchSwipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 260L) {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
            .build()
        dispatchGesture(gesture, null, null)
    }

    fun dispatchStrokePath(path: Path, durationMs: Long = 280L, startTimeMs: Long = 0L): Boolean {
        val clampedDuration = durationMs.coerceIn(40L, 5000L)
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, startTimeMs.coerceAtLeast(0L), clampedDuration))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun dispatchStrokeSequence(paths: List<Path>, durationMs: Long = 260L, gapMs: Long = 45L): Int {
        if (paths.isEmpty()) return 0
        val clampedDuration = durationMs.coerceIn(40L, 5000L)
        val builder = GestureDescription.Builder()
        var offsetMs = 0L
        var added = 0
        for (p in paths.take(GestureDescription.getMaxStrokeCount())) {
            builder.addStroke(GestureDescription.StrokeDescription(p, offsetMs, clampedDuration))
            offsetMs += clampedDuration + gapMs.coerceAtLeast(0L)
            added++
        }
        if (added > 0) {
            dispatchGesture(builder.build(), null, null)
        }
        return added
    }
}
