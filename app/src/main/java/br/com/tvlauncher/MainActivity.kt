package br.com.tvlauncher

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.LinearInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import kotlin.math.max
import kotlin.math.min

private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val REQ_IMG = 1
private const val REQ_ROLE = 2
private const val REQ_BG = 3
private val INK = 0xFF0B0B14.toInt()

class MainActivity : Activity() {
    private var u = 10f                        // 1% da largura da tela: tudo escala junto
    private val all = ArrayList<AppEntry>()    // todos os apps (inclusive ocultos)
    private val apps = ArrayList<AppEntry>()   // só os que aparecem na tela
    private var favSet: Set<String> = emptySet()
    private var sel = 0
    private var zone = 0                       // 0 = lista de apps, 1 = botões do destaque, 2 = menu do topo
    private var sub = 0
    private val ui = Handler(Looper.getMainLooper())

    private lateinit var backdrop: Backdrop
    private lateinit var rail: RecyclerView
    private lateinit var lm: RowLM
    private lateinit var tileAdapter: TileAdapter
    private lateinit var bannerImg: ImageView
    private lateinit var media: MediaLayer
    private lateinit var heroLabel: TextView
    private lateinit var heroName: TextView
    private lateinit var heroDesc: TextView
    private lateinit var titleApps: TextView
    private var moveMode = false
    private var reloadOnResume = false
    private lateinit var wifi: ImageView
    private lateinit var panel: FrameLayout
    private lateinit var panelBox: LinearLayout
    private val navItems = ArrayList<LinearLayout>()
    private val panelRows = ArrayList<LinearLayout>()
    private val panelActs = ArrayList<() -> Unit>()
    private var panelOpen = false
    private var panelSel = 0
    private var panelView = "menu"

    private val bannerZoom = ValueAnimator.ofFloat(1f, 1.07f).apply {
        duration = 14000
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = LinearInterpolator()
        addUpdateListener { val z = it.animatedValue as Float; bannerImg.scaleX = z; bannerImg.scaleY = z }
    }

    // ---------- montagem da tela ----------
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        u = resources.displayMetrics.widthPixels / 100f
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        favSet = emptySet()

        val root = FrameLayout(this)
        root.clipChildren = false
        backdrop = Backdrop(this)
        backdrop.animated = Repo.prefs(this).getBoolean("ambient", true)
        root.addView(backdrop, MATCH, MATCH)

        // banner grande (direita): foto ou vídeo, esmaecendo nas bordas (mesclado com o fundo)
        bannerImg = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        media = MediaLayer(this)
        val box = FadeFrame(this)
        box.addView(bannerImg, MATCH, MATCH)
        box.addView(media, MATCH, MATCH)
        root.put(box, 40f, 1.5f, (60f * u).toInt(), (41f * u).toInt())

        // marca (canto superior esquerdo)
        val brand = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
        brand.addView(tv("GS", 3.0f, true, INK, true))
        brand.addView(tv("LAUNCHER", 1.45f, false, 0xFF55556A.toInt()).apply { setPadding((0.5f * u).toInt(), 0, 0, (0.35f * u).toInt()) })
        root.put(brand, 2.8f, 1.7f)

