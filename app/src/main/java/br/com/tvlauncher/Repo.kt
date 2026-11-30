package br.com.tvlauncher

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.core.graphics.ColorUtils
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

class AppEntry(val pkg: String, var label: String, val tv: Boolean, val intent: Intent) {
    val orig: String = label                 // nome original (para "renomear")
    @Volatile var bmp: Bitmap? = null
    @Volatile var accent: Int = 0xFF8FA3B8.toInt()
    @Volatile var custom: Boolean = false
    @Volatile var banner: Bitmap? = null     // imagem grande do destaque
}

object Repo {
    fun prefs(c: Context): SharedPreferences = c.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    fun customFile(c: Context, pkg: String) = File(c.filesDir, "img_$pkg.png")

    /** Lê os apps realmente instalados na TV (apps de TV primeiro) e aplica a ordem salva. */
    fun load(c: Context): MutableList<AppEntry> {
        val pm = c.packageManager
        val seen = HashSet<String>()
        val out = ArrayList<AppEntry>()
        for (cat in arrayOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            val q = Intent(Intent.ACTION_MAIN).addCategory(cat)
            for (ri in pm.queryIntentActivities(q, 0)) {
                val ai = ri.activityInfo ?: continue
                if (ai.packageName == c.packageName || !seen.add(ai.packageName)) continue
                val launch = Intent(Intent.ACTION_MAIN).addCategory(cat)
                    .setClassName(ai.packageName, ai.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                val e = AppEntry(ai.packageName, ri.loadLabel(pm).toString(), cat == Intent.CATEGORY_LEANBACK_LAUNCHER, launch)
                val nm = prefs(c).getString("name_${ai.packageName}", "") ?: ""
                if (nm.isNotEmpty()) e.label = nm
                build(c, e)
                out.add(e)
            }
        }
        val order = prefs(c).getString("order", "")!!.split(",").filter { it.isNotEmpty() }
        out.sortWith(compareBy<AppEntry>(
            { order.indexOf(it.pkg).let { i -> if (i < 0) Int.MAX_VALUE else i } },
            { if (it.tv) 0 else 1 },
            { it.label.lowercase() }
        ))
        return out
    }

    fun desc(c: Context, pkg: String): String = prefs(c).getString("desc_$pkg", "") ?: ""
    fun setDesc(c: Context, pkg: String, t: String) { prefs(c).edit().putString("desc_$pkg", t).apply() }

    fun favs(c: Context): Set<String> = HashSet<String>(prefs(c).getStringSet("favs", emptySet()) ?: emptySet())
    fun setFav(c: Context, pkg: String, on: Boolean) {
        val s = HashSet<String>(favs(c))
        if (on) s.add(pkg) else s.remove(pkg)
        prefs(c).edit().putStringSet("favs", s).apply()
    }
    fun setName(c: Context, pkg: String, t: String) { prefs(c).edit().putString("name_$pkg", t).apply() }
    fun label(c: Context, pkg: String): String = prefs(c).getString("lbl_$pkg", "") ?: ""
    fun setLabel(c: Context, pkg: String, t: String) { prefs(c).edit().putString("lbl_$pkg", t).apply() }

    fun hidden(c: Context): Set<String> = prefs(c).getStringSet("hidden", emptySet()) ?: emptySet()
    fun setHidden(c: Context, pkg: String, h: Boolean) {
        val s = HashSet<String>(hidden(c))
        if (h) s.add(pkg) else s.remove(pkg)
        prefs(c).edit().putStringSet("hidden", s).apply()
    }

    fun bgFile(c: Context, pkg: String, ext: String) = File(c.filesDir, "bg_$pkg.$ext")
    fun bg(c: Context, pkg: String): File? = listOf("vid", "img").map { bgFile(c, pkg, it) }.firstOrNull { it.exists() }
    fun removeBg(c: Context, pkg: String) { bgFile(c, pkg, "vid").delete(); bgFile(c, pkg, "img").delete() }

    /** Salva o fundo (foto ou vídeo) do app. Sem limite de tamanho: copia o arquivo inteiro. */
    fun saveBg(c: Context, pkg: String, src: String): Boolean = try {
        var mime: String? = null
        val ins: InputStream? = if (src.startsWith("http", true)) {
            val con = URL(src).openConnection() as HttpURLConnection
            con.connectTimeout = 10000
            con.readTimeout = 30000
            con.instanceFollowRedirects = true
            con.setRequestProperty("User-Agent", "Mozilla/5.0")
            mime = con.contentType
            con.inputStream
        } else {
            val uri = Uri.parse(src)
            mime = c.contentResolver.getType(uri)
            c.contentResolver.openInputStream(uri)
        }
        if (ins == null) false else {
            val low = (mime ?: "").lowercase()
            val vid = low.startsWith("video") || low.contains("mpegurl") ||
                Regex("\\.(mp4|webm|mkv|mov|m4v|3gp)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(src)
            val tmp = File(c.filesDir, "bg_$pkg.tmp")
            ins.use { i -> FileOutputStream(tmp).use { o -> i.copyTo(o, 65536) } }
            var ok = true
            if (!vid) {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(tmp.path, o)
                ok = o.outWidth > 0
            }
            if (ok) {
                removeBg(c, pkg)
                tmp.renameTo(bgFile(c, pkg, if (vid) "vid" else "img"))
            } else { tmp.delete(); false }
        }
    } catch (e: Exception) { false }

    /** Pacotes que aparecem na lista (mesmo critério do load). */
    fun pkgs(c: Context): Set<String> {
        val pm = c.packageManager
        val out = HashSet<String>()
        for (cat in arrayOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            for (ri in pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                val p = ri.activityInfo?.packageName ?: continue
                if (p != c.packageName) out.add(p)
            }
        }
        return out
    }

    fun saveOrder(c: Context, l: List<AppEntry>) {
        prefs(c).edit().putString("order", l.joinToString(",") { it.pkg }).apply()
    }

    /** Monta as imagens do app: ícone quadrado (ou foto sua) e banner grande (banner de TV do app). */
    fun build(c: Context, e: AppEntry) {
        val pm = c.packageManager
        val f = customFile(c, e.pkg)
        val mine = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
        e.custom = mine != null
        val ai = try { pm.getActivityInfo(e.intent.component!!, 0) } catch (x: Exception) { null }
        var icon: Bitmap? = mine
        if (icon == null && ai != null) icon = try { toBmp(ai.loadIcon(pm), 192, 192) } catch (x: Exception) { null }
        var ban: Bitmap? = null
        if (ai != null) {
            val d = ai.loadBanner(pm)
            if (d != null) ban = try { toBmp(d, 480, 270) } catch (x: Exception) { null }
        }
        if (ban == null && icon != null) ban = composeBanner(icon, e.label)
        e.bmp = icon
        e.banner = ban
        if (icon != null) e.accent = accentOf(icon)
    }

    private fun toBmp(d: Drawable, w: Int, h: Int): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, w, h)
        d.draw(Canvas(b))
        return b
    }

