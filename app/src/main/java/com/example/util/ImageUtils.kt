package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

private const val MAX_IMAGE_DIMENSION = 1280

suspend fun decodeAndScaleBitmap(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    val rawBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val width = info.size.width
            val height = info.size.height
            val maxDim = max(width, height)
            if (maxDim > MAX_IMAGE_DIMENSION) {
                val scale = MAX_IMAGE_DIMENSION.toFloat() / maxDim.toFloat()
                decoder.setTargetSize(
                    (width * scale).roundToInt().coerceAtLeast(1),
                    (height * scale).roundToInt().coerceAtLeast(1)
                )
            }
        }
    } else {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        }
    } ?: return@withContext null

    val maxDim = max(rawBitmap.width, rawBitmap.height)
    if (maxDim <= MAX_IMAGE_DIMENSION) {
        rawBitmap
    } else {
        val scale = MAX_IMAGE_DIMENSION.toFloat() / maxDim.toFloat()
        val targetW = (rawBitmap.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (rawBitmap.height * scale).roundToInt().coerceAtLeast(1)
        Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true)
    }
}
