package com.stride.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayInputStream

class MainActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var addr: EditText
    private lateinit var prog: ProgressBar
    private lateinit var root: LinearLayout
    private lateinit var bar: LinearLayout
    private lateinit var defaultUA: String
    private val glyphs = mutableListOf<TextView>()
    private var blocked = 0
    private var lastTop: Boolean? = null
    private var dark = false

    @Volatile private var adsOn = true
    @Volatile private var httpsOn = true
    @Volatile private var extra: List<String> = emptyList()

    private val trk = Regex("^(utm_|fbclid|gclid|msclkid|igshid|yclid)")
    private val desktopUA =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    private val adHosts = ("doubleclick.net googlesyndication.com googleadservices.com adservice.google.com " +
        "google-analytics.com googletagmanager.com googletagservices.com connect.facebook.net ads.twitter.com " +
        "analytics.twitter.com adnxs.com taboola.com outbrain.com criteo.com criteo.net pubmatic.com " +
        "rubiconproject.com openx.net adsrvr.org scorecardresearch.com quantserve.com hotjar.com mixpanel.com " +
        "popads.net propellerads.com exoclick.com adsterra.com mgid.com revcontent.com amazon-adsystem.com " +
        "moatads.com adform.net smartadserver.com yieldmo.com 33across.com bidswitch.net casalemedia.com " +
        "clickadu.com trafficjunky.com juicyads.com onclickads.net adcash.com zedo.com ads.yahoo.com " +
        "advertising.com").split(" ")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()

    private fun isAd(host: String?): Boolean {
        if (host == null) return false
        val h = host.lowercase()
        return adHosts.any { h == it || h.endsWith(".$it") } ||
            extra.any { h == it || h.endsWith(".$it") }
    }

    private fun btn(t: String, a: () -> Unit): TextView = TextView(this).apply {
        text = t
        textSize = 24f
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(0, dp(46), 1f)
        val tv = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)
        setBackgroundResource(tv.resourceId)
        setOnClickListener { a() }
        glyphs.add(this)
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        Prefs.init(this)

        web = WebView(this)
        defaultUA = web.settings.userAgentString
        web.settings.apply {
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            loadWithOverviewMode = true
            useWideViewPort = true
        }

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView?, r: WebResourceRequest?): WebResourceResponse? {
                if (r != null && adsOn && isAd(r.url.host)) {
                    blocked++
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                return null
            }

            override fun shouldOverrideUrlLoading(v: WebView?, r: WebResourceRequest?): Boolean {
                val u = r?.url ?: return true
                return when (u.scheme) {
                    "https" -> false
                    "http" -> if (httpsOn) {
                        v?.loadUrl(u.buildUpon().scheme("https").build().toString())
                        true
                    } else false
                    "tel", "mailto" -> {
                        try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (_: Exception) {}
                        true
                    }
                    else -> true
                }
            }

            override fun onPageStarted(v: WebView?, url: String?, f: Bitmap?) {
                prog.visibility = View.VISIBLE
                if (url != null && !addr.hasFocus()) showUrl(url)
            }

            override fun onPageFinished(v: WebView?, url: String?) {
                prog.visibility = View.GONE
                if (url != null && !addr.hasFocus()) showUrl(url)
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView?, p: Int) {
                prog.progress = p
            }
        }
        web.setDownloadListener { url, ua, cd, mime, _ ->
            try {
                val req = DownloadManager.Request(Uri.parse(url))
                    .setMimeType(mime)
                    .addRequestHeader("User-Agent", ua)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS, URLUtil.guessFileName(url, cd, mime)
                    )
                (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
                toast("Descargando…")
            } catch (_: Exception) {
                toast("No se pudo descargar")
            }
        }

        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        prog = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }
        addr = EditText(this).apply {
            hint = "Busca o escribe una dirección"
            setSingleLine()
            textSize = 16f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setSelectAllOnFocus(true)
            setPadding(dp(18), 0, dp(18), 0)
            background = GradientDrawable().apply { cornerRadius = dp(24).toFloat() }
            setOnEditorActionListener { _, id, ev ->
                if (id == EditorInfo.IME_ACTION_GO || ev?.keyCode == KeyEvent.KEYCODE_ENTER) {
                    go(text.toString())
                    hideKb()
                    clearFocus()
                    true
                } else false
            }
            setOnFocusChangeListener { _, focused ->
                if (focused) {
                    setText(web.url ?: "")
                    post { selectAll() }
                }
            }
        }

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(btn("‹") { if (web.canGoBack()) web.goBack() })
        row.addView(btn("›") { if (web.canGoForward()) web.goForward() })
        row.addView(btn("⌂") { load(Prefs.homeUrl()) })
        row.addView(btn("↻") { web.reload() })
        row.addView(btn("⋮") { }.also { b -> b.setOnClickListener { menu(b) } })

        val mp = ViewGroup.LayoutParams.MATCH_PARENT
        bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(4))
            elevation = dp(8).toFloat()
        }
        bar.addView(addr, LinearLayout.LayoutParams(mp, dp(46)))
        bar.addView(row, LinearLayout.LayoutParams(mp, dp(50)))
        setContentView(root)

        applySettings()

        val data = intent?.data
        val last = Prefs.str("last", "")
        when {
            data != null -> load(data.toString())
            Prefs.bool("restore", false) && last.startsWith("http") -> load(last)
            else -> load(Prefs.homeUrl())
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("DEPRECATION")
    private fun applySettings() {
        dark = Th.dark(this)
        adsOn = Prefs.bool("ads", true)
        httpsOn = Prefs.bool("https", true)
        extra = Prefs.str("block", "").lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }

        window.statusBarColor = Th.bg(dark)
        window.navigationBarColor = Th.card(dark)
        window.decorView.systemUiVisibility =
            if (dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        root.setBackgroundColor(Th.bg(dark))
        bar.setBackgroundColor(Th.card(dark))
        (addr.background as GradientDrawable).setColor(Th.bg(dark))
        addr.setTextColor(Th.ink(dark))
        addr.setHintTextColor(Th.mut(dark))
        glyphs.forEach { it.setTextColor(Th.ink(dark)) }
        prog.progressTintList = ColorStateList.valueOf(Th.accent())

        val top = Prefs.str("barpos", "bottom") == "top"
        if (lastTop != top) {
            lastTop = top
            root.removeAllViews()
            val mp = ViewGroup.LayoutParams.MATCH_PARENT
            val pl = LinearLayout.LayoutParams(mp, dp(3))
            val wl = LinearLayout.LayoutParams(mp, 0, 1f)
            val bl = LinearLayout.LayoutParams(mp, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (top) {
                root.addView(bar, bl); root.addView(prog, pl); root.addView(web, wl)
            } else {
                root.addView(prog, pl); root.addView(web, wl); root.addView(bar, bl)
            }
        }

        val st = web.settings
        st.javaScriptEnabled = Prefs.bool("js", true)
        st.blockNetworkImage = !Prefs.bool("images", true)
        st.textZoom = Prefs.str("textzoom", "100").toIntOrNull() ?: 100
        val z = Prefs.bool("zoom", true)
        st.setSupportZoom(z)
        st.builtInZoomControls = z
        st.displayZoomControls = false
        st.cacheMode = when (Prefs.str("cache", "default")) {
            "prefer" -> WebSettings.LOAD_CACHE_ELSE_NETWORK
            "none" -> WebSettings.LOAD_NO_CACHE
            else -> WebSettings.LOAD_DEFAULT
        }
        val customUA = Prefs.str("ua", "").trim()
        st.userAgentString = when {
            customUA.isNotEmpty() -> customUA
            Prefs.bool("desktop", false) -> desktopUA
            else -> defaultUA
        }
        st.setSafeBrowsingEnabled(Prefs.bool("safe", true))
        if (Build.VERSION.SDK_INT >= 29) {
            st.forceDark = if (Prefs.bool("darkpages", false)) WebSettings.FORCE_DARK_ON else WebSettings.FORCE_DARK_OFF
        }

        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(Prefs.bool("cookies", true))
        cm.setAcceptThirdPartyCookies(web, Prefs.bool("cookies3", false))

        if (Prefs.bool("hidebars", false)) window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        if (Prefs.bool("awake", false)) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onResume() {
        super.onResume()
        applySettings()
        if (Prefs.clearNow) {
            Prefs.clearNow = false
            clearData()
        }
        if (Prefs.dirty) {
            Prefs.dirty = false
            web.reload()
        }
    }

    override fun onPause() {
        super.onPause()
        val u = web.url
        if (u != null && u.startsWith("http")) Prefs.set("last", u)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        intent?.data?.let { load(it.toString()) }
    }

    private fun showUrl(u: String) {
        addr.setText(if (Prefs.bool("fullurl", true)) u else (Uri.parse(u).host ?: u))
    }

    private fun go(input: String) {
        val q = input.trim()
        if (q.isEmpty()) return
        if (Regex("^(javascript|data|file|blob|content):", RegexOption.IGNORE_CASE).containsMatchIn(q)) {
            toast("Dirección no permitida")
            return
        }
        val url = when {
            Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(q) -> q
            !q.contains(' ') && Regex("^[^\\s/]+\\.[a-zA-Z]{2,}(:\\d+)?([/?#].*)?$").matches(q) -> "https://$q"
            else -> Prefs.searchUrl(q)
        }
        load(url)
    }

    private fun load(url: String) {
        var u = url
        if (httpsOn && u.startsWith("http://", true)) u = "https://" + u.substring(7)
        if (Prefs.bool("strip", true)) u = clean(u)
        if (Prefs.bool("dnt", true)) web.loadUrl(u, mapOf("DNT" to "1", "Sec-GPC" to "1"))
        else web.loadUrl(u)
    }

    private fun clean(u: String): String {
        val x = Uri.parse(u)
        if (x.isOpaque) return u
        val names = x.queryParameterNames
        if (names.none { trk.containsMatchIn(it) }) return u
        val b = x.buildUpon().clearQuery()
        names.filter { !trk.containsMatchIn(it) }.forEach { n ->
            x.getQueryParameters(n).forEach { b.appendQueryParameter(n, it) }
        }
        return b.build().toString()
    }

    private fun clearData() {
        web.clearCache(true)
        web.clearHistory()
        WebStorage.getInstance().deleteAllData()
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        toast("Datos borrados")
    }

    private fun hideKb() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(addr.windowToken, 0)
    }

    private fun menu(anchor: View) {
        val ads = Prefs.bool("ads", true)
        val desk = Prefs.bool("desktop", false)
        val m = PopupMenu(this, anchor)
        m.menu.add(0, 1, 0, "Buscador: ${Prefs.str("engine", "Google")}")
        m.menu.add(0, 2, 1, (if (ads) "✓ " else "") + "Bloquear anuncios ($blocked)")
        m.menu.add(0, 3, 2, (if (desk) "✓ " else "") + "Sitio de escritorio")
        m.menu.add(0, 4, 3, "Compartir enlace")
        m.menu.add(0, 5, 4, "Borrar datos de navegación")
        m.menu.add(0, 6, 5, "Ajustes")
        m.setOnMenuItemClickListener { i ->
            when (i.itemId) {
                1 -> {
                    val names = (Prefs.ENGINES.keys + "Personalizado").toTypedArray()
                    AlertDialog.Builder(this).setTitle("Buscador")
                        .setItems(names) { _, k ->
                            Prefs.set("engine", names[k])
                            toast(
                                if (names[k] == "Personalizado") "Pon su dirección en Ajustes"
                                else "Buscador: ${names[k]}"
                            )
                        }.show()
                }
                2 -> {
                    Prefs.set("ads", !ads)
                    applySettings()
                    web.reload()
                }
                3 -> {
                    Prefs.set("desktop", !desk)
                    applySettings()
                    web.reload()
                }
                4 -> {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, web.url ?: "")
                    }
                    startActivity(Intent.createChooser(send, "Compartir"))
                }
                5 -> clearData()
                6 -> startActivity(Intent(this, SettingsActivity::class.java))
            }
            true
        }
        m.show()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (isFinishing && Prefs.bool("clearexit", false)) clearData()
        web.destroy()
        super.onDestroy()
    }
}
