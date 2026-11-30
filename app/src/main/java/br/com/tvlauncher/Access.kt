package br.com.tvlauncher

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

/** Estado simples compartilhado entre a tela e o serviço do botão Home. */
object GsState {
    @Volatile var front = false      // o GS Launcher está na frente agora?
}

/**
 * Liga o serviço do botão Home sozinho (e religa se o sistema desligar).
 * Só funciona depois de liberar UMA vez por ADB:
 *   adb shell pm grant br.com.tvlauncher android.permission.WRITE_SECURE_SETTINGS
 */
object Access {
    fun serviceOn(c: Context): Boolean {
        val raw = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val mine = ComponentName(c, HomeKeyService::class.java)
        return raw.split(':').any { ComponentName.unflattenFromString(it) == mine }
    }

    fun canWrite(c: Context): Boolean =
        c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED

    /** Devolve true se o serviço está ligado depois da chamada. */
    fun enable(c: Context): Boolean {
        if (serviceOn(c)) return true
        if (!canWrite(c)) return false
        return try {
            val mine = ComponentName(c, HomeKeyService::class.java).flattenToString()
            val cur = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
            val list = cur.split(':').filter { it.isNotEmpty() }.toMutableList()
            list.add(mine)
            Settings.Secure.putString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, list.joinToString(":"))
            Settings.Secure.putInt(c.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            true
        } catch (e: Exception) { false }
    }
}
