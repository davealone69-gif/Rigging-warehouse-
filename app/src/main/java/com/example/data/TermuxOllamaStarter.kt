package com.example.data

import android.content.Context
import android.content.Intent

/**
 * Starts Ollama in the user's existing Termux installation.
 *
 * Termux must have "allow-external-apps=true" in ~/.termux/termux.properties
 * and the app must grant com.termux.permission.RUN_COMMAND.
 */
object TermuxOllamaStarter {
    fun start(context: Context): String? {
        val intent = Intent("com.termux.RUN_COMMAND").apply {
            setClassName("com.termux", "com.termux.app.RunCommandService")
            putExtra(
                "com.termux.RUN_COMMAND_PATH",
                "/data/data/com.termux/files/usr/bin/bash"
            )
            putStringArrayListExtra(
                "com.termux.RUN_COMMAND_ARGUMENTS",
                arrayListOf(
                    "-lc",
                    "if ! pgrep -x ollama >/dev/null 2>&1; then exec ollama serve; fi"
                )
            )
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
        }
        return try {
            val started = context.applicationContext.startService(intent)
            if (started == null) {
                "Termux did not accept the Ollama start request."
            } else {
                null
            }
        } catch (e: SecurityException) {
            "Termux auto-start is blocked. Grant RUN_COMMAND permission and enable allow-external-apps in Termux."
        } catch (e: Exception) {
            "Termux auto-start unavailable: ${e.localizedMessage ?: e.javaClass.simpleName}"
        }
    }
}
