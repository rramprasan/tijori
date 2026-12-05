package com.docvault.feature.documents.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import com.docvault.R
import com.docvault.core.files.MimeTypes
import com.docvault.core.files.PendingFile
import com.docvault.feature.documents.domain.Attachment

/**
 * Thumbnail for a stored [Attachment]: the image itself, or page 1 for PDFs (rendered and
 * cached by the app's Coil ImageLoader). Shows a "PDF"/"Image" label while loading or on error.
 * Pass `contentDescription = null` when the name is already shown next to it.
 */
@Composable
fun AttachmentThumbnail(
    attachment: Attachment,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
    contentDescription: String? = attachment.displayName,
) {
    FileThumbnail(
        model = attachment,
        mimeType = attachment.mimeType,
        contentDescription = contentDescription,
        modifier = modifier,
        shape = shape,
    )
}

/** Thumbnail for a file that is staged but not attached yet. */
@Composable
fun PendingFileThumbnail(
    pending: PendingFile,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
    contentDescription: String? = pending.displayName,
) {
    FileThumbnail(
        model = pending,
        mimeType = pending.mimeType,
        contentDescription = contentDescription,
        modifier = modifier,
        shape = shape,
    )
}

@Composable
private fun FileThumbnail(
    model: Any,
    mimeType: String,
    contentDescription: String?,
    modifier: Modifier,
    shape: Shape,
) {
    var loaded by remember(model) { mutableStateOf(false) }
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) {
            Text(
                text = stringResource(
                    if (MimeTypes.isPdf(mimeType)) R.string.attachment_kind_pdf else R.string.attachment_kind_image,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(4.dp),
            )
        }
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
            onState = { loaded = it is AsyncImagePainter.State.Success },
        )
    }
}
