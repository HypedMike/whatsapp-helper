package com.hypedmike.whatsapphelper.features.media_visualizer.views

import android.content.ContentResolver
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.hypedmike.whatsapphelper.R
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_IMAGE_SIDE_PX = 4096
private const val MAX_ZOOM = 6f

private sealed interface ImageState {
    data object Loading : ImageState
    data object Error : ImageState
    data class Ready(val image: ImageBitmap) : ImageState
}

/** Shows an image straight from the phone's storage. It is only kept in memory while visible. */
@Composable
fun ImageView(uri: Uri, name: String) {
    val contentResolver = LocalContext.current.contentResolver
    val state by produceState<ImageState>(ImageState.Loading, uri) {
        value = try {
            ImageState.Ready(contentResolver.readImage(uri))
        } catch (e: IOException) {
            Log.w("ImageView", "Could not open the image", e)
            ImageState.Error
        } catch (e: SecurityException) {
            Log.w("ImageView", "No access to the image", e)
            ImageState.Error
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        when (val current = state) {
            ImageState.Loading -> CircularProgressIndicator()
            ImageState.Error -> Text(stringResource(R.string.image_error), color = Color.White)
            is ImageState.Ready -> ZoomableImage(current.image, name)
        }
    }
}

/** Pinch to zoom, drag to move around, and double tap to zoom in or back out. */
@Composable
private fun ZoomableImage(image: ImageBitmap, name: String) {
    var zoom by remember(image) { mutableFloatStateOf(1f) }
    var offset by remember(image) { mutableStateOf(Offset.Zero) }

    Image(
        bitmap = image,
        contentDescription = name,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .pointerInput(image) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    zoom = (zoom * zoomChange).coerceIn(1f, MAX_ZOOM)
                    val maxX = size.width * (zoom - 1) / 2
                    val maxY = size.height * (zoom - 1) / 2
                    offset = Offset(
                        x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                        y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                    )
                }
            }
            .pointerInput(image) {
                detectTapGestures(
                    onDoubleTap = {
                        zoom = if (zoom > 1f) 1f else 2.5f
                        offset = Offset.Zero
                    }
                )
            }
            .graphicsLayer {
                scaleX = zoom
                scaleY = zoom
                translationX = offset.x
                translationY = offset.y
            }
    )
}

private suspend fun ContentResolver.readImage(uri: Uri): ImageBitmap =
    withContext(Dispatchers.IO) {
        val source = ImageDecoder.createSource(this@readImage, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // Very large images are shrunk, as they may not fit in memory.
            val longestSide = maxOf(info.size.width, info.size.height)
            decoder.setTargetSampleSize((longestSide + MAX_IMAGE_SIDE_PX - 1) / MAX_IMAGE_SIDE_PX)
        }.asImageBitmap()
    }
