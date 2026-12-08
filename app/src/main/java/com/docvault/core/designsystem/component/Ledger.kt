package com.docvault.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.docvault.core.designsystem.Dimens
import java.util.Locale

/**
 * Where text starts inside a ledger form: the inner start padding of a Material [TextField], so
 * section labels, rows and the typed text all line up on one edge (section 16, Ledger).
 */
val LedgerInset = 16.dp

/**
 * A ledger section label (section 16): small letter-spaced capitals in `onSurfaceVariant`, like the
 * headings of a statement, with optional [actions] at the end ("Fill all", a close button).
 * TalkBack reads the title as written, not spelled out.
 */
@Composable
fun LedgerLabel(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget)
            .padding(start = LedgerInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.4.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).semantics {
                heading()
                contentDescription = title
            },
        )
        actions()
    }
}

/**
 * A ledger section: a [LedgerLabel] and its rows straight on the page — no filled box; each field's
 * underline is the rule between lines.
 */
@Composable
fun LedgerSection(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        LedgerLabel(title = title, actions = actions)
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4), content = content)
    }
}

/**
 * Text fields written on a ledger line: no fill, a hairline `outlineVariant` underline that turns
 * into the primary color while typing.
 */
@Composable
fun ledgerFieldColors(): TextFieldColors = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    disabledContainerColor = Color.Transparent,
    errorContainerColor = Color.Transparent,
    unfocusedIndicatorColor = MaterialTheme.colorScheme.outlineVariant,
)