    private fun composeBanner(icon: Bitmap, label: String): Bitmap {
        val acc = accentOf(icon)
        val b = Bitmap.createBitmap(480, 270, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 480f, 270f, acc, ColorUtils.blendARGB(acc, Color.BLACK, 0.55f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, 480f, 270f, p)
        p.shader = null
        cv.drawBitmap(Bitmap.createScaledBitmap(icon, 135, 135, true), 172f, 45f, p)
        p.color = Color.WHITE
        p.textSize = 30f
        p.typeface = Typeface.DEFAULT_BOLD
        p.textAlign = Paint.Align.CENTER
        cv.drawText(label, 240f, 225f, p)
        return b
    }

    /** Cor de destaque do app = pixel mais "vivo" da imagem. */
    fun accentOf(b: Bitmap): Int {
        val s = Bitmap.createScaledBitmap(b, 24, 14, true)
        val hsv = FloatArray(3)
        var best = 0f
        var col = 0
        for (y in 0 until 14) for (x in 0 until 24) {
            val c = s.getPixel(x, y)
            if (Color.alpha(c) < 200) continue
            Color.colorToHSV(c, hsv)
            val sc = hsv[1] * hsv[2]
            if (sc > best) { best = sc; col = c }
        }
        if (best < 0.18f) return 0xFF8FA3B8.toInt()
        Color.colorToHSV(col, hsv)
        hsv[1] = hsv[1].coerceAtLeast(0.6f)
        hsv[2] = hsv[2].coerceAtLeast(0.85f)
        return Color.HSVToColor(hsv)
    }

    /** Baixa (URL) ou copia (arquivo escolhido) a imagem e guarda reduzida na memória do app. */
    fun saveCustom(c: Context, pkg: String, src: String): Boolean = try {
        val bytes = fetch(c, src)
        val raw = if (bytes == null) null else decode(bytes, 640)
        if (raw == null) false else {
            FileOutputStream(customFile(c, pkg)).use { raw.compress(Bitmap.CompressFormat.PNG, 100, it) }
            true
        }
    } catch (e: Exception) { false }

    private fun fetch(c: Context, src: String): ByteArray? {
        val ins = if (src.startsWith("http", true)) {
            val con = URL(src).openConnection() as HttpURLConnection
            con.connectTimeout = 8000
            con.readTimeout = 10000
            con.instanceFollowRedirects = true
            con.setRequestProperty("User-Agent", "Mozilla/5.0")
            con.inputStream
        } else c.contentResolver.openInputStream(Uri.parse(src))
        val s0 = ins ?: return null
        return s0.use { s ->
            val bo = ByteArrayOutputStream()
            val buf = ByteArray(16384)
            var tot = 0
            var big = false
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                tot += n
                if (tot > 12_000_000) { big = true; break }
                bo.write(buf, 0, n)
            }
            if (big) null else bo.toByteArray()
        }
    }

    private fun decode(b: ByteArray, maxW: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        if (o.outWidth <= 0) return null
        var s = 1
        while (o.outWidth / (s * 2) >= maxW) s *= 2
        val bm = BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        return if (bm.width > maxW) Bitmap.createScaledBitmap(bm, maxW, bm.height * maxW / bm.width, true) else bm
    }
}
