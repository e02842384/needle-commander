package com.needle.commander

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Call(val name: String, val args: JSONObject)

object NeedleEngine {
    @Volatile var state = "جاري تحميل النموذج…"
    @Volatile var ready = false

    private external fun nativeInit(system: String, tools: String): Int
    private external fun nativeComplete(input: String, maxNew: Int): String
    private external fun nativeReset()
    private external fun nativeLoad(cact: ByteArray): Int

    private const val SYSTEM = "You control an Android phone. Convert the user's command into tool calls. Commands may be Arabic, Egyptian dialect or Franco-Arabic."

    private fun tool(name: String, desc: String, vararg p: Triple<String, String, String>): JSONObject {
        val props = JSONObject(); val req = JSONArray()
        for ((n, t, d) in p) { props.put(n, JSONObject().put("type", t).put("description", d)); req.put(n) }
        return JSONObject().put("name", name).put("description", desc)
            .put("parameters", JSONObject().put("type", "object").put("properties", props).put("required", req))
    }

    private val TOOLS = JSONArray()
        .put(tool("open_app", "Open an installed app by its name", Triple("app_name", "string", "name of the app")))
        .put(tool("click_text", "Tap a button, tab or item on screen by its visible label", Triple("text", "string", "visible label")))
        .put(tool("type_text", "Type text into the focused input field", Triple("text", "string", "text to type")))
        .put(tool("go_back", "Press the back button"))
        .put(tool("scroll", "Scroll the screen", Triple("direction", "string", "up or down")))
        .toString()

    fun start(ctx: Context, onDone: () -> Unit) {
        Thread {
            try {
                System.loadLibrary("needlebridge")
                if ("needle.cact" in (ctx.assets.list("") ?: emptyArray())) {
                    val bytes = ctx.assets.open("needle.cact").use { it.readBytes() }
                    if (nativeLoad(bytes) < 0) throw RuntimeException("load failed")
                }
                if (nativeInit(SYSTEM, TOOLS) < 0) throw RuntimeException("init failed")
                ready = true; state = "🧠 نموذج Needle شغال (أوفلاين)"
            } catch (t: Throwable) {
                ready = false; state = "⚠️ النموذج غير متاح، شغال بالقواعد (${t.javaClass.simpleName})"
            }
            onDone()
        }.start()
    }

    @Synchronized
    fun infer(text: String): List<Call> {
        if (!ready) return emptyList()
        return try {
            nativeReset()
            parse(nativeComplete(text, 128))
        } catch (t: Throwable) { emptyList() }
    }

    private fun parse(raw: String): List<Call> {
        if (raw.isBlank()) return emptyList()
        val root: Any = try { JSONObject(raw) } catch (e: Exception) { try { JSONArray(raw) } catch (e2: Exception) { return emptyList() } }
        val arr: JSONArray? = when (root) {
            is JSONArray -> root
            is JSONObject -> listOf("function_calls", "calls", "tool_calls").firstNotNullOfOrNull { root.optJSONArray(it) }
            else -> null
        }
        val out = mutableListOf<Call>()
        if (arr != null) for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name")
            val args = o.optJSONObject("arguments") ?: o.optJSONObject("parameters") ?: JSONObject()
            if (name.isNotEmpty()) out += Call(name, args)
        }
        return out
    }
}
