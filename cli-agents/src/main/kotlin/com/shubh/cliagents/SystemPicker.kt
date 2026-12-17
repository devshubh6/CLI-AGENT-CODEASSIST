package com.shubh.cliagents

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File

/**
 * Opens Android's own picker (gallery / Files app), which needs no storage permission. It borrows the IDE's Activity
 * through its activityResultRegistry. If the Context is not an Activity, [pick] returns false and the caller falls back
 * to the plugin's own file browser.
 */
internal object SystemPicker {
    private fun activityOf(ctx: Context): ComponentActivity? {
        var c: Context? = ctx
        while (c != null) {
            if (c is ComponentActivity) return c
            c = (c as? ContextWrapper)?.baseContext
        }
        return null
    }

    /** [mime] is "image/*" for photos or "*/*" for any file. The chosen file is copied to the cache and attached. */
    fun pick(ctx: Context, mime: String, onPicked: ((File) -> Unit)? = null): Boolean {
        val act = activityOf(ctx) ?: return false
        return try {
            val key = "cli-agents-pick-" + System.nanoTime()
            var launcher: ActivityResultLauncher<String>? = null
            launcher = act.activityResultRegistry.register(key, ActivityResultContracts.GetContent()) { uri ->
                launcher?.unregister()
                if (uri != null) copyAndAttach(act, uri, onPicked)
            }
            launcher.launch(mime)
            true
        } catch (e: Throwable) {
            Runner.append("[attach] System picker failed: ${e.message ?: e.javaClass.simpleName}")
            false
        }
    }

    private fun copyAndAttach(ctx: Context, uri: Uri, onPicked: ((File) -> Unit)?) {
        Thread({
            try {
                val name = displayName(ctx, uri)
                val dir = File(ctx.cacheDir, "cli-agents-picked").apply { mkdirs() }
                val target = File(dir, System.currentTimeMillis().toString() + "_" + name)
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { out -> input.copyTo(out) }
                } ?: throw IllegalStateException("Cannot open the chosen file")
                // The attachment keeps its readable name; the cache copy has a time prefix to avoid clashes.
                val named = File(dir, name)
                if (named.exists()) named.delete()
                target.renameTo(named)
                val picked = if (named.exists()) named else target
                if (onPicked != null) onPicked(picked) else Attachments.add(picked)
            } catch (e: Exception) {
                Runner.append("[attach] Could not read the chosen file: ${e.message ?: e.javaClass.simpleName}")
            }
        }, "cli-agents-pick").apply { isDaemon = true }.start()
    }

    private fun displayName(ctx: Context, uri: Uri): String {
        var name: String? = null
        try {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0)
            }
        } catch (_: Exception) {
        }
        val raw = name ?: uri.lastPathSegment ?: "file"
        return raw.replace(Regex("[^A-Za-z0-9._ -]"), "_")
    }
}
