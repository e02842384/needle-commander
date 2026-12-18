package com.needle.commander

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class AutomationService : AccessibilityService() {
    companion object { var instance: AutomationService? = null }
    private val h = Handler(Looper.getMainLooper())

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    fun run(steps: List<Step>, say: (String) -> Unit) = next(steps, 0, say)

    private fun next(steps: List<Step>, i: Int, say: (String) -> Unit, delay: Long = 1200) {
        h.postDelayed({ exec(steps, i, say) }, delay)
    }

    private fun exec(steps: List<Step>, i: Int, say: (String) -> Unit) {
        if (i >= steps.size) { say("✓ تم تنفيذ كل الأوامر"); return }
        when (val s = steps[i]) {
            is Step.Open -> {
                val app = Apps.resolve(packageManager, s.app)
                val intent = app?.let { packageManager.getLaunchIntentForPackage(it.second) }
                if (intent == null) { say("✗ مش لاقي تطبيق: ${s.app}"); return }
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent); say("• فتحت ${app.first}")
                next(steps, i + 1, say, 3000)
            }
            is Step.Click -> tryClick(Translit.candidates(s.text), 6) { ok ->
                if (ok) { say("• ضغطت على ${s.text}"); next(steps, i + 1, say) } else say("✗ ما لقيتش: ${s.text}")
            }
            is Step.Type -> {
                val n = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                val b = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, s.text) }
                if (n != null && n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)) { say("• كتبت: ${s.text}"); next(steps, i + 1, say) }
                else say("✗ مفيش حقل كتابة نشط")
            }
            Step.Back -> { performGlobalAction(GLOBAL_ACTION_BACK); say("• رجوع"); next(steps, i + 1, say) }
            is Step.Scroll -> {
                val n = findScrollable(rootInActiveWindow)
                n?.performAction(if (s.down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                say("• سحب"); next(steps, i + 1, say, 1800)
            }
        }
    }

    private fun tryClick(texts: List<String>, tries: Int, done: (Boolean) -> Unit) {
        val root = rootInActiveWindow
        for (text in texts) {
            var node = root?.findAccessibilityNodeInfosByText(text)?.firstOrNull()
            while (node != null && !node.isClickable) node = node.parent
            if (node != null && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { done(true); return }
        }
        if (tries <= 0) { done(false); return }
        h.postDelayed({ tryClick(texts, tries - 1, done) }, 800)
    }

    private fun findScrollable(n: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (n == null) return null
        if (n.isScrollable) return n
        for (c in 0 until n.childCount) findScrollable(n.getChild(c))?.let { return it }
        return null
    }
}
