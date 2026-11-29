package com.ronaldcolocho.taskly.ui.screen.chat

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import com.ronaldcolocho.taskly.domain.repository.ICloudinaryRepository
import com.ronaldcolocho.taskly.util.FileUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal suspend fun uploadGroupPhoto(context: Context, cloudinary: ICloudinaryRepository, uri: Uri, uid: String): String = withContext(Dispatchers.IO) {
    try {
        if (FileUtil.isTooBig(FileUtil.getSize(context, uri))) throw GroupPhotoException("La foto no puede superar 20 MB.")
        val request = ImageRequest.Builder(context).data(uri).size(1000).scale(Scale.FIT).allowHardware(false).build()
        val bitmap = (context.imageLoader.execute(request) as? SuccessResult)?.drawable?.toBitmap()
            ?: throw GroupPhotoException("No se pudo leer la foto del grupo.")
        val file = File.createTempFile("group-photo-", ".jpg", context.cacheDir)
        try {
            file.outputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output))
            }
            cloudinary.uploadFile(file, "image/jpeg", uid).getOrThrow().url
        } finally {
            file.delete()
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: GroupPhotoException) {
        throw error
    } catch (_: Exception) {
        throw GroupPhotoException("No se pudo subir la foto del grupo.")
    }
}

internal class GroupPhotoException(message: String) : Exception(message)
