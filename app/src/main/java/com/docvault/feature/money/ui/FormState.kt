package com.docvault.feature.money.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.Flow

/**
 * What a sheet's text fields show and change. A flow hands a typed letter back one step later, and
 * fast typing then loses or swaps letters; Compose state has it at once. [flow] is for the rest of
 * the sheet, which is worked out from it.
 */
internal class FormState<T>(initial: T) {
    var value: T by mutableStateOf(initial)

    val flow: Flow<T> = snapshotFlow { value }

    inline fun update(transform: (T) -> T) {
        value = transform(value)
    }
}
