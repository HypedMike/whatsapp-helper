package com.hypedmike.whatsapphelper.features.media_cleaner.views

import android.graphics.Bitmap
import android.util.Log
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.media_cleaner.data.Photo
import com.hypedmike.whatsapphelper.features.media_cleaner.data.PhotoScore
import com.hypedmike.whatsapphelper.features.media_cleaner.data.uri
import com.hypedmike.whatsapphelper.features.media_visualizer.views.ImageView
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val ThumbnailSize = Size(320, 320)

/** A photo with its score. Tapping it opens it, and the checkbox selects it for deletion. */
@Composable
internal fun PhotoTile(
    photo: Photo,
    score: PhotoScore?,
    isSelected: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit
) {
    Column {
        Box {
            Thumbnail(
                photo = photo,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clickable(onClick = onOpen)
            )
            val label = stringResource(R.string.media_cleaner_select, photo.name)
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
            ) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggle() },
                    modifier = Modifier.semantics { contentDescription = label }
                )
            }
        }
        if (score != null) ScoreText(score, modifier = Modifier.padding(4.dp))
    }
}

@Composable
private fun ScoreText(
    score: PhotoScore,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified
) {
    Column(modifier = modifier) {
        listOf(
            stringResource(R.string.media_cleaner_score_memory, score.coreMemory),
            stringResource(R.string.media_cleaner_score_importance, score.importance),
            pluralStringResource(R.plurals.media_cleaner_score_people, score.people, score.people)
        ).forEach { Text(text = it, style = MaterialTheme.typography.labelMedium, color = color) }
    }
}

@Composable
internal fun Thumbnail(photo: Photo, modifier: Modifier = Modifier) {
    val contentResolver = LocalContext.current.contentResolver
    val thumbnail by produceState<Bitmap?>(null, photo) {
        value = withContext(Dispatchers.IO) {
            try {
                contentResolver.loadThumbnail(photo.uri, ThumbnailSize, null)
            } catch (e: IOException) {
                Log.w("Thumbnail", "Could not load the thumbnail", e)
                null
            } catch (e: SecurityException) {
                Log.w("Thumbnail", "No access to the photo", e)
                null
            }
        }
    }
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        thumbnail?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = photo.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}

/** Shows the whole photo, to check it before deleting it. */
@Composable
internal fun PhotoPreview(photo: Photo, score: PhotoScore?, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            ImageView(photo.uri, photo.name)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.back),
                        tint = Color.White
                    )
                }
                if (score != null) {
                    ScoreText(
                        score = score,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .background(Color.Black.copy(alpha = 0.5f))
                            .padding(12.dp),
                        color = Color.White
                    )
                }
            }
        }
    }
}
