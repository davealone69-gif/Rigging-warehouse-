package com.example.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

/**
 * Starts Ollama in the user's existing Termux installation.
 *
 * Requires a Termux build that exposes RunCommandService, the RUN_COMMAND permission,
 * and allow-external-apps=true in ~/.termux/termux.properties. Some distribution builds
 * omit the external command service; those are reported as unsupported rather than guessed.
 */
object TermuxOllamaStarter {
    fun start(context: Context): String? {
        val pm = context.packageManager
        val service = ComponentName("com.termux", "com.termux.app.RunCommandService")
        try {
            pm.getPackageInfo("com.termux", 0)
        } catch (_: PackageManager.NameNotFoundException) {
            return "Termux is not installed. Ollama must be started by its local service first."
        }
        try {
            val info = pm.getServiceInfo(service, 0)
            if (!info.exported) {
                return "The installed Termux RunCommandService is not exported; automatic Ollama start is unavailable."
            }
        } catch (_: PackageManager.NameNotFoundException) {
            return "This Termux build does not include RunCommandService. The server can still connect when Ollama is running, but this build cannot start it automatically. Use a Termux distribution with RUN_COMMAND support or configure a boot service."
        } catch (e: Exception) {
            return "Could not inspect Termux command service: ${e.localizedMessage ?: e.javaClass.simpleName}"
        }

        if (context.checkSelfPermission("com.termux.permission.RUN_COMMAND") != PackageManager.PERMISSION_GRANTED) {
            return "Grant RigForge the 'Run commands in Termux environment' permission in Android app settings, then retry auto-start."
        }

        val intent = Intent("com.termux.RUN_COMMAND").apply {
            component = service
            putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
            putExtra(
                "com.termux.RUN_COMMAND_ARGUMENTS",
                arrayOf(
                    "-lc",
                    "if ! pgrep -x ollama >/dev/null 2>&1; then nohup ollama serve >/dev/null 2>&1 </dev/null & fi"
                )
            )
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
        }
        return try {
            val started = context.applicationContext.startService(intent)
            if (started == null) "Termux did not accept the Ollama start request." else null
        } catch (e: SecurityException) {
            "Termux rejected auto-start. Grant RUN_COMMAND permission and enable allow-external-apps in Termux."
        } catch (e: Exception) {
            "Termux auto-start unavailable: ${e.localizedMessage ?: e.javaClass.simpleName}"
        }
    }
}
