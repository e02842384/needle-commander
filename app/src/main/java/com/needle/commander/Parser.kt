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
    private const val V = "افتح|اعمل|اسكرول|اسحب|اضغط|ادخل|اكتب|ارجع|اختار|اختر|انزل|اطلع|open|scroll|click|tap|type|back"
    private val split = Regex("\\s+(?:ثم|بعدها|وبعدين|بعد كده|بعد كدة|then)\\s+|[،,.\\n]|\\s+و\\s*(?=(?:$V))")
    private val lead = Regex("^و\\s*(?=(?:$V))")
    private val clickVerbs = listOf("ادخل على", "ادخل", "اضغط على", "اضغط", "افتح", "اختار", "اختر", "click", "tap", "open")
    private val scrollVerbs = listOf("اسكرول", "اسحب", "scroll", "انزل", "اطلع")

    fun segments(s: String) = s.split(split).map { lead.replace(it.trim(), "").trim() }.filter { it.isNotEmpty() }

    fun countIn(s: String): Int {
        Regex("(\\d+)").find(s)?.let { return it.value.toInt().coerceIn(1, 30) }
        if (!s.contains("مر") && !s.contains("times")) return 1
        val m = mapOf("مرتين" to 2, "ثلاث" to 3, "تلات" to 3, "اربع" to 4, "أربع" to 4, "خمس" to 5, "ست" to 6,
            "سبع" to 7, "ثمان" to 8, "تمان" to 8, "تسع" to 9, "عشر" to 10)
        for ((k, v) in m) if (s.contains(k)) return v
        return 1
    }

    fun isUp(s: String) = listOf("فوق", "اعلى", "أعلى", " up", "اطلع").any { s.contains(it) }

    fun scrolls(seg: String) = List(countIn(seg)) { Step.Scroll(!isUp(seg.lowercase())) }

    class State { var appOpened = false }

    fun parseSegment(seg: String, st: State): List<Step> {
        val s = seg.trim().removePrefix("اعمل").trim()
        val low = s.lowercase()
        return when {
            low.startsWith("اكتب") || low.startsWith("type") -> listOf(Step.Type(s.substringAfter(' ', "").trim()))
            low.startsWith("ارجع") || low.startsWith("رجوع") || low.startsWith("back") -> listOf(Step.Back)
            scrollVerbs.any { low.startsWith(it) } -> scrolls(s)
            else -> {
                val verb = clickVerbs.firstOrNull { low.startsWith(it) }
                val rest = if (verb != null) s.substring(verb.length).trim() else s
                val isOpen = verb == "افتح" || verb == "open"
                val hasApp = rest.startsWith("تطبيق") || rest.startsWith("برنامج") || rest.startsWith("app ")
                val name = rest.removePrefix("تطبيق").removePrefix("برنامج").removePrefix("app ").trim()
                if (isOpen && (hasApp || !st.appOpened)) { st.appOpened = true; listOf(Step.Open(name)) }
                else listOf(Step.Click(name))
            }
        }
    }
}

object Planner {
    /** Returns steps and how many segments the model understood. */
    fun plan(text: String): Pair<List<Step>, Int> {
        val st = Parser.State(); val steps = mutableListOf<Step>(); var viaModel = 0
        for (seg in Parser.segments(text)) {
            val calls = NeedleEngine.infer(seg)
            val mapped = calls.flatMap { c -> map(c, seg) }
            if (mapped.isNotEmpty()) {
                viaModel++
                if (mapped.any { it is Step.Open }) st.appOpened = true
                steps += mapped
            } else steps += Parser.parseSegment(seg, st)
        }
        return steps to viaModel
    }

    private fun map(c: Call, seg: String): List<Step> = when (c.name) {
        "open_app" -> c.args.optString("app_name").takeIf { it.isNotBlank() }?.let { listOf(Step.Open(it)) } ?: emptyList()
        "click_text" -> c.args.optString("text").takeIf { it.isNotBlank() }?.let { listOf(Step.Click(it)) } ?: emptyList()
        "type_text" -> c.args.optString("text").takeIf { it.isNotBlank() }?.let { listOf(Step.Type(it)) } ?: emptyList()
        "go_back" -> listOf(Step.Back)
        "scroll" -> List(Parser.countIn(seg)) { Step.Scroll(!c.args.optString("direction").equals("up", true) && !Parser.isUp(seg.lowercase())) }
        else -> emptyList()
    }
}

