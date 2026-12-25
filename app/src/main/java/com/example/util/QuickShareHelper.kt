package com.example.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri

object QuickShareHelper {

    /**
     * Hands off selected photo/file URIs to Android Quick Share / Nearby Share / Bluetooth
     * with proper ClipData + FLAG_GRANT_READ_URI_PERMISSION so system receivers can read all items.
     */
    fun launchQuickShareHandoff(
        context: Context,
        uris: List<Uri>,
        mimeType: String = "*/*",
        chooserTitle: String = "Send via Quick Share / Bluetooth"
    ): Result<Unit> {
        if (uris.isEmpty()) {
            return Result.failure(IllegalArgumentException("No photos or files selected for handoff."))
        }
        return try {
            val resolvedMime = resolveMimeType(context, uris, mimeType)
            val clipData = buildClipData(context, uris)

            val shareIntent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = resolvedMime
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                    this.clipData = clipData
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = resolvedMime
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                    this.clipData = clipData
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }

            // Grant read permission explicitly for Quick Share / GMS if present on device
            grantNearbyUriPermissions(context, uris)

            val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
                this.clipData = clipData
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun buildClipData(context: Context, uris: List<Uri>): ClipData {
        val resolver = context.contentResolver
        val first = uris.first()
        val clip = runCatching { ClipData.newUri(resolver, "NameDrop Media", first) }
            .getOrElse { ClipData.newRawUri("NameDrop Media", first) }
        for (i in 1 until uris.size) {
            clip.addItem(ClipData.Item(uris[i]))
        }
        return clip
    }

    private fun resolveMimeType(context: Context, uris: List<Uri>, fallback: String): String {
        if (uris.size == 1) {
            val detected = runCatching { context.contentResolver.getType(uris.first()) }.getOrNull()
            if (!detected.isNullOrBlank()) return detected
        } else {
            val types = uris.mapNotNull { runCatching { context.contentResolver.getType(it) }.getOrNull() }
            if (types.isNotEmpty()) {
                val allImages = types.all { it.startsWith("image/") }
                if (allImages) return "image/*"
                val allVideos = types.all { it.startsWith("video/") }
                if (allVideos) return "video/*"
            }
        }
        return fallback.ifBlank { "*/*" }
    }

    private fun grantNearbyUriPermissions(context: Context, uris: List<Uri>) {
        val candidates = listOf(
            "com.google.android.gms",
            "com.android.bluetooth"
        )
        for (pkg in candidates) {
            for (uri in uris) {
                runCatching {
                    context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        }
    }
}
