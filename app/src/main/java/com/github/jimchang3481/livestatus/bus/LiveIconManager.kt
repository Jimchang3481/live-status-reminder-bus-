package com.github.jimchang3481.livestatus.bus

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.drawable.Icon
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream

object LiveIconManager {
    private const val CUSTOM_ICON_FILE = "custom_live_icon.png"
    const val MAX_UPLOAD_BYTES = 2 * 1024 * 1024L // 2 MB
    private const val TARGET_ICON_SIZE_PX = 96
    private const val ICON_PADDING_PX = 6

    sealed class ImportResult {
        data object Success : ImportResult()
        data object FileTooLarge : ImportResult()
        data object InvalidImage : ImportResult()
    }

    fun customIconFile(context: Context): File = File(context.filesDir, CUSTOM_ICON_FILE)

    fun hasCustomIcon(context: Context): Boolean {
        val file = customIconFile(context)
        return file.exists() && file.length() > 0L
    }

    fun loadCustomIconBitmap(context: Context): Bitmap? {
        val file = customIconFile(context)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    fun resolveSmallIcon(context: Context): Icon {
        return when (BusPreferences.getLiveIconStyle(context)) {
            LiveIconStyle.APP -> Icon.createWithResource(context, R.drawable.ic_app_status_icon)
            LiveIconStyle.CUSTOM -> {
                val bitmap = loadCustomIconBitmap(context)
                if (bitmap != null) {
                    Icon.createWithBitmap(bitmap)
                } else {
                    Icon.createWithResource(context, R.drawable.ic_bus_silhouette)
                }
            }
            LiveIconStyle.BUS -> Icon.createWithResource(context, R.drawable.ic_bus_silhouette)
        }
    }

    fun importCustomIcon(context: Context, uri: Uri): ImportResult {
        val reportedSize = queryFileSize(context, uri)
        if (reportedSize != null && reportedSize > MAX_UPLOAD_BYTES) {
            return ImportResult.FileTooLarge
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsOk = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
        }.isSuccess
        if (!boundsOk || bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return ImportResult.InvalidImage
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, TARGET_ICON_SIZE_PX * 2)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            }
        }.getOrNull() ?: return ImportResult.InvalidImage

        return try {
            val normalized = normalizeToStatusIcon(decoded)
            val target = customIconFile(context)
            val temp = File(context.filesDir, "$CUSTOM_ICON_FILE.tmp")
            FileOutputStream(temp).use { out ->
                if (!normalized.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    return ImportResult.InvalidImage
                }
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            normalized.recycle()
            BusPreferences.setLiveIconStyle(context, LiveIconStyle.CUSTOM)
            BusPreferences.bumpCustomIconVersion(context)
            ImportResult.Success
        } catch (_: Exception) {
            ImportResult.InvalidImage
        } finally {
            decoded.recycle()
        }
    }

    private fun queryFileSize(context: Context, uri: Uri): Long? =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()

    internal fun calculateInSampleSize(width: Int, height: Int, reqSize: Int): Int {
        var sample = 1
        val maxDim = maxOf(width, height)
        while ((maxDim / (sample * 2)) >= reqSize) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    private fun normalizeToStatusIcon(source: Bitmap): Bitmap {
        val output = Bitmap.createBitmap(TARGET_ICON_SIZE_PX, TARGET_ICON_SIZE_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val innerSize = (TARGET_ICON_SIZE_PX - ICON_PADDING_PX * 2).toFloat()
        val scale = minOf(innerSize / source.width.toFloat(), innerSize / source.height.toFloat())
        val dx = (TARGET_ICON_SIZE_PX - source.width * scale) / 2f
        val dy = (TARGET_ICON_SIZE_PX - source.height * scale) / 2f

        val matrix = Matrix().apply {
            postScale(scale, scale)
            postTranslate(dx, dy)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)

        // If the uploaded image has no transparency (e.g. JPEG or solid white background PNG),
        // remove near-white background pixels so Android's monochrome status bar icon stays crisp.
        if (!hasMeaningfulTransparency(source) && hasLightCorners(source)) {
            val pixels = IntArray(TARGET_ICON_SIZE_PX * TARGET_ICON_SIZE_PX)
            output.getPixels(pixels, 0, TARGET_ICON_SIZE_PX, 0, 0, TARGET_ICON_SIZE_PX, TARGET_ICON_SIZE_PX)
            for (i in pixels.indices) {
                val c = pixels[i]
                val a = Color.alpha(c)
                if (a == 0) continue
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                val luma = (r * 299 + g * 587 + b * 114) / 1000
                if (luma >= 235) {
                    pixels[i] = Color.TRANSPARENT
                }
            }
            output.setPixels(pixels, 0, TARGET_ICON_SIZE_PX, 0, 0, TARGET_ICON_SIZE_PX, TARGET_ICON_SIZE_PX)
        }

        return output
    }

    private fun hasMeaningfulTransparency(bitmap: Bitmap): Boolean {
        if (!bitmap.hasAlpha()) return false
        val stepX = (bitmap.width / 8).coerceAtLeast(1)
        val stepY = (bitmap.height / 8).coerceAtLeast(1)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                if (Color.alpha(bitmap.getPixel(x, y)) < 220) return true
                x += stepX
            }
            y += stepY
        }
        return false
    }

    private fun hasLightCorners(bitmap: Bitmap): Boolean {
        val w = bitmap.width - 1
        val h = bitmap.height - 1
        val corners = listOf(
            bitmap.getPixel(0, 0),
            bitmap.getPixel(w, 0),
            bitmap.getPixel(0, h),
            bitmap.getPixel(w, h),
        )
        val lightCount = corners.count { c ->
            val luma = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
            luma >= 225
        }
        return lightCount >= 3
    }
}
