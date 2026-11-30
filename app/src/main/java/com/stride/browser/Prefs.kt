package com.stride.browser

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri

const val DEF_STRIDE = "https://zeer866.github.io/stride-search/"

object Prefs {
    private lateinit var sp: SharedPreferences

    @JvmField var dirty = false
    @JvmField var clearNow = false

    val ENGINES = linkedMapOf(
        "Google" to "https://www.google.com/search?q=",
        "Stride" to "",
        "Bing" to "https://www.bing.com/search?q=",
        "DuckDuckGo" to "https://duckduckgo.com/?q=",
        "Brave" to "https://search.brave.com/search?q=",
        "Ecosia" to "https://www.ecosia.org/search?q=",
        "Startpage" to "https://www.startpage.com/do/search?q="
    )

    fun init(c: Context) {
        if (!::sp.isInitialized) {
            sp = c.applicationContext.getSharedPreferences("stride", Context.MODE_PRIVATE)
        }
    }

    fun bool(k: String, d: Boolean): Boolean = sp.getBoolean(k, d)
    fun str(k: String, d: String): String = sp.getString(k, d) ?: d

    fun set(k: String, v: Any) {
        val e = sp.edit()
        when (v) {
            is Boolean -> e.putBoolean(k, v)
            is String -> e.putString(k, v)
        }
        e.apply()
    }

    private fun strideBase(): String {
        var b = str("strideurl", DEF_STRIDE).trim()
        if (!b.startsWith("http")) b = DEF_STRIDE
        if (!b.endsWith("/")) b += "/"
        return b
    }

    fun searchUrl(q: String): String {
        val name = str("engine", "Google")
        val enc = Uri.encode(q)
        if (name == "Stride") return strideBase() + "?q=" + enc
        val custom = str("custom", "")
        if (name == "Personalizado" && custom.contains("%s")) return custom.replace("%s", enc)
        val base = ENGINES[name]
        return (if (base.isNullOrEmpty()) ENGINES["Google"]!! else base) + enc
    }

    fun homeUrl(): String {
        val h = str("home", "").trim()
        if (h.startsWith("http")) return h
        val name = str("engine", "Google")
        if (name == "Stride") return strideBase()
        val src = if (name == "Personalizado") str("custom", "") else (ENGINES[name] ?: "")
        val u = Uri.parse(src)
        val host = u.host
        return if (u.scheme != null && host != null) "${u.scheme}://$host" else "https://www.google.com"
    }
}

object Th {
    fun dark(c: Context): Boolean = when (Prefs.str("theme", "system")) {
        "dark" -> true
        "light" -> false
        else -> (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

    fun accent(): Int = try {
        Color.parseColor(Prefs.str("accent", "#0A6CFF"))
    } catch (_: Exception) {
        Color.parseColor("#0A6CFF")
    }

    fun bg(d: Boolean): Int = Color.parseColor(if (d) "#081428" else "#EAF4FF")
    fun card(d: Boolean): Int = Color.parseColor(if (d) "#10213F" else "#FFFFFF")
    fun ink(d: Boolean): Int = Color.parseColor(if (d) "#E8F1FF" else "#0B1F44")
    fun mut(d: Boolean): Int = Color.parseColor(if (d) "#8FA6CC" else "#5B7099")
}
