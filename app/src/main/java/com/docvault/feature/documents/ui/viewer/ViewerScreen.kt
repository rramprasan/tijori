package com.docvault.feature.documents.ui.viewer

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.content.Context
import android.graphics.Bitmap
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.SharedKeys
import com.docvault.core.designsystem.sharedContainer
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.component.BackButton
import com.docvault.core.designsystem.component.DocVaultSnackbarHost
import com.docvault.core.designsystem.component.ImmersiveSystemBars
import com.docvault.core.designsystem.component.LightSystemBarIcons
import com.docvault.core.designsystem.component.LoadingContent
import com.docvault.core.designsystem.component.RollingText
import com.docvault.core.designsystem.component.SkeletonDefaults
import com.docvault.core.designsystem.component.ViewerSkeleton
import com.docvault.core.designsystem.component.rememberRollDirection
import com.docvault.core.designsystem.component.skeleton
import com.docvault.core.designsystem.component.SnackbarKind
import com.docvault.core.designsystem.component.ZoomableBox
import com.docvault.core.designsystem.component.showSnackbar
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.feature.documents.domain.Attachment
import com.docvault.feature.documents.ui.components.sendAttachment
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long the chrome stays after it was shown, before it fades away. */
private const val CHROME_TIMEOUT_MS = 3_000L

/** The viewer's own colors: true black behind the pages in both themes, light chrome on it. */
private val ViewerBackground = Color.Black
private val ViewerOnBackground = Color.White

/** Corner radius of the attachment previews the viewer grows out of. */
private val PreviewCorner = 16.dp

/**
 * Full-screen, in-app viewer for one attachment (section 11, group B): zoomable image, or PDF
 * pages in a list, on true black in both themes. The chrome (top bar and the `x / n` page pill)
 * fades out after 3 s and comes back on a tap, and the system bars hide with it. With TalkBack
 * on the chrome stays, so its buttons are always reachable.
 */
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
    val resources = LocalResources.current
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
            if (error != null) snackbarHostState.showSnackbar(resources.getString(error), SnackbarKind.WARNING)
        }
    }

    val hasContent = state is ViewerUiState.Image || state is ViewerUiState.Pdf
    val keepChrome = remember(context) { context.isTouchExplorationEnabled() }
    var chromeShown by rememberSaveable { mutableStateOf(true) }
    var menuOpen by remember { mutableStateOf(false) }
    val chromeVisible = chromeShown || !hasContent || keepChrome
    val toggleChrome = { chromeShown = !chromeShown }
    LaunchedEffect(chromeShown, hasContent, keepChrome, menuOpen) {
        if (chromeShown && hasContent && !keepChrome && !menuOpen) {
            delay(CHROME_TIMEOUT_MS)
            chromeShown = false
        }
    }

    LightSystemBarIcons()
    ImmersiveSystemBars(hidden = !chromeVisible)

    val pdfListState = rememberLazyListState()
    Box(
        modifier = modifier
            // Grows out of the attachment preview on the document page (section 11, D3).
            .sharedContainer(SharedKeys.attachment(viewModel.attachmentId), cornerRadius = 0.dp, otherCornerRadius = PreviewCorner)
            .fillMaxSize()
            .background(ViewerBackground)
            .pointerInput(Unit) { detectTapGestures(onTap = { toggleChrome() }) },
    ) {
        // Nothing for 200 ms, then a page-shaped skeleton on black; the file cross-fades in.
        LoadingContent(
            loading = state == ViewerUiState.Loading,
            skeleton = { ViewerSkeleton() },
            skeletonColors = SkeletonDefaults.OnBlack,
            modifier = Modifier.fillMaxSize(),
        ) {
            when (val s = state) {
                ViewerUiState.Loading -> Unit
                ViewerUiState.NotFound -> CenteredMessage(stringResource(R.string.viewer_not_found))
                is ViewerUiState.Unreadable -> CenteredMessage(stringResource(R.string.viewer_pdf_unreadable))
                is ViewerUiState.Image -> ImageContent(s.attachment, onTap = toggleChrome)
                is ViewerUiState.Pdf -> PdfContent(s.pageAspectRatios, viewModel::renderPage, pdfListState, onTap = toggleChrome)
            }
        }

        val reducedMotion = LocalReducedMotion.current
        val enter = fadeIn(Motion.tween(reducedMotion, Motion.DURATION_MEDIUM, Motion.EmphasizedDecelerate))
        val exit = fadeOut(Motion.tween(reducedMotion, Motion.DURATION_MEDIUM, Motion.EmphasizedAccelerate))
        AnimatedVisibility(
            visible = chromeVisible,
            enter = enter,
            exit = exit,
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ViewerTopBar(
                title = attachment?.displayName.orEmpty(),
                showActions = attachment != null,
                menuOpen = menuOpen,
                onMenuOpenChange = { menuOpen = it },
                onBack = onBack,
                onShare = { send(view = false) },
                onOpenWith = { send(view = true) },
            )
        }
        val pdf = state as? ViewerUiState.Pdf
        if (pdf != null && pdf.pageAspectRatios.isNotEmpty()) {
            val currentPage by remember { derivedStateOf { pdfListState.firstVisibleItemIndex + 1 } }
            AnimatedVisibility(
                visible = chromeVisible,
                enter = enter,
                exit = exit,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(Dimens.space16),
            ) {
                PagePill(page = currentPage, pageCount = pdf.pageAspectRatios.size)
            }
        }
        DocVaultSnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
    }
}

