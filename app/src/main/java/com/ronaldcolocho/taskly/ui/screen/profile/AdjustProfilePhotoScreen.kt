package com.ronaldcolocho.taskly.ui.screen.profile

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Square
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import com.ronaldcolocho.taskly.util.FileUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val CropDiameterFraction = 0.9f

@Composable
fun AdjustProfilePhotoScreen(initialPhoto: Uri, viewModel: ProfileViewModel, onBack: () -> Unit) {
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    AdjustPhotoScreen(initialPhoto, "Ajustar foto", isSaving, viewModel::savePhoto, onBack)
}

@Composable
internal fun AdjustPhotoScreen(
    initialPhoto: Uri,
    title: String,
    isSaving: Boolean,
    onSave: (Bitmap, Float, Float, Float, (Result<Unit>) -> Unit) -> Unit,
    onBack: () -> Unit,
    bottomPadding: Dp = 16.dp,
    topPadding: Dp = 14.dp,
    previewTopPadding: Dp = 8.dp
) {
    var photo by rememberSaveable { mutableStateOf(initialPhoto.toString()) }
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { photo = it.toString() }
    }
    BackHandler { if (!isSaving) onBack() }
    Column(Modifier.fillMaxSize().padding(horizontal = ProfilePagePadding).padding(top = topPadding, bottom = bottomPadding)) {
        ProfileHeader(title, Icons.Default.Close, "Cancelar ajuste de foto", !isSaving, onBack)
        key(photo) {
            val decoded by produceState<Result<Bitmap>?>(null) {
                value = try {
                    Result.success(withContext(Dispatchers.IO) {
                        val uri = Uri.parse(photo)
                        require(!FileUtil.isTooBig(FileUtil.getSize(context, uri))) { "La imagen no puede superar 20 MB." }
                        val request = ImageRequest.Builder(context)
                            .data(uri).size(1600).scale(Scale.FIT).allowHardware(false).build()
                        val result = context.imageLoader.execute(request)
                        (result as? SuccessResult)?.drawable?.toBitmap()
                            ?: throw IllegalArgumentException("No se pudo leer la imagen.")
                    })
                } catch (error: CancellationException) {
                    throw error
                } catch (error: IllegalArgumentException) {
                    Result.failure(error)
                } catch (_: Exception) {
                    Result.failure(IllegalArgumentException("No se pudo leer la imagen."))
                }
            }
            AdjustProfilePhotoContent(
                decoded = decoded,
                isSaving = isSaving,
                onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onSave = onSave,
                onSaved = onBack,
                previewTopPadding = previewTopPadding
            )
        }
    }
}

@Composable
internal fun AdjustProfilePhotoContent(
    decoded: Result<Bitmap>?,
    isSaving: Boolean,
    onPick: () -> Unit,
    onSave: (Bitmap, Float, Float, Float, (Result<Unit>) -> Unit) -> Unit,
    onSaved: () -> Unit,
    previewTopPadding: Dp = 8.dp
) {
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var offsetX by rememberSaveable { mutableFloatStateOf(0f) }
    var offsetY by rememberSaveable { mutableFloatStateOf(0f) }
    var saveError by rememberSaveable { mutableStateOf(false) }
    val bitmap = decoded?.getOrNull()
    val colors = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = previewTopPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (bitmap != null) {
                CropPreview(bitmap, zoom, offsetX, offsetY, !isSaving) { zoomChange, pan, diameter ->
                    zoom = (zoom * zoomChange).coerceIn(1f, MaxProfileZoom)
                    val crop = ProfilePhotoCrop(bitmap.width, bitmap.height, zoom)
                    if (diameter > 0f) {
                        offsetX = crop.clampX(offsetX + pan.x / diameter)
                        offsetY = crop.clampY(offsetY + pan.y / diameter)
                    }
                }
                Text("Arrastra la foto para moverla.", color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Outlined.Square, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                    Slider(
                        value = zoom, valueRange = 1f..MaxProfileZoom, enabled = !isSaving,
                        modifier = Modifier.weight(1f).semantics { contentDescription = "Zoom de la foto" },
                        onValueChange = {
                            zoom = it
                            val crop = ProfilePhotoCrop(bitmap.width, bitmap.height, zoom)
                            offsetX = crop.clampX(offsetX)
                            offsetY = crop.clampY(offsetY)
                        }
                    )
                    Icon(Icons.Outlined.Square, null, Modifier.size(24.dp), tint = colors.onSurfaceVariant)
                }
                TextButton(enabled = !isSaving, onClick = {
                    zoom = 1f
                    offsetX = 0f
                    offsetY = 0f
                }) { Text("Restablecer", style = MaterialTheme.typography.bodyLarge) }
            } else {
                Box(
                    Modifier.widthIn(max = 400.dp).fillMaxWidth().aspectRatio(1f)
                        .clip(RoundedCornerShape(20.dp)).background(colors.surface).padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (decoded == null) CircularProgressIndicator()
                    else Text(decoded.exceptionOrNull()?.message.orEmpty(), color = colors.error, textAlign = TextAlign.Center)
                }
            }
        }
        if (saveError) Text("No se pudo guardar la foto. Inténtalo de nuevo.", color = colors.error)
        OutlinedButton(
            onClick = onPick, enabled = !isSaving, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = ProfileControlShape
        ) {
            Icon(Icons.Outlined.Image, null, Modifier.padding(end = 8.dp), tint = colors.onSurface)
            Text("Elegir otra foto", color = colors.onSurface, style = MaterialTheme.typography.titleMedium)
        }
        ProfileSaveButton("Guardar foto", isSaving, enabled = bitmap != null) {
            bitmap ?: return@ProfileSaveButton
            saveError = false
            onSave(bitmap, zoom, offsetX, offsetY) { result ->
                result.onSuccess { onSaved() }.onFailure { saveError = true }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CropPreview(
    bitmap: Bitmap,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    enabled: Boolean,
    onTransform: (Float, Offset, Float) -> Unit
) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val colors = MaterialTheme.colorScheme
    var diameter by remember { mutableFloatStateOf(0f) }
    val transformable = rememberTransformableState { zoomChange, pan, _ -> onTransform(zoomChange, pan, diameter) }
    Box(Modifier.widthIn(max = 400.dp).fillMaxWidth().aspectRatio(1f)
        .clip(RoundedCornerShape(20.dp)).background(colors.surface).padding(20.dp)) {
        Canvas(
            Modifier.fillMaxSize().clip(RoundedCornerShape(2.dp)).onSizeChanged {
                diameter = it.width * CropDiameterFraction
            }.transformable(transformable, enabled = enabled, canPan = { true })
                .semantics { contentDescription = "Vista previa del recorte circular" }
        ) {
            val crop = ProfilePhotoCrop(bitmap.width, bitmap.height, zoom)
            val circleDiameter = size.width * CropDiameterFraction
            val inset = (size.width - circleDiameter) / 2f
            val scale = crop.scale * circleDiameter
            drawRect(Color.Black)
            withTransform({
                translate(inset + crop.left(offsetX) * circleDiameter, inset + crop.top(offsetY) * circleDiameter)
                scale(scale, scale, Offset.Zero)
            }) { drawImage(image) }
            val mask = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, size))
                addOval(Rect(inset, inset, size.width - inset, size.height - inset))
            }
            drawPath(mask, colors.background.copy(alpha = 0.70f))
            drawCircle(colors.onSurface, radius = circleDiameter / 2, style = Stroke(width = 2.dp.toPx()))
        }
    }
}
