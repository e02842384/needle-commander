package com.needle.commander

import android.content.Intent
import android.content.pm.PackageManager

sealed class Step {
    data class Open(val app: String) : Step()
    data class Click(val text: String) : Step()
    data class Type(val text: String) : Step()
    object Back : Step()
    data class Scroll(val down: Boolean) : Step()
}

object Parser {
    private val split = Regex("\\s+(?:ثم|بعدها|وبعدين|بعد كده|then)\\s+|[،,.]")
    private val clickVerbs = listOf("ادخل على", "ادخل", "اضغط على", "اضغط", "افتح", "اختار", "اختر", "click", "tap", "open")

    fun parse(input: String): List<Step> {
        val steps = mutableListOf<Step>()
        var appOpened = false
        for (raw in input.split(split)) {
            var s = raw.trim().removePrefix("و").trim()
            if (s.isEmpty()) continue
            val low = s.lowercase()
            when {
                low.startsWith("اكتب") || low.startsWith("type") ->
                    steps += Step.Type(s.substringAfter(' ', "").trim())
                low.startsWith("ارجع") || low.startsWith("رجوع") || low.startsWith("back") -> steps += Step.Back
                low.startsWith("اسحب") || low.startsWith("اسكرول") || low.startsWith("scroll") ->
                    steps += Step.Scroll(!(low.contains("فوق") || low.contains("اعلى") || low.contains("أعلى") || low.contains("up")))
                else -> {
                    val verb = clickVerbs.firstOrNull { low.startsWith(it) }
                    val rest = if (verb != null) s.substring(verb.length).trim() else s
                    val isOpen = verb == "افتح" || verb == "open"
                    val hasAppWord = rest.startsWith("تطبيق") || rest.startsWith("app ")
                    val name = rest.removePrefix("تطبيق").removePrefix("app ").trim()
                    if (isOpen && (hasAppWord || !appOpened)) { steps += Step.Open(name); appOpened = true }
                    else steps += Step.Click(name)
                }
            }
        }
        return steps
    }
}

object Apps {
    private val alias = mapOf(
        "تيك توك" to "tiktok", "واتساب" to "whatsapp", "يوتيوب" to "youtube", "انستجرام" to "instagram",
        "انستغرام" to "instagram", "فيسبوك" to "facebook", "فيس بوك" to "facebook", "تيليجرام" to "telegram",
        "سناب شات" to "snapchat", "كروم" to "chrome", "الكاميرا" to "camera", "الإعدادات" to "settings",
        "الاعدادات" to "settings", "جوجل" to "google", "الخرائط" to "maps", "خرائط" to "maps", "تويتر" to "x"
    )

    fun list(pm: PackageManager): List<Pair<String, String>> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .distinctBy { it.second }.sortedBy { it.first.lowercase() }
    }

    fun resolve(pm: PackageManager, name: String): Pair<String, String>? {
        val q = name.trim().lowercase()
        val target = alias[q] ?: q
        val all = list(pm)
        return all.firstOrNull { it.first.lowercase() == target }
            ?: all.firstOrNull { it.first.lowercase().contains(target) || it.second.lowercase().contains(target) }
    }
}