/** Back, the file name, Share and "Open with", in white on a soft black gradient. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewerTopBar(
    title: String,
    showActions: Boolean,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onOpenWith: () -> Unit,
) {
    TopAppBar(
        title = { Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { BackButton(onBack) },
        actions = {
            if (showActions) {
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.viewer_share))
                }
                Box {
                    IconButton(onClick = { onMenuOpenChange(true) }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenuOpenChange(false) }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.viewer_open_with)) },
                            onClick = {
                                onMenuOpenChange(false)
                                onOpenWith()
                            },
                        )
                    }
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            titleContentColor = ViewerOnBackground,
            navigationIconContentColor = ViewerOnBackground,
            actionIconContentColor = ViewerOnBackground,
        ),
        modifier = Modifier.background(
            Brush.verticalGradient(listOf(ViewerBackground.copy(alpha = 0.72f), Color.Transparent)),
        ),
    )
}

/** "3 / 12" in tabular figures; TalkBack reads "Page 3 of 12". */
@Composable
private fun PagePill(page: Int, pageCount: Int, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.viewer_page_counter, page, pageCount)
    Surface(
        shape = CircleShape,
        color = Color(0xFF1E1E1E).copy(alpha = 0.88f),
        contentColor = ViewerOnBackground,
        modifier = modifier.semantics {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        },
    ) {
        // The page number rolls up / down as pages scroll by (section 11 E); TalkBack uses the description.
        RollingText(
            text = stringResource(R.string.viewer_page_pill, page, pageCount),
            rollUp = rememberRollDirection(page.toLong()),
            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
            modifier = Modifier
                .clearAndSetSemantics {}
                .padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun ImageContent(attachment: Attachment, onTap: () -> Unit) {
    ZoomableBox(modifier = Modifier.fillMaxSize(), onTap = onTap) {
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
    listState: LazyListState,
    onTap: () -> Unit,
) {
    if (pageAspectRatios.isEmpty()) {
        CenteredMessage(stringResource(R.string.viewer_pdf_unreadable))
        return
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(pageAspectRatios) { index, aspectRatio ->
            PdfPage(index = index, aspectRatio = aspectRatio, renderPage = renderPage, onTap = onTap)
        }
    }
}

@Composable
private fun PdfPage(
    index: Int,
    aspectRatio: Float,
    renderPage: suspend (index: Int, widthPx: Int) -> Bitmap?,
    onTap: () -> Unit,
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
        // A white page while it renders; after 200 ms a soft shimmer crosses it, then the page fades in.
        LoadingContent(
            loading = bitmap == null,
            skeleton = { Box(Modifier.fillMaxSize().skeleton(RectangleShape)) },
            skeletonColors = SkeletonDefaults.OnPaper,
            modifier = Modifier.fillMaxSize(),
        ) {
            bitmap?.let { page ->
                ZoomableBox(modifier = Modifier.fillMaxSize(), onTap = onTap) {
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
}

@Composable
private fun CenteredMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = ViewerOnBackground.copy(alpha = 0.8f),
        )
    }
}

private fun Context.isTouchExplorationEnabled(): Boolean =
    (getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager)?.isTouchExplorationEnabled == true

private fun ViewerUiState.attachmentOrNull(): Attachment? = when (this) {
    is ViewerUiState.Image -> attachment
    is ViewerUiState.Pdf -> attachment
    is ViewerUiState.Unreadable -> attachment
    ViewerUiState.Loading, ViewerUiState.NotFound -> null
}

@ThemePreviews
@Composable
private fun ViewerChromePreview() {
    PreviewSurface {
        Column(Modifier.background(ViewerBackground).padding(bottom = Dimens.space16)) {
            ViewerTopBar(
                title = "Policy schedule 2026.pdf",
                showActions = true,
                menuOpen = false,
                onMenuOpenChange = {},
                onBack = {},
                onShare = {},
                onOpenWith = {},
            )
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { PagePill(page = 3, pageCount = 12) }
        }
    }
}
