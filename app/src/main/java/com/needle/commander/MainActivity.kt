package com.needle.commander

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    private lateinit var input: EditText
    private lateinit var chips: LinearLayout
    private lateinit var status: TextView
    private lateinit var enableBtn: Button
    private lateinit var log: TextView
    private lateinit var modelStatus: TextView
    private val seps = listOf(" ثم ", " بعدها ", "،", ",")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun box(fill: Int, r: Int, stroke: Int = Color.TRANSPARENT, w: Int = 0) = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(r).toFloat(); if (w > 0) setStroke(dp(w), stroke)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(24), dp(20), dp(20))
            setBackgroundColor(Color.WHITE); layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        root.addView(TextView(this).apply { text = "Needle Commander"; textSize = 26f; setTextColor(Color.BLACK); typeface = Typeface.DEFAULT_BOLD })
        root.addView(TextView(this).apply { text = "اكتب أمرك وأنا أنفذه على الشاشة"; textSize = 14f; setTextColor(0xFF71717A.toInt()); setPadding(0, dp(2), 0, dp(16)) })

        modelStatus = TextView(this).apply { textSize = 13f; setTextColor(Color.BLACK); text = NeedleEngine.state; setPadding(0, 0, 0, dp(12)) }
        root.addView(modelStatus)
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = box(0xFFF4F4F5.toInt(), 20); setPadding(dp(16), dp(14), dp(16), dp(14)) }
        status = TextView(this).apply { textSize = 14f; setTextColor(Color.BLACK) }
        enableBtn = Button(this).apply {
            text = "تفعيل خدمة الإمكانية"; setTextColor(Color.WHITE); background = box(Color.BLACK, 14); isAllCaps = false
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        card.addView(status); card.addView(enableBtn, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(10) })
        root.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })

        input = EditText(this).apply {
            hint = "مثال: افتح تطبيق تيك توك ثم ادخل على الأصدقاء"; setHintTextColor(0xFFA1A1AA.toInt())
            setTextColor(Color.BLACK); textSize = 16f; minLines = 3; gravity = Gravity.TOP or Gravity.START
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = box(Color.WHITE, 20, Color.BLACK, 2); setPadding(dp(16), dp(14), dp(16), dp(14))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { refreshChips() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, c: Int, d: Int) {}
            })
        }
        root.addView(input, LinearLayout.LayoutParams(-1, -2))

        chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12); bottomMargin = dp(12) })

        root.addView(Button(this).apply {
            text = "تنفيذ"; textSize = 16f; setTextColor(Color.WHITE); background = box(Color.BLACK, 20); isAllCaps = false
            setOnClickListener { runCommand() }
        }, LinearLayout.LayoutParams(-1, dp(54)))

        log = TextView(this).apply { textSize = 14f; setTextColor(Color.BLACK); setPadding(dp(4), dp(16), dp(4), 0) }
        root.addView(ScrollView(this).apply { addView(log) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        refreshChips()
        NeedleEngine.start(this) { runOnUiThread { modelStatus.text = NeedleEngine.state } }
    }

    override fun onResume() { super.onResume(); updateStatus() }

    private fun updateStatus() {
        val on = AutomationService.instance != null
        status.text = if (on) "● الخدمة شغالة وجاهزة" else "○ الخدمة متوقفة — فعّلها من الإعدادات ثم اختر Needle Commander"
        enableBtn.visibility = if (on) View.GONE else View.VISIBLE
    }

    private fun segStart(t: String): Int = seps.maxOf { val i = t.lastIndexOf(it); if (i < 0) 0 else i + it.length }

    private fun refreshChips() {
        chips.removeAllViews()
        val t = input.text.toString()
        val start = segStart(t)
        val seg = t.substring(start).trim()
        val m = Regex("^افتح\\s*(?:تطبيق)?\\s*(.*)$").find(seg)
        if (m != null) {
            val q = m.groupValues[1].lowercase()
            val apps = Apps.list(packageManager).filter { q.isEmpty() || it.first.lowercase().contains(q) }.take(10)
            if (apps.isNotEmpty() && apps.none { it.first.lowercase() == q }) {
                apps.forEach { a -> addChip("افتح تطبيق ${a.first}") { input.setText(t.substring(0, start) + "افتح تطبيق ${a.first} "); input.setSelection(input.text.length) } }
                return
            }
        }
        val tpl = if (t.isBlank()) listOf("افتح تطبيق ") else listOf("ثم ادخل على ", "ثم اضغط على ", "ثم اكتب ", "ثم ارجع", "ثم اسحب لأسفل")
        tpl.forEach { x -> addChip(x.trim() + if (x.endsWith(" ")) " …" else "") {
            val sep = if (t.isBlank() || t.endsWith(" ")) "" else " "
            input.setText(t + sep + x); input.setSelection(input.text.length); input.requestFocus()
        } }
    }

    private fun addChip(label: String, onClick: () -> Unit) {
        chips.addView(TextView(this).apply {
            text = label; textSize = 14f; setTextColor(Color.BLACK); background = box(Color.WHITE, 18, Color.BLACK, 1)
            setPadding(dp(14), dp(8), dp(14), dp(8)); setOnClickListener { onClick() }
        }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
    }

    private fun runCommand() {
        val svc = AutomationService.instance
        if (svc == null) { updateStatus(); log.text = "فعّل الخدمة الأول."; return }
        val text = input.text.toString()
        if (text.isBlank()) { log.text = "اكتب أمر الأول."; return }
        log.text = "جاري فهم الأمر…"
        Thread {
            val (steps, viaModel) = Planner.plan(text)
            runOnUiThread {
                if (steps.isEmpty()) { log.text = "ما فهمتش الأمر."; return@runOnUiThread }
                log.text = "فهمت ${steps.size} خطوة (النموذج فهم $viaModel جزء)\n"
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                svc.run(steps) { msg -> runOnUiThread { log.append(msg + "\n") } }
            }
        }.start()
    }
}
