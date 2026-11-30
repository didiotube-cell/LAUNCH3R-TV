package br.com.tvlauncher

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import android.graphics.Shader
import android.graphics.LinearGradient
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSmoothScroller
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Ícone quadrado do app + nome embaixo. O selecionado pulsa. */
class TileView(c: Context) : View(c) {
    private val u = resources.displayMetrics.widthPixels / 100f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rf = RectF()
    private val m = Matrix()
    private val star = Path()
    private var sh: BitmapShader? = null
    private var pulse = 0f
    private var pa: ValueAnimator? = null

    var label = ""
        set(v) { field = v; invalidate() }
    var accent = Color.WHITE
        set(v) { field = v; invalidate() }
    var fav = false
        set(v) { field = v; invalidate() }
    var bmp: Bitmap? = null
        set(v) {
            field = v
            sh = v?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
            invalidate()
        }
    var moving: Boolean = false
        set(x) { if (field != x) { field = x; invalidate() } }
    var sel: Boolean = false
        set(v) {
            if (field != v) {
                field = v
                if (v) startPulse() else stopPulse()
                invalidate()
            }
        }

    private fun startPulse() {
        if (pa != null || !isAttachedToWindow) return
        pa = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 850
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { pulse = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    private fun stopPulse() { pa?.cancel(); pa = null; pulse = 0f }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (sel) startPulse() }
    override fun onDetachedFromWindow() { stopPulse(); super.onDetachedFromWindow() }

    private fun drawStar(cv: Canvas, cx: Float, cy: Float, r: Float) {
        star.reset()
        for (i in 0 until 10) {
            val a = Math.PI / 5 * i - Math.PI / 2
            val rr = if (i % 2 == 0) r else r * 0.45f
            val x = cx + (rr * Math.cos(a)).toFloat()
            val y = cy + (rr * Math.sin(a)).toFloat()
            if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        p.style = Paint.Style.FILL
        p.color = 0xFFFFB300.toInt()
        cv.drawPath(star, p)
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val s = 9.4f * u
        val top = 2.2f * u
        rf.set((w - s) / 2f, top, (w + s) / 2f, top + s)
        val r = s * 0.22f
        cv.save()
        val z = if (sel) 1.04f + 0.025f * pulse else 1f
        cv.scale(z, z, rf.centerX(), rf.centerY())

        p.style = Paint.Style.FILL
        p.shader = null
        p.color = if (sel) 0x44000000 else 0x24000000
        cv.drawRoundRect(rf.left, rf.top + 0.5f * u, rf.right, rf.bottom + 0.5f * u, r, r, p)
        p.color = 0xFFF7F7FB.toInt()
        cv.drawRoundRect(rf, r, r, p)

        val b = bmp
        val sd = sh
        if (b != null && sd != null) {
            val k = max(s / b.width, s / b.height)
            m.setScale(k, k)
            m.postTranslate(rf.centerX() - b.width * k / 2f, rf.centerY() - b.height * k / 2f)
            sd.setLocalMatrix(m)
            p.shader = sd
            cv.drawRoundRect(rf, r, r, p)
            p.shader = null
        }

        p.style = Paint.Style.STROKE
        if (sel) {
            // brilho pulsando na cor do ícone (fica dentro da área do item: nunca é cortado)
            val gap = 0.22f * u
            for (i in 3 downTo 1) {
                val gg = gap + i * 0.3f * u
                p.strokeWidth = 0.45f * u
                p.color = ColorUtils.setAlphaComponent(accent, ((105 / i) * (0.45f + 0.55f * pulse)).toInt().coerceIn(0, 255))
                cv.drawRoundRect(rf.left - gg, rf.top - gg, rf.right + gg, rf.bottom + gg, r + gg, r + gg, p)
            }
            p.strokeWidth = 0.5f * u
            p.color = ColorUtils.setAlphaComponent(accent, (170 + 85 * pulse).toInt().coerceIn(0, 255))
            cv.drawRoundRect(rf.left - gap, rf.top - gap, rf.right + gap, rf.bottom + gap, r + gap, r + gap, p)
            p.strokeWidth = 0.22f * u
            p.color = Color.WHITE
            cv.drawRoundRect(rf, r, r, p)
        } else {
            p.strokeWidth = 0.12f * u
            p.color = 0x22000000
            cv.drawRoundRect(rf, r, r, p)
        }
        if (fav) {
            p.style = Paint.Style.FILL
            p.color = 0xE6FFFFFF.toInt()
            cv.drawCircle(rf.right - 1.1f * u, rf.top + 1.1f * u, 0.95f * u, p)
            drawStar(cv, rf.right - 1.1f * u, rf.top + 1.1f * u, 0.72f * u)
        }
        if (moving) {
            val cy = rf.centerY()
            val t = 0.8f * u
            p.style = Paint.Style.FILL
            p.shader = null
            p.color = ColorUtils.setAlphaComponent(accent, (170 + 85 * pulse).toInt().coerceIn(0, 255))
            star.reset()
            star.moveTo(rf.left - 0.5f * u, cy - t); star.lineTo(rf.left - 0.5f * u, cy + t); star.lineTo(rf.left - 0.5f * u - t * 1.2f, cy); star.close()
            cv.drawPath(star, p)
            star.reset()
            star.moveTo(rf.right + 0.5f * u, cy - t); star.lineTo(rf.right + 0.5f * u, cy + t); star.lineTo(rf.right + 0.5f * u + t * 1.2f, cy); star.close()
            cv.drawPath(star, p)
        }
        cv.restore()

        // nome embaixo: fonte forte (Roboto Black); no selecionado, na cor do ícone com brilho
        tp.typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        tp.textSize = 1.55f * u
        tp.letterSpacing = 0.02f
        if (sel) {
            tp.color = ColorUtils.blendARGB(accent, Color.BLACK, 0.25f)
            tp.setShadowLayer(0.55f * u, 0f, 0f, ColorUtils.setAlphaComponent(accent, 150))
        } else {
            tp.color = 0xFF1B1B2B.toInt()
            tp.clearShadowLayer()
        }
        val n = tp.breakText(label, true, w * 0.98f, null)
        val txt = if (n < label.length) label.substring(0, max(1, n - 1)) + "…" else label
        cv.drawText(txt, w / 2f, top + s + 3.0f * u, tp)
    }
}

class TileAdapter(
    private val list: List<AppEntry>,
    private val u: Float,
    private val favs: () -> Set<String>,
    private val isSel: (Int) -> Boolean
) : RecyclerView.Adapter<TileAdapter.VH>() {
    class VH(val v: TileView) : RecyclerView.ViewHolder(v)

    override fun onCreateViewHolder(p: ViewGroup, t: Int): VH {
        val v = TileView(p.context)
        v.layoutParams = RecyclerView.LayoutParams((13.0f * u).toInt(), (15.6f * u).toInt())
        return VH(v)
    }

    override fun getItemCount() = list.size

    override fun onBindViewHolder(h: VH, i: Int) {
        val e = list[i]
        h.v.bmp = e.bmp
        h.v.label = e.label
        h.v.accent = e.accent
        h.v.fav = e.pkg in favs()
        h.v.sel = isSel(i)
    }
}

/** Lista horizontal de apps; rola mais rápido que o padrão. */
class RowLM(c: Context) : LinearLayoutManager(c, RecyclerView.HORIZONTAL, false) {
    override fun smoothScrollToPosition(recyclerView: RecyclerView, state: RecyclerView.State?, position: Int) {
        val s = object : LinearSmoothScroller(recyclerView.context) {
            override fun calculateSpeedPerPixel(displayMetrics: DisplayMetrics): Float = 14f / displayMetrics.densityDpi
        }
        s.targetPosition = position
        startSmoothScroll(s)
    }
}

/** Fundo claro em degradê (lilás > claro > cor do app) com manchas se movendo devagar. */
class Backdrop(c: Context) : View(c) {
    private val u = resources.displayMetrics.widthPixels / 100f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val hsv = FloatArray(3)
    private var cur = 0xFF1ED760.toInt()
    private var anim: ValueAnimator? = null
    var animated = true
        set(v) { field = v; invalidate() }
    var hold = false                 // congela o fundo enquanto um vídeo toca (mais fluidez)
        set(v) { field = v; invalidate() }
    private var lastT = 0f
    var running = true
        set(v) { field = v; if (v) invalidate() }

    fun setAccent(c: Int) {
        if (c == cur) return
        anim?.cancel()
        anim = ValueAnimator.ofObject(ArgbEvaluator(), cur, c).apply {
            duration = 600
            addUpdateListener { cur = it.animatedValue as Int; invalidate() }
            start()
        }
    }

    private fun col(dh: Float, s: Float, v: Float): Int {
        Color.colorToHSV(cur, hsv)
        val h = if (hsv[1] < 0.2f) 210f else hsv[0]
        return Color.HSVToColor(floatArrayOf((h + dh) % 360f, s, v))
    }

    private fun blob(cv: Canvas, x: Float, y: Float, r: Float, color: Int, a: Int) {
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(x, y, r, ColorUtils.setAlphaComponent(color, a), ColorUtils.setAlphaComponent(color, 0), Shader.TileMode.CLAMP)
        cv.drawCircle(x, y, r, p)
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val t = if (animated && !hold) SystemClock.uptimeMillis().toFloat() else lastT
        lastT = t
        val left = col(140f, 0.26f, 1f)
        val mid = col(70f, 0.10f, 1f)
        val right = col(0f, 0.58f, 0.96f)

        p.style = Paint.Style.FILL
        p.shader = LinearGradient(0f, h * 0.15f, w, h * 0.85f, intArrayOf(left, left, mid, right), floatArrayOf(0f, 0.2f, 0.58f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)

        blob(cv, 82f * u + sin(t * 0.00031f) * 5f * u, 14f * u + cos(t * 0.00023f) * 4f * u, 36f * u, right, 170)
        blob(cv, 12f * u + cos(t * 0.00027f) * 4f * u, 50f * u + sin(t * 0.0002f) * 3f * u, 30f * u, left, 150)
        blob(cv, 48f * u + sin(t * 0.00019f) * 7f * u, 62f * u, 26f * u, col(60f, 0.45f, 1f), 140)

        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 0.12f * u
        p.color = 0x99FFFFFF.toInt()
        path.reset()
        path.moveTo(0f, 24f * u + sin(t * 0.0004f) * 1.2f * u)
        path.cubicTo(20f * u, 17f * u, 34f * u, 29f * u, 52f * u, 21f * u)
        cv.drawPath(path, p)
        path.reset()
        path.moveTo(40f * u, 56f * u)
        path.cubicTo(62f * u, 44f * u, 82f * u, 50f * u, 100f * u, 36f * u + cos(t * 0.0003f) * 1.5f * u)
        cv.drawPath(path, p)

        if (running && animated && !hold) postInvalidateDelayed(40)
    }
}

/** Fundo por app: foto (com zoom lento) ou vídeo em loop, sem limite de tamanho. */
class MediaLayer(c: Context) : FrameLayout(c) {
    private val img = ImageView(c).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    private val tex = TextureView(c)
    private var mp: MediaPlayer? = null
    private var surf: Surface? = null
    private var key = ""
    private var pending: File? = null
    private val zoom = ValueAnimator.ofFloat(1f, 1.09f).apply {
        duration = 16000
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = LinearInterpolator()
        addUpdateListener { val z = it.animatedValue as Float; scaleX = z; scaleY = z }
    }

    init {
        visibility = View.GONE
        addView(img, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addView(tex, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        tex.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) { pending?.let { play(it) } }
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { stop(); return true }
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
    }

    fun show(f: File?) {
        val k = if (f == null) "" else f.path + f.lastModified()
        if (k == key) return
        key = k
        stop()
        img.setImageBitmap(null)
        if (f == null) {
            pending = null
            zoom.cancel()
            animate().alpha(0f).setDuration(300).withEndAction {
                if (key.isEmpty()) { visibility = View.GONE; scaleX = 1f; scaleY = 1f }
            }.start()
            return
        }
        visibility = View.VISIBLE
        alpha = 0f
        animate().alpha(1f).setDuration(700).start()
        if (f.extension == "vid") {
            zoom.cancel()
            scaleX = 1f
            scaleY = 1f
            img.visibility = View.GONE
            pending = f
            tex.visibility = View.VISIBLE
            if (tex.isAvailable) play(f)
        } else {
            if (!zoom.isRunning) zoom.start()
            pending = null
            tex.visibility = View.GONE
            img.visibility = View.VISIBLE
            Thread {
                val b = decode(f)
                post { if (key == k) img.setImageBitmap(b) }
            }.start()
        }
    }

    private fun decode(f: File): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1
        while (o.outWidth / (s * 2) >= 1920) s *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    }

    private fun play(f: File) {
        stop()
        try {
            val st = tex.surfaceTexture ?: return
            val sf = Surface(st)
            surf = sf
            val m = MediaPlayer()
            m.setDataSource(f.path)
            m.setSurface(sf)
            m.isLooping = true
            m.setVolume(0f, 0f)
            m.setOnVideoSizeChangedListener { _, vw, vh -> fit(vw, vh) }
            m.setOnPreparedListener { it.start() }
            m.setOnErrorListener { _, _, _ -> true }
            m.prepareAsync()
            mp = m
        } catch (e: Exception) { }
    }

    private fun fit(vw: Int, vh: Int) {
        if (vw <= 0 || vh <= 0 || width == 0 || height == 0) return
        val va = vw.toFloat() / vh
        val ra = width.toFloat() / height
        val mt = Matrix()
        if (va > ra) mt.setScale(va / ra, 1f, width / 2f, height / 2f) else mt.setScale(1f, ra / va, width / 2f, height / 2f)
        tex.setTransform(mt)
    }

    private fun stop() {
        mp?.let {
            try { it.stop() } catch (e: Exception) { }
            it.release()
        }
        mp = null
        surf?.release()
        surf = null
    }

    fun pause() {
        try { mp?.pause() } catch (e: Exception) { }
        if (zoom.isRunning) zoom.pause()
    }

    fun resume() {
        try { mp?.start() } catch (e: Exception) { }
        if (zoom.isPaused) zoom.resume()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }
}

/** Esmaece o banner nas bordas: a foto/vídeo se mescla com o fundo, sem moldura quadrada. */
class FadeFrame(c: Context) : FrameLayout(c) {
    private val mp = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private var hs: LinearGradient? = null
    private var vs: LinearGradient? = null

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        hs = null
        vs = null
    }

    override fun dispatchDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val sc = cv.saveLayer(0f, 0f, w, h, null)
        super.dispatchDraw(cv)
        val a = hs ?: LinearGradient(
            0f, 0f, w, 0f, intArrayOf(0x00000000, 0xFF000000.toInt(), 0xFF000000.toInt(), 0x00000000),
            floatArrayOf(0f, 0.36f, 0.94f, 1f), Shader.TileMode.CLAMP
        ).also { hs = it }
        val b = vs ?: LinearGradient(
            0f, 0f, 0f, h, intArrayOf(0x00000000, 0xFF000000.toInt(), 0xFF000000.toInt(), 0x00000000),
            floatArrayOf(0f, 0.2f, 0.78f, 1f), Shader.TileMode.CLAMP
        ).also { vs = it }
        mp.shader = a
        cv.drawRect(0f, 0f, w, h, mp)
        mp.shader = b
        cv.drawRect(0f, 0f, w, h, mp)
        cv.restoreToCount(sc)
    }
}
