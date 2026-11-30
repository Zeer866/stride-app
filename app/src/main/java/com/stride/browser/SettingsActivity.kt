package com.stride.browser

import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {

    private var dark = false
    private lateinit var list: LinearLayout

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        Prefs.init(this)
        dark = Th.dark(this)
        window.statusBarColor = Th.bg(dark)
        window.navigationBarColor = Th.card(dark)
        window.decorView.systemUiVisibility =
            if (dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val scroll = ScrollView(this).apply { setBackgroundColor(Th.bg(dark)) }
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(40))
        }
        scroll.addView(list)
        setContentView(scroll)
        build()
    }

    private fun title(t: String) {
        list.addView(TextView(this).apply {
            text = t
            textSize = 26f
            setTextColor(Th.ink(dark))
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(4), dp(8), 0, dp(8))
        })
    }

    private fun header(t: String) {
        list.addView(TextView(this).apply {
            text = t.uppercase()
            textSize = 12f
            setTextColor(Th.accent())
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(4), dp(20), 0, dp(6))
        })
    }

    private fun row(title: String, desc: String?, right: View?, onClick: (() -> Unit)?) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(Th.card(dark))
                cornerRadius = dp(16).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(this).apply {
            text = title
            textSize = 16f
            setTextColor(Th.ink(dark))
        })
        if (desc != null) {
            col.addView(TextView(this).apply {
                text = desc
                textSize = 13f
                setTextColor(Th.mut(dark))
                setPadding(0, dp(2), dp(8), 0)
            })
        }
        r.addView(col)
        if (right != null) r.addView(right)
        if (onClick != null) r.setOnClickListener { onClick() }
        list.addView(r)
    }

    private fun sw(title: String, desc: String?, key: String, def: Boolean) {
        val s = Switch(this).apply {
            isChecked = Prefs.bool(key, def)
            thumbTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(Th.accent(), Color.parseColor("#9AA8C2"))
            )
            setOnCheckedChangeListener { _, c ->
                Prefs.set(key, c)
                Prefs.dirty = true
            }
        }
        row(title, desc, s) { s.toggle() }
    }

    private fun choice(title: String, key: String, def: String, opts: List<Pair<String, String>>) {
        val value = TextView(this).apply {
            textSize = 14f
            setTextColor(Th.accent())
        }
        fun label(): String {
            val cur = Prefs.str(key, def)
            return opts.firstOrNull { it.first == cur }?.second ?: cur
        }
        value.text = label()
        row(title, null, value) {
            val cur = opts.indexOfFirst { it.first == Prefs.str(key, def) }
            AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(opts.map { it.second }.toTypedArray(), cur) { d, i ->
                    Prefs.set(key, opts[i].first)
                    Prefs.dirty = true
                    value.text = label()
                    d.dismiss()
                }.show()
        }
    }

    private fun text(title: String, desc: String?, key: String, def: String, hint: String) {
        val value = TextView(this).apply {
            textSize = 13f
            setTextColor(Th.accent())
            maxWidth = dp(120)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        fun show() {
            val v = Prefs.str(key, def)
            value.text = if (v.isEmpty()) "—" else v
        }
        show()
        row(title, desc, value) {
            val et = EditText(this).apply {
                setText(Prefs.str(key, def))
                this.hint = hint
                setSingleLine()
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                setPadding(dp(20), dp(14), dp(20), dp(14))
            }
            AlertDialog.Builder(this)
                .setTitle(title)
                .setView(et)
                .setPositiveButton("Guardar") { _, _ ->
                    Prefs.set(key, et.text.toString().trim())
                    Prefs.dirty = true
                    show()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }
    }

    private fun build() {
        title("Ajustes")

        header("Búsqueda")
        choice("Buscador", "engine", "Google", listOf(
            "Google" to "Google", "Stride" to "Stride Search", "Bing" to "Bing",
            "DuckDuckGo" to "DuckDuckGo", "Brave" to "Brave", "Ecosia" to "Ecosia",
            "Startpage" to "Startpage", "Personalizado" to "Personalizado"
        ))
        text("Dirección de Stride Search", "Tu buscador propio", "strideurl", DEF_STRIDE,
            "https://usuario.github.io/stride-search/")
        text("Buscador personalizado", "Usa %s donde va la búsqueda", "custom", "",
            "https://ejemplo.com/buscar?q=%s")
        text("Página de inicio", "Vacío = la del buscador", "home", "", "https://...")
        sw("Restaurar la última página", "Al abrir Stride", "restore", false)

        header("Apariencia")
        choice("Tema", "theme", "system", listOf(
            "system" to "Sistema", "light" to "Claro", "dark" to "Oscuro"
        ))
        choice("Color", "accent", "#0A6CFF", listOf(
            "#0A6CFF" to "Azul", "#00A8FF" to "Celeste", "#6C5CE7" to "Violeta",
            "#00B894" to "Verde", "#F0508C" to "Rosa", "#FF8A00" to "Naranja"
        ))
        choice("Barra de navegación", "barpos", "bottom", listOf(
            "bottom" to "Abajo", "top" to "Arriba"
        ))
        choice("Tamaño del texto", "textzoom", "100", listOf(
            "80" to "Pequeño", "100" to "Normal", "120" to "Grande",
            "150" to "Muy grande", "200" to "Enorme"
        ))
        sw("Mostrar dirección completa", "Si lo apagas, solo muestra el sitio", "fullurl", true)
        sw("Pantalla completa", "Oculta la barra de estado", "hidebars", false)
        sw("Mantener pantalla encendida", null, "awake", false)
        sw("Modo oscuro en las páginas", "Fuerza el tema oscuro (Android 10 o más)", "darkpages", false)

        header("Navegación")
        sw("Sitio de escritorio", "Pide la versión de PC", "desktop", false)
        text("User-Agent personalizado", "Vacío = el normal", "ua", "", "Mozilla/5.0 ...")
        sw("JavaScript", "Si lo apagas, muchos sitios fallan", "js", true)
        sw("Cargar imágenes", "Apágalo para ahorrar datos", "images", true)
        sw("Permitir zoom con los dedos", null, "zoom", true)
        choice("Caché", "cache", "default", listOf(
            "default" to "Normal", "prefer" to "Preferir guardado (más rápido)", "none" to "Sin caché"
        ))

        header("Privacidad y seguridad")
        sw("Bloquear anuncios y rastreadores", null, "ads", true)
        text("Dominios bloqueados extra", "Separados por espacio", "block", "", "anuncios.ejemplo.com")
        sw("Forzar HTTPS", "Convierte http:// en https://", "https", true)
        sw("Limpiar rastreadores de enlaces", "utm_, fbclid, gclid…", "strip", true)
        sw("Enviar «No rastrear»", "Cabeceras DNT y GPC", "dnt", true)
        sw("Navegación segura de Google", "Avisa de sitios peligrosos", "safe", true)
        sw("Aceptar cookies", null, "cookies", true)
        sw("Cookies de terceros", "Suelen usarse para rastrear", "cookies3", false)
        sw("Borrar datos al salir", "Caché, cookies y almacenamiento", "clearexit", false)
        row("Borrar datos ahora", "Caché, cookies y almacenamiento", null) {
            Prefs.clearNow = true
            Prefs.dirty = true
            Toast.makeText(this, "Se borrarán al volver", Toast.LENGTH_SHORT).show()
        }

        header("Acerca de")
        row("Stride 1.1", "Navegador de código abierto (MIT)", null, null)
    }
}
