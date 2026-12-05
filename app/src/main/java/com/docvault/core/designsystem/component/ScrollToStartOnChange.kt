package com.docvault.core.designsystem.component

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * Lazy lists keep their scroll position anchored to the first visible item's key. When the
 * order changes (a re-sort, or a document moving to the front) that can leave the new first
 * items off-screen. This scrolls [listState] back to the start when [key] changes, but not when
 * the screen merely returns (e.g. Back from a detail screen), so the user's position is kept.
 */
@Composable
fun ScrollToStartOnChange(listState: LazyListState, key: String) {
    var lastKey by rememberSaveable { mutableStateOf(key) }
    LaunchedEffect(key) {
        if (key != lastKey) {
            lastKey = key
            listState.scrollToItem(0)
        }
    }
}