        // menu do topo: Início, Configurações, Personalizar
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pill(0xCCFFFFFF.toInt(), 0x80FFFFFF.toInt(), 0.1f, 3f)
            setPadding((0.5f * u).toInt(), (0.4f * u).toInt(), (0.5f * u).toInt(), (0.4f * u).toInt())
        }
        listOf(R.drawable.ic_home to "Início", R.drawable.ic_settings to "Configurações", R.drawable.ic_brush to "Personalizar")
            .forEach { (ic, label) -> navItem(ic, label).also { navItems.add(it); nav.addView(it) } }
        navItem(R.drawable.ic_zap, "Ativar Home").also { navItems.add(it); nav.addView(it) }   // some quando o botão Home já está ligado
        root.addView(nav, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = (1.5f * u).toInt() })

        // wifi + data + hora (canto superior direito)
        val st = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pill(0xCCFFFFFF.toInt(), 0x80FFFFFF.toInt(), 0.1f, 3f)
            setPadding((1.6f * u).toInt(), (0.9f * u).toInt(), (1.8f * u).toInt(), (0.9f * u).toInt())
        }
        wifi = ImageView(this).apply { setImageResource(R.drawable.ic_wifi); setColorFilter(INK) }
        st.addView(wifi, LinearLayout.LayoutParams((2.1f * u).toInt(), (2.1f * u).toInt()).apply { rightMargin = (1f * u).toInt() })
        st.addView(clock("EEE d MMM  HH:mm", 1.6f))
        root.addView(st, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply {
            topMargin = (1.5f * u).toInt(); rightMargin = (1.8f * u).toInt()
        })

        // texto do destaque (esquerda)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heroLabel = tv("", 1.35f, true, 0xFF5B32A8.toInt()).apply { letterSpacing = 0.16f }
        heroName = tv("", 6.8f, true, INK, true).apply { maxLines = 1; setPadding(0, (0.6f * u).toInt(), 0, 0) }
        heroDesc = tv("", 1.85f, false, 0xFF1C1C2B.toInt()).apply {
            maxLines = 3
            setLineSpacing(0f, 1.18f)
            setPadding(0, (1.6f * u).toInt(), 0, 0)
        }
        col.addView(heroLabel)
        col.addView(heroName)
        col.addView(heroDesc)

        root.put(col, 3.1f, 9.6f, (37f * u).toInt(), WRAP)

        // lista de apps (embaixo)
        titleApps = tv("", 2.0f, true, INK)
        root.put(titleApps, 3.1f, 34.2f)
        lm = RowLM(this)
        tileAdapter = TileAdapter(apps, u, { favSet }) { it == sel && zone == 0 }
        rail = RecyclerView(this).apply {
            layoutManager = lm
            adapter = tileAdapter
            itemAnimator = null
            clipToPadding = false
            clipChildren = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isFocusable = false
            setHasFixedSize(true)
            setPadding((3.1f * u).toInt(), 0, (3.1f * u).toInt(), 0)
            elevation = 1.6f * u
        }
        root.put(rail, 0f, 36.4f, MATCH, (17f * u).toInt())

        // painel "Personalizar"
        panelBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pd = (2.2f * u).toInt()
            setPadding(pd, pd, pd, pd)
            background = GradientDrawable().apply {
                cornerRadius = 1.6f * u
                setColor(0xF2121A17.toInt())
                setStroke(max(1, (0.1f * u).toInt()), 0x33FFFFFF)
            }
        }
        panel = FrameLayout(this).apply { setBackgroundColor(0xB0000000.toInt()); visibility = View.GONE; elevation = 6f * u }
        panel.addView(panelBox, FrameLayout.LayoutParams((46f * u).toInt(), WRAP, Gravity.CENTER))
        root.addView(panel, MATCH, MATCH)

        setContentView(root)
        refreshFocus()
        updateHero()
        bannerZoom.start()
        load()
        if (!Repo.prefs(this).getBoolean("perms_done", false)) openPanel("perms")
    }

    private fun FrameLayout.put(v: View, x: Float, y: Float, w: Int = WRAP, h: Int = WRAP) {
        addView(v, FrameLayout.LayoutParams(w, h).apply { leftMargin = (x * u).toInt(); topMargin = (y * u).toInt() })
    }

    private fun pill(color: Int, stroke: Int, sw: Float, r: Float) = GradientDrawable().apply {
        cornerRadius = r * u
        setColor(color)
        if (stroke != 0) setStroke(max(1, (sw * u).toInt()), stroke)
    }

    private fun tv(t: String, size: Float, bold: Boolean, color: Int = Color.WHITE, black: Boolean = false) = TextView(this).apply {
        text = t
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * u)
        if (black) typeface = Typeface.create("sans-serif-black", Typeface.NORMAL) else if (bold) typeface = Typeface.DEFAULT_BOLD
        includeFontPadding = false
    }

    private fun clock(fmt: String, size: Float) = TextClock(this).apply {
        format12Hour = fmt
        format24Hour = fmt
        setTextColor(INK)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * u)
        typeface = Typeface.DEFAULT_BOLD
        includeFontPadding = false
    }

    private fun navItem(icon: Int, label: String): LinearLayout {
        val b = LinearLayout(this)
        b.orientation = LinearLayout.HORIZONTAL
        b.gravity = Gravity.CENTER
        b.setPadding((1.7f * u).toInt(), (0.85f * u).toInt(), (1.9f * u).toInt(), (0.85f * u).toInt())
        b.layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply { leftMargin = (0.15f * u).toInt(); rightMargin = (0.15f * u).toInt() }
        val iv = ImageView(this)
        iv.setImageResource(icon)
        iv.setColorFilter(INK)
        b.addView(iv, LinearLayout.LayoutParams((1.9f * u).toInt(), (1.9f * u).toInt()).apply { rightMargin = (0.8f * u).toInt() })
        b.addView(tv(label, 1.55f, true, INK))
        return b
    }

    // ---------- apps ----------
    private fun load() {
        Thread {
            val list = Repo.load(this)
            runOnUiThread { if (!isDestroyed) setApps(list) }
        }.start()
    }

    private fun setApps(list: List<AppEntry>) {
        val keep = apps.getOrNull(sel)?.pkg ?: Repo.prefs(this).getString("last", null)
        all.clear()
        all.addAll(list)
        rebuildVisible(keep)
    }

    /** Lista da tela = todos os apps menos os ocultos, com os favoritos na frente. */
    private fun rebuildVisible(keep: String?) {
        val hid = Repo.hidden(this)
        favSet = emptySet()
        apps.clear()
        apps.addAll(all.filter { it.pkg !in hid })
        tileAdapter.notifyDataSetChanged()
        sel = max(0, apps.indexOfFirst { it.pkg == keep })
        rail.post { lm.scrollToPositionWithOffset(max(0, sel - 3), 0); refreshRail() }
        updateHero()
    }

    private fun isMusic(p: String) = listOf("spotify", "music", "deezer", "tidal", "soundcloud", "radio").any { p.contains(it, true) }

    private fun updateHero() {
        val e = apps.getOrNull(sel)
        bannerImg.setImageBitmap(e?.banner)
        bannerImg.alpha = 0.35f
        bannerImg.animate().alpha(1f).setDuration(220).start()

        val name = e?.label ?: (if (all.isEmpty()) "Procurando apps…" else "Nenhum app na tela")
        heroName.text = name
        heroName.setTextSize(TypedValue.COMPLEX_UNIT_PX, (if (name.length > 16) 4.4f else if (name.length > 10) 5.6f else 6.8f) * u)
        if (e != null) {
            val lbl = Repo.label(this, e.pkg)
            heroLabel.text = (if (lbl.isNotEmpty()) lbl else if (isMusic(e.pkg)) "Música e podcasts" else if (e.tv) "Aplicativo de TV" else "Aplicativo").uppercase()
            val d = Repo.desc(this, e.pkg)
            heroDesc.text = if (d.isNotEmpty()) d else "Aperte OK para abrir ${e.label}. Em Personalizar você troca o ícone, o banner e esta descrição."
            backdrop.setAccent(e.accent)
            Repo.prefs(this).edit().putString("last", e.pkg).apply()
        } else {
            heroLabel.text = ""
            heroDesc.text = "Abra Personalizar > Apps ocultos para mostrar seus apps de novo."
        }
        val n = apps.size
        val sb = SpannableStringBuilder("Apps  $n " + (if (n == 1) "instalado" else "instalados"))
        sb.setSpan(AbsoluteSizeSpan((1.5f * u).toInt()), 4, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.setSpan(ForegroundColorSpan(0xFF55556A.toInt()), 4, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (moveMode) {
            val t = "Movendo $name     ← → mover     OK salvar"
            val sp = SpannableStringBuilder(t)
            sp.setSpan(ForegroundColorSpan(0xFF5B32A8.toInt()), 0, t.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            titleApps.text = sp
        } else titleApps.text = sb
        scheduleMedia()
    }

    private var mediaOn = false
    private val mediaRun = Runnable { applyMedia() }

    private fun scheduleMedia() {
        ui.removeCallbacks(mediaRun)
        ui.postDelayed(mediaRun, 280)
    }

    private fun applyMedia() {
        val e = apps.getOrNull(sel)
        val f = if (e != null) Repo.bg(this, e.pkg) else null
        mediaOn = f != null
        backdrop.hold = f != null && f.extension == "vid"     // vídeo tocando: fundo parado = app mais leve
        if (mediaOn) { if (bannerZoom.isRunning) bannerZoom.pause() } else if (bannerZoom.isPaused) bannerZoom.resume()
        media.show(f)
    }

    private fun refreshRail() {
        for (i in 0 until rail.childCount) {
            val v = rail.getChildAt(i) as? TileView ?: continue
            v.sel = rail.getChildAdapterPosition(v) == sel && zone == 0
            v.moving = moveMode && v.sel
        }
    }

    private fun select(i: Int) {
        if (apps.isEmpty()) return
        val n = i.coerceIn(0, apps.size - 1)
        if (n == sel) return
        val old = sel
        sel = n
        rail.smoothScrollToPosition(if (n > old) min(n + 1, apps.size - 1) else max(n - 1, 0))
        refreshRail()
        updateHero()
    }

    private fun scaleTo(v: View, on: Boolean) {
        val s = if (on) 1.07f else 1f
        v.animate().scaleX(s).scaleY(s).setDuration(140).start()
    }

    private fun refreshFocus() {
        val acc = apps.getOrNull(sel)?.accent ?: INK
        navItems.forEachIndexed { i, v ->
            val f = zone == 2 && sub == i
            v.background = when {
                f -> pill(Color.WHITE, acc, 0.3f, 3f)
                i == 0 -> pill(Color.WHITE, 0, 0f, 3f)
                else -> null
            }
            scaleTo(v, f)
        }
        refreshRail()
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()

    // ---------- controle remoto ----------
    private fun isOk(c: Int) = c == KeyEvent.KEYCODE_DPAD_CENTER || c == KeyEvent.KEYCODE_ENTER || c == KeyEvent.KEYCODE_NUMPAD_ENTER

    override fun onKeyDown(code: Int, ev: KeyEvent): Boolean {
        if (moveMode) {
            when {
                code == KeyEvent.KEYCODE_DPAD_LEFT -> moveBy(-1)
                code == KeyEvent.KEYCODE_DPAD_RIGHT -> moveBy(1)
                (isOk(code) && ev.repeatCount == 0) || code == KeyEvent.KEYCODE_BACK -> endMove()
            }
            return true
        }
        if (panelOpen) {
            when {
                code == KeyEvent.KEYCODE_DPAD_UP -> { panelSel = max(0, panelSel - 1); refreshPanel() }
                code == KeyEvent.KEYCODE_DPAD_DOWN -> { panelSel = min(panelActs.size - 1, panelSel + 1); refreshPanel() }
                isOk(code) && ev.repeatCount == 0 -> panelActs.getOrNull(panelSel)?.invoke()
                code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_MENU ->
                    if (code == KeyEvent.KEYCODE_BACK && panelView != "menu" && panelView != "perms") openPanel("menu") else closePanel()
            }
            return true
        }
        when {
            code == KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (zone == 0) select(sel - 1) else sub = max(0, sub - 1)
            }
            code == KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (zone == 0) select(sel + 1) else sub = min(navMax(), sub + 1)
            }
            code == KeyEvent.KEYCODE_DPAD_UP -> { if (zone == 0) { zone = 2; sub = 0 } }
            code == KeyEvent.KEYCODE_DPAD_DOWN -> { if (zone == 2) { zone = 0; sub = 0 } }
            isOk(code) -> { if (ev.repeatCount == 0) ev.startTracking() }
            code == KeyEvent.KEYCODE_MENU -> openPanel()
            code == KeyEvent.KEYCODE_BACK -> { }
            else -> return super.onKeyDown(code, ev)
        }
        refreshFocus()
        return true
    }

    override fun onKeyUp(code: Int, ev: KeyEvent): Boolean {
        if (isOk(code) && !panelOpen && ev.isTracking && !ev.isCanceled) {
            activate()
            return true
        }
        return super.onKeyUp(code, ev)
    }

    override fun onKeyLongPress(code: Int, ev: KeyEvent): Boolean {
        if (isOk(code) && !panelOpen && zone == 0) {
            openPanel()
            return true
        }
        return super.onKeyLongPress(code, ev)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { /* o launcher não fecha com Voltar */ }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)          // botão Home apertado de novo
        if (moveMode) endMove()
        if (panelOpen) closePanel()
        zone = 0
        sub = 0
        fixNav()
        refreshFocus()
        checkApps()
    }

    private fun launchApp(e: AppEntry?) {
        if (e == null) return
        try { startActivity(e.intent) } catch (x: Exception) { toast("Não foi possível abrir ${e.label}") }
    }

    private fun activate() {
        when (zone) {
            0 -> launchApp(apps.getOrNull(sel))
            else -> when (sub) {
                0 -> { zone = 0; sub = 0; select(0); refreshFocus() }
                1 -> try {
                    startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (x: Exception) { toast("Configurações indisponíveis") }
                3 -> openAccessibility()
                else -> openPanel()
            }
        }
    }

    private fun navMax(): Int = if (navItems.size > 3 && navItems[3].visibility == View.VISIBLE) 3 else 2

    /** Mostra o atalho "Ativar Home" no topo só enquanto o serviço do botão Home está desligado. */
    private fun fixNav() {
        if (navItems.size > 3) navItems[3].visibility = if (homeServiceOn()) View.GONE else View.VISIBLE
        if (sub > navMax()) sub = navMax()
    }

    /** Confere se algum app foi instalado/removido e atualiza a lista (cobre o que aconteceu com o launcher em segundo plano). */
    private fun checkApps() {
        val cur = all.map { it.pkg }.toSet()
        Thread {
            val now = try { Repo.pkgs(this) } catch (x: Exception) { return@Thread }
            if (now != cur) runOnUiThread { if (!isDestroyed) load() }
        }.start()
    }

    // ---------- painel Personalizar ----------
    private fun openPanel(view: String = "menu", keep: Int = 0) {
        panelView = view
        val e = apps.getOrNull(sel)
        val hid = Repo.hidden(this)
        panelBox.removeAllViews()
        panelRows.clear()
        panelActs.clear()
        val title = when (view) {
            "icon" -> "Imagem do ícone"
            "bg" -> "Banner (foto ou vídeo)"
            "hidden" -> "Apps ocultos"
            "perms" -> "Permissões do app"
            else -> "Personalizar"
        }
        panelBox.addView(tv(title, 2.4f, true))
        val sub = when {
            view == "hidden" -> "Escolha um app para ele voltar à tela"
            view == "perms" -> "Aperte OK em cada item para liberar. Ao voltar, o estado atualiza."
            e != null -> "App selecionado: ${e.label}"
            else -> "Nenhum app na tela"
        }
        panelBox.addView(tv(sub, 1.25f, false, 0xFFA9C4B6.toInt()).apply { setPadding(0, (0.5f * u).toInt(), 0, (0.8f * u).toInt()) })
        if (view == "bg") {
            panelBox.addView(tv("Foto ou vídeo sem limite de tamanho. O vídeo toca sem som, em loop, no banner grande.", 1.1f, false, 0xFFA9C4B6.toInt())
                .apply { setPadding(0, 0, 0, (0.6f * u).toInt()) })
        }

        fun row(t: String, a: () -> Unit) {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((1.4f * u).toInt(), (0.4f * u).toInt(), (1.4f * u).toInt(), (0.4f * u).toInt())
            }
            val iv = ImageView(this).apply { setImageResource(iconFor(t)); setColorFilter(0xFFB8CBC0.toInt()) }
            r.addView(iv, LinearLayout.LayoutParams((1.8f * u).toInt(), (1.8f * u).toInt()).apply { rightMargin = (1.2f * u).toInt() })
            r.addView(tv(t, 1.5f, false))
            panelBox.addView(r, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = (0.2f * u).toInt() })
            panelRows.add(r)
            panelActs.add(a)
        }

        when (view) {
            "icon" -> {
                row("Escolher arquivo") { pickFile(REQ_IMG) }
                row("Colar link (URL)") { askUrl(REQ_IMG) }
                if (e != null && e.custom) row("Remover imagem do ícone") { removeImg() }
                row("Voltar") { openPanel("menu") }
            }
            "bg" -> {
                row("Escolher foto ou vídeo (arquivo)") { pickFile(REQ_BG) }
                row("Colar link (URL) de foto ou vídeo") { askUrl(REQ_BG) }
                if (e != null && Repo.bg(this, e.pkg) != null) row("Remover banner personalizado") { clearBg() }
                row("Voltar") { openPanel("menu") }
            }
            "perms" -> {
                fun st(b: Boolean) = if (b) "   (ok)" else "   (falta)"
                val pmgr = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
                val bat = try { pmgr.isIgnoringBatteryOptimizations(packageName) } catch (x: Exception) { false }
                row("Exibir sobre outros apps" + st(Settings.canDrawOverlays(this))) { openOverlayPerm() }
                row("Acessibilidade (botão Home)" + st(homeServiceOn())) { openAccessibility() }
                row("Ativar Home automático (opcional, ADB)" + st(homeServiceOn())) { enableHomeNow() }
                row("Bateria sem restrição" + st(bat)) { askBattery() }
                row("Launcher padrão do sistema" + st(isDefaultHome())) {
                    if (!trySystemDefault()) toast("Este aparelho não deixa trocar o launcher. Use a Acessibilidade.")
                }
                row("Info do app (configurações restritas)") { openAppInfo() }
                row("Ver diagnóstico do serviço") { showDiag() }
                row("Concluir") { Repo.prefs(this).edit().putBoolean("perms_done", true).apply(); closePanel() }
            }
            "hidden" -> {
                val list = all.filter { it.pkg in hid }
                if (list.isEmpty()) row("Nenhum app oculto") { }
                for (a in list) row("Mostrar: ${a.label}") { unhide(a) }
                row("Voltar") { openPanel("menu") }
            }
            else -> {
                if (e != null) {
                    row("Imagem do ícone…") { openPanel("icon") }
                    row("Banner (foto ou vídeo)…") { openPanel("bg") }
                    row("Renomear app…") {
                        askText("Renomear ${e.orig}", "Deixe vazio para voltar ao nome original", if (e.label != e.orig) e.label else "") {
                            Repo.setName(this, e.pkg, it)
                            e.label = if (it.isEmpty()) e.orig else it
                            tileAdapter.notifyItemChanged(apps.indexOf(e))
                        }
                    }
                    row("Descrição do app…") { askText("Descrição de ${e.label}", "Ex.: O melhor app de música", Repo.desc(this, e.pkg)) { Repo.setDesc(this, e.pkg, it) } }
                    row("Texto pequeno acima do nome…") { askText("Texto de ${e.label}", "Ex.: MÚSICA E PODCASTS", Repo.label(this, e.pkg)) { Repo.setLabel(this, e.pkg, it) } }
                    row("Ocultar este app da tela") { hideApp() }
                    row("Desinstalar este app…") { askUninstall() }
                }
                row("Apps ocultos… (${all.count { it.pkg in hid }})") { openPanel("hidden") }
                if (e != null) {
                    row("Mover este app (você vê ele andando)…") { startMove() }
                }
                row("Fundo animado: " + (if (backdrop.animated) "ligado" else "desligado")) { toggleAnim() }
                row("Iniciar com a TV: " + (if (Repo.prefs(this).getBoolean("autostart", true)) "ligado" else "desligado")) { toggleAutostart() }
                row("Definir como launcher padrão") { setDefault() }
                row("Permissões do app…") { openPanel("perms") }
                row("Fechar") { closePanel() }
            }
        }

        panelSel = keep.coerceIn(0, panelActs.size - 1)
        panelOpen = true
        panel.visibility = View.VISIBLE
        refreshPanel()
    }

    private fun refreshPanel() {
        panelRows.forEachIndexed { i, r ->
            val on = i == panelSel
            val tc = if (on) Color.WHITE else 0xFFB8CBC0.toInt()
            (r.getChildAt(1) as TextView).setTextColor(tc)
            (r.getChildAt(0) as ImageView).setColorFilter(tc)
            r.background = if (on) GradientDrawable().apply {
                cornerRadius = 1f * u
                setColor(0x33FFFFFF)
                setStroke(max(1, (0.2f * u).toInt()), apps.getOrNull(sel)?.accent ?: Color.WHITE)
            } else null
        }
    }

    private fun closePanel() {
        if (panelOpen && panelView == "perms") Repo.prefs(this).edit().putBoolean("perms_done", true).apply()
        panelOpen = false
        panel.visibility = View.GONE
    }

    private fun toggleAnim() {
        backdrop.animated = !backdrop.animated
        Repo.prefs(this).edit().putBoolean("ambient", backdrop.animated).apply()
        openPanel("menu", panelSel)
    }

    private fun startMove() {
        closePanel()
        if (apps.getOrNull(sel) == null) return
        moveMode = true
        zone = 0
        sub = 0
        rail.itemAnimator = androidx.recyclerview.widget.DefaultItemAnimator().apply { moveDuration = 200 }
        refreshFocus()
        updateHero()
        toast("Use ← e → para mover. Aperte OK para salvar.")
    }

    private fun moveBy(d: Int) {
        val old = sel
        val j = old + d
        if (j < 0 || j >= apps.size) return
        java.util.Collections.swap(apps, old, j)
        sel = j
        tileAdapter.notifyItemMoved(old, j)
        rail.smoothScrollToPosition(if (d > 0) min(j + 1, apps.size - 1) else max(j - 1, 0))
        refreshRail()
        rail.post { refreshRail() }
    }

    private fun endMove() {
        if (!moveMode) return
        moveMode = false
        rail.itemAnimator = null
        val rest = all.filter { it !in apps }
        all.clear()
        all.addAll(apps)
        all.addAll(rest)
        Repo.saveOrder(this, all)
        refreshRail()
        updateHero()
        toast("Posição salva")
    }

    // ---------- ocultar / mostrar app ----------
    private fun hideApp() {
        closePanel()
        val e = apps.getOrNull(sel) ?: return
        val next = apps.getOrNull(sel + 1)?.pkg ?: apps.getOrNull(sel - 1)?.pkg
        Repo.setHidden(this, e.pkg, true)
        rebuildVisible(next)
        toast("${e.label} ocultado. Para mostrar: Personalizar > Apps ocultos")
    }

    private fun unhide(e: AppEntry) {
        Repo.setHidden(this, e.pkg, false)
        closePanel()
        rebuildVisible(e.pkg)
        toast("${e.label} voltou para a tela")
    }

    // ---------- textos (descrição e texto pequeno) ----------
    private fun askText(title: String, hint: String, current: String, save: (String) -> Unit) {
        closePanel()
        val et = EditText(this)
        et.hint = hint
        et.setText(current)
        et.setSingleLine()
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(title)
            .setView(et)
            .setPositiveButton("Salvar") { _, _ ->
                save(et.text.toString().trim())
                updateHero()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------- imagem do ícone e banner ----------
    private fun pickFile(req: Int) {
        closePanel()
        try {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            if (req == REQ_BG) {
                i.type = "*/*"
                i.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
            } else i.type = "image/*"
            startActivityForResult(i, req)
        } catch (x: Exception) {
            toast("Esta TV não tem seletor de arquivos. Use a opção \"colar link\".")
        }
    }

    private fun askUrl(req: Int) {
        closePanel()
        val et = EditText(this)
        et.hint = "https://..."
        et.setSingleLine()
        et.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(if (req == REQ_BG) "Link da foto ou vídeo do banner" else "Link da imagem do ícone")
            .setView(et)
            .setPositiveButton("Salvar") { _, _ ->
                val src = et.text.toString().trim()
                if (req == REQ_BG) applyBg(src) else applyImage(src)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (res == RESULT_OK && (req == REQ_IMG || req == REQ_BG)) {
            data?.data?.let { if (req == REQ_IMG) applyImage(it.toString()) else applyBg(it.toString()) }
        }
    }

    private fun applyImage(src: String) {
        val e = apps.getOrNull(sel) ?: return
        if (src.isEmpty()) return
        toast("Carregando imagem…")
        Thread {
            val ok = Repo.saveCustom(this, e.pkg, src)
            if (ok) Repo.build(this, e)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (ok) {
                    tileAdapter.notifyItemChanged(apps.indexOf(e))
                    updateHero()
                    toast("Imagem aplicada")
                } else toast("Não consegui usar essa imagem")
            }
        }.start()
    }

    private fun removeImg() {
        closePanel()
        val e = apps.getOrNull(sel) ?: return
        Repo.customFile(this, e.pkg).delete()
        Thread {
            Repo.build(this, e)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                tileAdapter.notifyItemChanged(apps.indexOf(e))
                updateHero()
            }
        }.start()
    }

    private fun applyBg(src: String) {
        val e = apps.getOrNull(sel) ?: return
        if (src.isEmpty()) return
        toast("Salvando banner… vídeo grande pode demorar")
        Thread {
            val ok = Repo.saveBg(this, e.pkg, src)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (ok) { toast("Banner aplicado"); scheduleMedia() } else toast("Não consegui usar esse arquivo ou link")
            }
        }.start()
    }

    private fun clearBg() {
        closePanel()
        val e = apps.getOrNull(sel) ?: return
        Repo.removeBg(this, e.pkg)
        scheduleMedia()
        toast("Banner removido")
    }

    // ---------- iniciar com a TV e desinstalar ----------
    private fun toggleAutostart() {
        val on = !Repo.prefs(this).getBoolean("autostart", true)
        Repo.prefs(this).edit().putBoolean("autostart", on).apply()
        toast(if (on) "O GS Launcher vai abrir sozinho ao ligar a TV" else "O GS Launcher não abre mais sozinho ao ligar a TV")
        openPanel("menu", panelSel)
    }

    private fun askUninstall() {
        closePanel()
        val e = apps.getOrNull(sel) ?: return
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Desinstalar ${e.orig}?")
            .setMessage("O app será removido da TV. Apps do sistema não podem ser desinstalados.")
            .setPositiveButton("Desinstalar") { _, _ ->
                try {
                    reloadOnResume = true
                    startActivity(Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:${e.pkg}")))
                } catch (x: Exception) {
                    reloadOnResume = false
                    toast("Não foi possível desinstalar ${e.label}")
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    /** Escolhe o ícone de cada função do menu Personalizar. */
    private fun iconFor(t: String): Int = when {
        t.startsWith("Escolher") -> R.drawable.ic_folder
        t.startsWith("Colar") -> R.drawable.ic_link
        t.startsWith("Remover") -> R.drawable.ic_close
        t.startsWith("Voltar") -> R.drawable.ic_back
        t.startsWith("Imagem") -> R.drawable.ic_image
        t.startsWith("Banner") -> R.drawable.ic_film
        t.startsWith("Renomear") -> R.drawable.ic_edit
        t.startsWith("Descrição") -> R.drawable.ic_text
        t.startsWith("Texto") -> R.drawable.ic_type
        t.startsWith("Ocultar") || t.startsWith("Nenhum") -> R.drawable.ic_eye_off
        t.startsWith("Apps ocultos") || t.startsWith("Mostrar") -> R.drawable.ic_eye
        t.startsWith("Desinstalar") -> R.drawable.ic_trash
        t.startsWith("Mover") -> R.drawable.ic_move
        t.startsWith("Fundo") -> R.drawable.ic_zap
        t.startsWith("Iniciar") -> R.drawable.ic_power
        t.startsWith("Definir") || t.startsWith("Launcher") -> R.drawable.ic_home
        t.startsWith("Permissões") -> R.drawable.ic_shield
        t.startsWith("Exibir") -> R.drawable.ic_layers
        t.startsWith("Acessibilidade") -> R.drawable.ic_accessibility
        t.startsWith("Bateria") -> R.drawable.ic_battery
        t.startsWith("Info") -> R.drawable.ic_info
        t.startsWith("Ver diagn") -> R.drawable.ic_activity
        t.startsWith("Ativar") || t.startsWith("Concluir") -> R.drawable.ic_check
        t.startsWith("Fechar") -> R.drawable.ic_close
        else -> R.drawable.ic_info
    }

    // ---------- permissões ----------
    private fun openOverlayPerm() {
        try { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName"))) }
        catch (x: Exception) { toast("Esta TV não tem essa tela. Tudo bem, ela é opcional.") }
    }

    /** Só ativa: se já está ligado, não abre a Acessibilidade (onde um toque desligaria sem querer). */
    private fun openAccessibility() {
        if (homeServiceOn()) { toast("O botão Home já está ativado"); return }
        if (Access.enable(this)) { toast("Botão Home ativado"); openPanel("perms", panelSel); return }
        try {   // abre direto a página do serviço (Android 12+), se a TV tiver essa tela
            val i = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            i.putExtra("android.intent.extra.COMPONENT_NAME", ComponentName(this, HomeKeyService::class.java).flattenToString())
            startActivity(i)
            return
        } catch (x: Exception) { }
        try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); toast("Escolha \"GS Launcher (botão Home)\" e ligue") }
        catch (x: Exception) { toast("Abra Configurações > Acessibilidade e ative o GS Launcher") }
    }

    private fun enableHomeNow() {
        if (homeServiceOn()) { toast("O botão Home já está ativado"); return }
        if (Access.enable(this)) { toast("Botão Home ativado"); openPanel("perms", panelSel); return }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Ativar o botão Home sem mexer na Acessibilidade")
            .setMessage(
                "Uma única vez, no computador com a TV conectada por ADB:\n\n" +
                "adb shell pm grant br.com.tvlauncher android.permission.WRITE_SECURE_SETTINGS\n\n" +
                "Depois disso o GS Launcher liga o botão Home sozinho e religa se ele for desligado " +
                "(ao abrir o app, ao ligar a TV e depois de atualizar)."
            )
            .setPositiveButton("Entendi", null)
            .show()
    }

    private fun askBattery() {
        try { startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:$packageName"))) }
        catch (x: Exception) {
            try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            catch (y: Exception) { toast("Esta TV não tem essa tela. Tudo bem, ela é opcional.") }
        }
    }

    private fun openAppInfo() {
        try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName"))) }
        catch (x: Exception) { toast("Abra Configurações > Apps > GS Launcher") }
    }

    private fun isDefaultHome(): Boolean = try {
        val ri = packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
        ri?.activityInfo?.packageName == packageName
    } catch (x: Exception) { false }

    private fun fmtTime(ms: Long): String =
        if (ms > 0L) java.text.SimpleDateFormat("dd/MM HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date(ms)) else "nunca"

    private fun showDiag() {
        val t = Repo.prefs(this).getLong("svc_connected", 0L)
        val crashFile = java.io.File(filesDir, "crash.txt")
        val crash = try { if (crashFile.exists()) crashFile.readText().take(900) else null } catch (x: Exception) { null }
        val msg = "Serviço ligado nas configurações: " + (if (homeServiceOn()) "sim" else "não") + "\n" +
            "Já conectou alguma vez: " + (if (t > 0L) "sim" else "nunca") + "\n" +
            "Última desconexão: " + fmtTime(Repo.prefs(this).getLong("svc_unbind", 0L)) + "\n" +
            "Home segurado (acesso rápido) usado em: " + fmtTime(Repo.prefs(this).getLong("home_long_at", 0L)) + "\n" +
            "Serviços ligados no sistema: " + (Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "nenhum") + "\n" +
            "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + "), " + Build.MANUFACTURER + " " + Build.MODEL + "\n\n" +
            "Último erro do app:\n" + (crash ?: "nenhum")
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Diagnóstico do serviço")
            .setMessage(msg)
            .setPositiveButton("Fechar", null)
            .setNeutralButton("Apagar erro") { _, _ -> try { crashFile.delete() } catch (x: Exception) { } }
            .show()
    }

    // ---------- launcher padrão ----------
    private fun isInstalled(pkg: String) = try { packageManager.getPackageInfo(pkg, 0); true } catch (x: Exception) { false }

    /** O serviço de acessibilidade que captura o botão Home está ligado? */
    private fun homeServiceOn(): Boolean {
        val raw = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val mine = ComponentName(this, HomeKeyService::class.java)
        return raw.split(':').any { ComponentName.unflattenFromString(it) == mine }
    }

    /** Android TV comum: pede ao sistema para trocar o launcher padrão. Devolve true se abriu algum pedido. */
    private fun trySystemDefault(): Boolean {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                val rm = getSystemService(RoleManager::class.java)
                if (rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    if (rm.isRoleHeld(RoleManager.ROLE_HOME)) { toast("Este já é o launcher padrão"); return true }
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQ_ROLE)
                    return true
                }
            } catch (x: Exception) { /* tenta o próximo método */ }
        }
        return try { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)); true } catch (x: Exception) { false }
    }

    private fun setDefault() {
        closePanel()
        // Google TV / Chromecast: o sistema não deixa trocar o launcher, então o Home é capturado pelo serviço de acessibilidade
        val googleTv = isInstalled("com.google.android.apps.tv.launcherx")
        if (!googleTv && trySystemDefault()) return
        if (homeServiceOn()) { toast("Tudo certo: o botão Home abre o GS Launcher"); return }
        val pr = Repo.prefs(this)
        val diag = if (pr.getLong("svc_connected", 0L) > 0L)
            "Diagnóstico: o serviço já conectou antes, mas foi desligado."
        else
            "Diagnóstico: o serviço nunca conectou (o sistema está bloqueando ou recusando)."
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Ativar o GS Launcher no botão Home")
            .setMessage(
                "Para o GS Launcher ficar por cima do Google TV, ative o serviço de acessibilidade:\n\n" +
                "1. Toque em \"Abrir acessibilidade\".\n" +
                "2. Escolha \"GS Launcher (botão Home)\".\n" +
                "3. Ligue e confirme.\n\n" +
                "Se ele desligar sozinho: toque em \"Info do app\", abra o menu (três pontinhos) e escolha " +
                "\"Permitir configurações restritas\". Depois tente ligar de novo.\n\n" + diag
            )
            .setPositiveButton("Abrir acessibilidade") { _, _ ->
                try { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                catch (x: Exception) { toast("Abra Configurações > Acessibilidade e ative o GS Launcher") }
            }
            .setNeutralButton("Info do app") { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
                } catch (x: Exception) { toast("Abra Configurações > Apps > GS Launcher") }
            }
            .setNegativeButton("Agora não", null)
            .show()
    }

    // ---------- wifi e ciclo de vida ----------
    private val netCb = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { runOnUiThread { refreshNet() } }
        override fun onLost(network: Network) { runOnUiThread { refreshNet() } }
        override fun onCapabilitiesChanged(network: Network, c: NetworkCapabilities) { runOnUiThread { refreshNet() } }
    }

    private fun refreshNet() {
        if (isDestroyed) return
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val ok = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        wifi.alpha = if (ok) 1f else 0.3f
    }

    private val reloadRun = Runnable { load() }
    private val pkgRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            ui.removeCallbacks(reloadRun)
            ui.postDelayed(reloadRun, 1500)
        }
    }

    override fun onStart() {
        super.onStart()
        try {
            getSystemService(ConnectivityManager::class.java).registerNetworkCallback(NetworkRequest.Builder().build(), netCb)
        } catch (x: Exception) { }
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(this, pkgRx, f, ContextCompat.RECEIVER_EXPORTED)
        refreshNet()
    }

    override fun onStop() {
        super.onStop()
        try { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(netCb) } catch (x: Exception) { }
        try { unregisterReceiver(pkgRx) } catch (x: Exception) { }
    }

    override fun onResume() {
        super.onResume()
        GsState.front = true
        backdrop.running = true
        try { if (!homeServiceOn()) Access.enable(this) } catch (x: Exception) { }   // religa o botão Home se o sistema desligou
        if (reloadOnResume) { reloadOnResume = false; ui.postDelayed({ load() }, 800) }
        if (panelOpen && panelView == "perms") openPanel("perms", panelSel)
        fixNav()
        refreshFocus()
        for (d in longArrayOf(300, 2500, 6000)) ui.postDelayed({ if (!isDestroyed) checkApps() }, d)   // app novo ou removido enquanto você estava fora
        media.resume()
        if (!mediaOn && bannerZoom.isPaused) bannerZoom.resume()
    }

    override fun onPause() {
        super.onPause()
        GsState.front = false
        backdrop.running = false
        media.pause()
        if (bannerZoom.isRunning) bannerZoom.pause()
    }
}