object Translit {
    private val map = mapOf('ا' to "a", 'أ' to "a", 'إ' to "a", 'آ' to "a", 'ب' to "b", 'ت' to "t", 'ث' to "th", 'ج' to "j",
        'ح' to "h", 'خ' to "kh", 'د' to "d", 'ذ' to "th", 'ر' to "r", 'ز' to "z", 'س' to "s", 'ش' to "sh", 'ص' to "s",
        'ض' to "d", 'ط' to "t", 'ظ' to "z", 'ع' to "a", 'غ' to "gh", 'ف' to "f", 'ق' to "k", 'ك' to "k", 'ل' to "l",
        'م' to "m", 'ن' to "n", 'ه' to "h", 'ة' to "a", 'ي' to "i", 'ى' to "a", 'ئ' to "i", 'ؤ' to "o", 'گ' to "g", 'پ' to "p", 'چ' to "ch")

    fun isArabic(s: String) = s.any { it in '\u0600'..'\u06FF' }

    fun toLatin(s: String): String {
        val sb = StringBuilder()
        for ((i, c) in s.withIndex()) {
            if (c in '\u064B'..'\u0652' || c == '\u0640') continue
            if (c == 'و') sb.append(if (i == 0 || s[i - 1] == ' ') "w" else "o")
            else sb.append(map[c] ?: c.toString())
        }
        return sb.toString()
    }

    fun skeleton(s: String): String {
        var t = s.lowercase().replace(Regex("[^a-z]"), "")
        t = t.replace("kh", "k").replace("sh", "s").replace("th", "t").replace("gh", "k").replace("ph", "f").replace("ch", "k").replace("ck", "k").replace("x", "ks")
        val sb = StringBuilder()
        for (c in t) {
            val m: Char? = when (c) { 'a', 'e', 'i', 'o', 'u', 'y', 'h' -> null; 'b' -> 'p'; 'd' -> 't'; 'g', 'c', 'q' -> 'k'; 'z' -> 's'; 'v' -> 'f'; else -> c }
            if (m != null && (sb.isEmpty() || sb.last() != m)) sb.append(m)
        }
        return sb.toString()
    }

    private fun norm(s: String) = s.trim().replace(Regex("[أإآ]"), "ا").replace('ى', 'ي').replace('ة', 'ه').removePrefix("ال")
    private val ui = mapOf("اصدقاء" to listOf("Friends"), "بحث" to listOf("Search"), "رئيسيه" to listOf("Home"),
        "ملف شخصي" to listOf("Profile"), "اعدادات" to listOf("Settings"), "رسائل" to listOf("Inbox", "Messages"),
        "ارسال" to listOf("Send"), "اعجاب" to listOf("Like"), "تعليق" to listOf("Comment"), "مشاركه" to listOf("Share"),
        "متابعه" to listOf("Follow", "Following"), "استكشاف" to listOf("Discover", "Explore"), "اشتراكات" to listOf("Subscriptions"),
        "مباشر" to listOf("LIVE"), "حفظ" to listOf("Save"), "الغاء" to listOf("Cancel"), "موافق" to listOf("OK"),
        "التالي" to listOf("Next"), "اضافه" to listOf("Add"), "ستوري" to listOf("Story"), "قصص" to listOf("Stories"))

    /** Labels to try on screen: as typed, English UI word, and Franco transliteration. */
    fun candidates(text: String): List<String> {
        val out = linkedSetOf(text)
        if (isArabic(text)) {
            ui[norm(text)]?.let { out += it }
            out += toLatin(norm(text))
        }
        return out.filter { it.isNotBlank() }
    }
}

object Apps {
    private val alias = mapOf("تيك توك" to "tiktok", "واتساب" to "whatsapp", "يوتيوب" to "youtube", "انستجرام" to "instagram",
        "انستغرام" to "instagram", "فيسبوك" to "facebook", "فيس بوك" to "facebook", "تيليجرام" to "telegram",
        "سناب شات" to "snapchat", "كروم" to "chrome", "الكاميرا" to "camera", "الإعدادات" to "settings",
        "الاعدادات" to "settings", "جوجل" to "google", "الخرائط" to "maps", "خرائط" to "maps", "تويتر" to "x")

    fun list(pm: PackageManager): List<Pair<String, String>> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0).map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .distinctBy { it.second }.sortedBy { it.first.lowercase() }
    }

    fun resolve(pm: PackageManager, name: String): Pair<String, String>? {
        val q = name.trim().lowercase()
        if (q.isEmpty()) return null
        val all = list(pm); val a = alias[q] ?: q
        all.firstOrNull { it.first.lowercase() == a }?.let { return it }
        all.firstOrNull { it.first.lowercase().contains(a) || it.second.lowercase().contains(a) }?.let { return it }
        val sk = Translit.skeleton(if (Translit.isArabic(q)) Translit.toLatin(q) else q)
        if (sk.length < 2) return null
        return all.filter { val ls = Translit.skeleton(it.first); ls == sk || (sk.length >= 3 && ls.length >= 3 && (ls.contains(sk) || sk.contains(ls))) }
            .minByOrNull { it.first.length }
    }
}
