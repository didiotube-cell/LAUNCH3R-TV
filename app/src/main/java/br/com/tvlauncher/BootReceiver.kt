package br.com.tvlauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Ao ligar a TV (ou depois de atualizar o app): religa o serviço do Home e abre o GS Launcher. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val a = i.action ?: return
        if (a != Intent.ACTION_BOOT_COMPLETED && a != "android.intent.action.QUICKBOOT_POWERON" && a != Intent.ACTION_MY_PACKAGE_REPLACED) return
        try { Access.enable(c) } catch (e: Exception) { }
        if (a == Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!Repo.prefs(c).getBoolean("autostart", true)) return
        try {
            c.startActivity(
                Intent(c, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            )
        } catch (e: Exception) { }
    }
}
