package br.com.tvlauncher

import android.app.Application
import android.util.Log
import java.io.File
import java.util.Date

/** Guarda o último erro do app num arquivo, para aparecer em Permissões > Ver diagnóstico do serviço. */
class GsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                File(filesDir, "crash.txt").writeText(Date().toString() + "\n" + Log.getStackTraceString(e))
            } catch (x: Throwable) { }
            old?.uncaughtException(t, e)
        }
    }
}
