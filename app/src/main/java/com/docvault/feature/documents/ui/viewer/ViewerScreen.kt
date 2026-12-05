package com.docvault.feature.documents.ui.viewer

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.docvault.R
import com.docvault.core.designsystem.component.ZoomableBox
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.ui.components.sendAttachment
import kotlinx.coroutines.launch

/** Full-screen, in-app viewer for one attachment: zoomable image, or PDF pages in a list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ViewerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val attachment = state.attachmentOrNull()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun send(view: Boolean) {
        val target = attachment ?: return
        scope.launch {
            val uri = viewModel.shareableUri(target)
            val error = when {
                uri == null -> R.string.viewer_share_failed
                !context.sendAttachment(uri, target.mimeType, view) -> R.string.viewer_no_app
                else -> null
            }
            if (error != null) snackbarHostState.showSnackbar(context.getString(error))
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = attachment?.displayName.orEmpty(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (attachment != null) {
                        IconButton(onClick = { send(view = false) }) {
                            Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.viewer_share))
                        }
                        var menuOpen by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.viewer_open_with)) },
                                    onClick = {
                                        menuOpen = false
                                        send(view = true)
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (val s = state) {
                ViewerUiState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                ViewerUiState.NotFound -> CenteredMessage(stringResource(R.string.viewer_not_found))
                is ViewerUiState.Unreadable -> CenteredMessage(stringResource(R.string.viewer_pdf_unreadable))
                is ViewerUiState.Image -> ImageContent(s.attachment)
                is ViewerUiState.Pdf -> PdfContent(s.pageAspectRatios, viewModel::renderPage)
            }
        }
    }
}

@Composable
private fun ImageContent(attachment: Attachment) {
    ZoomableBox(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = attachment,
            contentDescription = attachment.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun PdfContent(
    pageAspectRatios: List<Float>,
    renderPage: suspend (index: Int, widthPx: Int) -> Bitmap?,
) {
    if (pageAspectRatios.isEmpty()) {
        CenteredMessage(stringResource(R.string.viewer_pdf_unreadable))
        return
    }
    val listState = rememberLazyListState()
    val currentPage by remember { derivedStateOf { listState.firstVisibleItemIndex + 1 } }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(pageAspectRatios) { index, aspectRatio ->
                PdfPage(index = index, aspectRatio = aspectRatio, renderPage = renderPage)
            }
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        ) {
            Text(
                text = stringResource(R.string.viewer_page_counter, currentPage, pageAspectRatios.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun PdfPage(
    index: Int,
    aspectRatio: Float,
    renderPage: suspend (index: Int, widthPx: Int) -> Bitmap?,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .background(Color.White),
    ) {
        val widthPx = constraints.maxWidth
        val bitmap by produceState<ImageBitmap?>(initialValue = null, index, widthPx) {
            value = renderPage(index, widthPx)?.asImageBitmap()
        }
        val page = bitmap
        if (page == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        } else {
            ZoomableBox(modifier = Modifier.fillMaxSize()) {
                Image(
                    bitmap = page,
                    contentDescription = stringResource(R.string.viewer_page_cd, index + 1),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun CenteredMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun ViewerUiState.attachmentOrNull(): Attachment? = when (this) {
    is ViewerUiState.Image -> attachment
    is ViewerUiState.Pdf -> attachment
    is ViewerUiState.Unreadable -> attachment
    ViewerUiState.Loading, ViewerUiState.NotFound -> null
}
