package com.ronaldcolocho.taskly.ui.screen.profile

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import java.io.File

internal const val MaxProfileZoom = 4f

internal class ProfilePhotoCrop(width: Int, height: Int, zoom: Float) {
    val scale = zoom.coerceIn(1f, MaxProfileZoom) / minOf(width, height)
    private val halfWidth = width * scale / 2f
    private val halfHeight = height * scale / 2f
    private val panX = (halfWidth - 0.5f).coerceAtLeast(0f)
    private val panY = (halfHeight - 0.5f).coerceAtLeast(0f)

    fun clampX(x: Float) = x.coerceIn(-panX, panX)
    fun clampY(y: Float) = y.coerceIn(-panY, panY)
    fun left(x: Float) = 0.5f + clampX(x) - halfWidth
    fun top(y: Float) = 0.5f + clampY(y) - halfHeight
}

internal fun writeProfileCrop(image: Bitmap, zoom: Float, offsetX: Float, offsetY: Float, file: File) {
    val crop = ProfilePhotoCrop(image.width, image.height, zoom)
    val side = 768
    val result = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    try {
        val matrix = Matrix().apply {
            setScale(crop.scale * side, crop.scale * side)
            postTranslate(crop.left(offsetX) * side, crop.top(offsetY) * side)
        }
        Canvas(result).apply {
            drawColor(android.graphics.Color.BLACK)
            drawBitmap(image, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        file.outputStream().use {
            check(result.compress(Bitmap.CompressFormat.JPEG, 90, it)) { "No se pudo preparar la foto." }
        }
    } finally {
        result.recycle()
    }
}
