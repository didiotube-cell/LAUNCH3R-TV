package br.com.tvlauncher

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat

/**
 * Captura o botão Home do controle e abre o GS Launcher.
 * No Google TV o sistema não deixa trocar o launcher padrão; este serviço resolve isso.
 *
 * Também assume a tela ao LIGAR a TV: no boot, ao acordar do modo de espera e ao sair do protetor de tela,
 * ele abre o GS Launcher por cima do Google TV (se "Iniciar com a TV" estiver ligado em Personalizar).
 */
class HomeKeyService : AccessibilityService() {
    private val h = Handler(Looper.getMainLooper())
    private val hOverlay = Handler(Looper.getMainLooper())
    private val hKey = Handler(Looper.getMainLooper())
    private var longFired = false
    private var rx: BroadcastReceiver? = null
    private var overlay: View? = null
    private var lastGo = 0L
    private var lastKey = 0L
    private var takeoverUntil = 0L
    private val googleHomes = setOf(
        "com.google.android.apps.tv.launcherx",
        "com.google.android.tvlauncher",
        "com.google.android.leanbacklauncher"
    )

    private fun auto() = Repo.prefs(this).getBoolean("autostart", true)

    override fun onServiceConnected() {
        super.onServiceConnected()
        try {
            val info = serviceInfo ?: AccessibilityServiceInfo()
            info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            info.flags = info.flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
            info.notificationTimeout = 100
            serviceInfo = info
        } catch (x: Exception) { /* a configuração do XML continua valendo */ }
        try {
            Repo.prefs(this).edit()
                .putLong("svc_connected", System.currentTimeMillis())
                .putBoolean("svc_on", true)
                .apply()
        } catch (x: Exception) { }
        try {
            val r = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) { takeover() }
            }
            rx = r
            val f = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_DREAMING_STOPPED)
            }
            ContextCompat.registerReceiver(this, r, f, ContextCompat.RECEIVER_EXPORTED)
        } catch (x: Exception) { }
        // serviço iniciou logo depois de ligar a TV (boot): assume a tela também
        if (SystemClock.elapsedRealtime() < 240_000L) takeover()
    }

    /** Por ~20 segundos, troca a tela do Google TV pelo GS Launcher (várias tentativas, pois o Google TV demora a aparecer). */
    private fun takeover() {
        if (!auto()) return
        val start = SystemClock.uptimeMillis()
        takeoverUntil = start + 20_000L
        h.removeCallbacksAndMessages(null)
        for (d in longArrayOf(400, 1500, 3000, 5000, 8000, 12000)) {
            h.postDelayed({
                // não atrapalha se o GS Launcher já está na frente ou se você já apertou algum botão
                if (auto() && !GsState.front && lastKey <= start + 1500) goHome()
            }, d)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
            val pkg = event.packageName?.toString() ?: return
            if (pkg in googleHomes && SystemClock.uptimeMillis() < takeoverUntil && !GsState.front && auto()) goHome()
        } catch (x: Exception) { }
    }

    override fun onInterrupt() {
        try { Repo.prefs(this).edit().putLong("svc_interrupt", System.currentTimeMillis()).apply() } catch (x: Exception) { }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        try { Repo.prefs(this).edit().putBoolean("svc_on", false).putLong("svc_unbind", System.currentTimeMillis()).apply() } catch (x: Exception) { }
        try { rx?.let { unregisterReceiver(it) } } catch (x: Exception) { }
        rx = null
        h.removeCallbacksAndMessages(null)
        return super.onUnbind(intent)
    }

    /**
     * Abre o GS Launcher mesmo "em segundo plano": o serviço de acessibilidade cria uma janelinha invisível,
     * o que dá ao app permissão do Android para abrir telas.
     */
    private fun goHome() {
        val now = SystemClock.uptimeMillis()
        if (now - lastGo < 800) return
        lastGo = now
        try {
            if (overlay == null) {
                val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
                val v = View(this)
                val lp = WindowManager.LayoutParams(
                    1, 1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT
                )
                wm.addView(v, lp)
                overlay = v
                hOverlay.postDelayed({
                    try { overlay?.let { wm.removeView(it) } } catch (x: Exception) { }
                    overlay = null
                }, 2500)
            }
        } catch (x: Exception) { }
        try {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        } catch (x: Exception) { }
    }

    /** Segurar o Home: abre o painel de acesso rápido do Google TV (Wi-Fi, Bluetooth, som...). */
    private val longRun = Runnable {
        longFired = true
        try { Repo.prefs(this).edit().putLong("home_long_at", System.currentTimeMillis()).apply() } catch (x: Exception) { }
        val ok = try { performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) } catch (x: Exception) { false }
        if (!ok) {
            try { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (x: Exception) { }
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        // o botão que acorda a TV (Power) não conta como "você já está usando"
        if (event.keyCode != KeyEvent.KEYCODE_POWER && event.keyCode != KeyEvent.KEYCODE_TV_POWER &&
            event.keyCode != KeyEvent.KEYCODE_WAKEUP && event.keyCode != KeyEvent.KEYCODE_SLEEP) lastKey = SystemClock.uptimeMillis()
        try {
            if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0) {
                    longFired = false
                    hKey.removeCallbacks(longRun)
                    hKey.postDelayed(longRun, 650)          // segurou: acesso rápido
                }
            } else if (event.action == KeyEvent.ACTION_UP) {
                hKey.removeCallbacks(longRun)
                if (!longFired) {                           // toque curto: abre o GS Launcher
                    startActivity(
                        Intent(this, MainActivity::class.java).addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        )
                    )
                }
                longFired = false
            }
            return true   // consome o Home (descer e subir)
        } catch (x: Exception) {
            return false  // se algo falhar, o Home normal do sistema continua funcionando
        }
    }
}
