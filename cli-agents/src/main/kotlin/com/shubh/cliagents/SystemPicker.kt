package com.shubh.cliagents

import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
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

    /**
     * Takes a photo with the phone's camera app and attaches it. The camera writes into a new entry of the gallery
     * (needs no permission on Android 10+), the picture is copied to the cache, and the gallery entry is removed again.
     * Returns false when the camera cannot be opened from here.
     */
    fun camera(ctx: Context): Boolean {
        val act = activityOf(ctx) ?: return false
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "camera_" + System.currentTimeMillis() + ".jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CLI Agents")
            }
            val target = act.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            val key = "cli-agents-camera-" + System.nanoTime()
            var launcher: ActivityResultLauncher<Uri>? = null
            launcher = act.activityResultRegistry.register(key, ActivityResultContracts.TakePicture()) { saved ->
                launcher?.unregister()
                if (saved) {
                    copyAndAttach(act, target, null, deleteAfter = true)
                } else {
                    try {
                        act.contentResolver.delete(target, null, null)
                    } catch (_: Exception) {
                    }
                }
            }
            launcher.launch(target)
            true
        } catch (e: Throwable) {
            Runner.append("[attach] Camera failed: ${e.message ?: e.javaClass.simpleName}")
            false
        }
    }

    private fun copyAndAttach(ctx: Context, uri: Uri, onPicked: ((File) -> Unit)?, deleteAfter: Boolean = false) {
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
                if (deleteAfter) {
                    try {
                        ctx.contentResolver.delete(uri, null, null)
                    } catch (_: Exception) {
                    }
                }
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
        // Some file apps give no name: build one, with the extension that fits the file's type.
        var raw = name?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        if (!raw.contains('.')) {
            val type = ctx.contentResolver.getType(uri)
            val ext = type?.let { android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
            if (ext != null) raw = "$raw.$ext"
        }
        return raw.replace(Regex("[^\\p{L}\\p{M}\\p{N}._ -]"), "_")
    }
}
