package com.docvault.feature.onboarding.ui

import androidx.compose.runtime.getValue
import android.content.res.Configuration
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.docvault.R
import com.docvault.core.designsystem.LocalBrandColors
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.feature.reminders.ui.rememberNotificationAccess
import kotlinx.coroutines.launch

private const val PAGE_COUNT = 3

/**
 * Shown once, on first launch: what Tijori does, the offline promise, and notifications
 * (with the permission request on Android 13+). "Skip" or "Get started" finish it.
 */
@Composable
fun OnboardingScreen(
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val pagerState = rememberPagerState(pageCount = { PAGE_COUNT })
    val scope = rememberCoroutineScope()
    val permissionAsked by viewModel.notificationPermissionAsked.collectAsStateWithLifecycle()
    val notificationAccess = rememberNotificationAccess(permissionAsked, viewModel::onNotificationPermissionAsked)
    val lastPage = pagerState.currentPage == PAGE_COUNT - 1
    val reduced = LocalReducedMotion.current

    // Back goes to the previous page; on the first page it leaves the app as usual.
    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
    }

    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.End) {
                if (!lastPage) {
                    TextButton(onClick = viewModel::complete) { Text(stringResource(R.string.onboarding_skip)) }
                } else {
                    // Keeps the pages at the same height on every step.
                    Spacer(Modifier.height(48.dp))
                }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) { page ->
                // The illustration moves at half the swipe (section 11 E): read in its layer only.
                val parallax = Modifier.graphicsLayer {
                    val offset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                    translationX = offset * pagerState.layoutInfo.pageSize * PARALLAX
                }
                when (page) {
                    0 -> OnboardingPage(
                        icon = painterResource(R.drawable.ic_launcher_foreground),
                        iconBackground = colorResource(R.color.ic_launcher_background),
                        iconTint = Color.Unspecified,
                        iconSize = 144,
                        illustrationModifier = parallax,
                        title = stringResource(R.string.onboarding_welcome_title, stringResource(R.string.app_name)),
                        body = stringResource(R.string.onboarding_welcome_body),
                    )
                    1 -> OnboardingPage(
                        icon = painterResource(R.drawable.ic_offline),
                        illustrationModifier = parallax,
                        title = stringResource(R.string.onboarding_offline_title),
                        body = stringResource(R.string.onboarding_offline_body),
                    )
                    else -> OnboardingPage(
                        icon = rememberVectorPainter(Icons.Outlined.Notifications),
                        illustrationModifier = parallax,
                        title = stringResource(R.string.onboarding_reminders_title),
                        body = stringResource(R.string.onboarding_reminders_body),
                    ) {
                        when {
                            notificationAccess.canPost -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = stringResource(R.string.onboarding_notifications_on),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                                FilledTonalButton(onClick = notificationAccess::turnOn) {
                                    Text(stringResource(R.string.onboarding_allow_notifications))
                                }
                            // Android 12 and lower: notifications were switched off in system settings.
                            else -> FilledTonalButton(onClick = notificationAccess::turnOn) {
                                Text(stringResource(R.string.onboarding_turn_on_notifications))
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PageIndicator(current = pagerState.currentPage, count = PAGE_COUNT, modifier = Modifier.weight(1f))
                // "Next" morphs into "Get started": the width follows and the label cross-fades.
                Button(
                    onClick = {
                        if (lastPage) {
                            viewModel.complete()
                        } else {
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    },
                    modifier = Modifier.animateContentSize(Motion.tween(reduced, Motion.DURATION_MEDIUM)),
                ) {
                    AnimatedContent(
                        targetState = lastPage,
                        transitionSpec = {
                            if (reduced) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                                fadeIn(Motion.tween(false, Motion.DURATION_SHORT, Motion.EmphasizedDecelerate, Motion.DURATION_XSHORT)) togetherWith
                                    fadeOut(Motion.tween(false, Motion.DURATION_XSHORT, Motion.EmphasizedAccelerate)) using
                                    SizeTransform(clip = false) { _, _ -> Motion.tween(false, Motion.DURATION_MEDIUM) }
                            }
                        },
                        label = "onboarding button",
                    ) { last ->
                        Text(stringResource(if (last) R.string.onboarding_get_started else R.string.onboarding_next))
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingPage(
    icon: Painter,
    title: String,
    body: String,
    iconBackground: Color = MaterialTheme.colorScheme.primaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    iconSize: Int = 56,
    illustrationModifier: Modifier = Modifier,
    extra: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = illustrationModifier
                .size(144.dp)
                .clip(CircleShape)
                .background(iconBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painter = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(iconSize.dp))
        }
        Spacer(Modifier.height(32.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (extra != null) {
            Spacer(Modifier.height(24.dp))
            extra()
        }
    }
}

/**
 * Dots; the current one widens into a emerald pill (section 11, rule 1: an onboarding brand
 * moment). TalkBack reads "Page 2 of 3".
 */
@Composable
private fun PageIndicator(current: Int, count: Int, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.onboarding_page_of, current + 1, count)
    val reduced = LocalReducedMotion.current
    Row(
        modifier = modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) { index ->
            val selected = index == current
            val width by animateDpAsState(
                targetValue = if (selected) IndicatorPillWidth else IndicatorDot,
                animationSpec = Motion.tween(reduced, Motion.DURATION_MEDIUM),
                label = "indicator width",
            )
            val color by animateColorAsState(
                targetValue = if (selected) LocalBrandColors.current.signature else MaterialTheme.colorScheme.outlineVariant,
                animationSpec = Motion.tween(reduced, Motion.DURATION_MEDIUM),
                label = "indicator color",
            )
            Box(
                Modifier
                    .size(width = width, height = IndicatorDot)
                    .clip(CircleShape)
                    .drawBehind { drawRect(color) },
            )
        }
    }
}

/** The illustration moves at this fraction of the swipe. */
private const val PARALLAX = 0.5f

private val IndicatorDot = 8.dp
private val IndicatorPillWidth = 24.dp

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, fontScale = 1.5f)
@Composable
private fun PageIndicatorPreview() {
    PreviewSurface {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PageIndicator(current = 0, count = PAGE_COUNT)
            PageIndicator(current = 2, count = PAGE_COUNT)
        }
    }
}
