package com.docvault.core.designsystem.component

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.padding
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.LocalReducedMotion
import com.docvault.core.designsystem.Motion
import com.docvault.core.designsystem.PreviewSurface
import com.docvault.core.designsystem.ThemePreviews
import com.docvault.core.designsystem.numeralLarge
import com.docvault.core.designsystem.tabularNumbers

/**
 * A number that changes with an odometer roll (section 11 E): each digit that changes slides up
 * (the value grew) or down (it shrank) inside its own clipped slot while it fades; digits that stay
 * the same don't move. Use tabular figures in [style] so the slots don't jitter. Snaps with
 * "Remove animations". TalkBack reads the whole number once.
 */
@Composable
fun RollingNumber(
    value: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) {
    RollingText(text = value.toString(), modifier = modifier, style = style, color = color, rollUp = rememberRollDirection(value))
}

@Composable
fun RollingNumber(
    value: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) = RollingNumber(value.toLong(), modifier, style, color)

/** True when the latest change of [value] was an increase (the digits roll up). */
@Composable
fun rememberRollDirection(value: Long): Boolean {
    var previous by remember { mutableStateOf(value) }
    var up by remember { mutableStateOf(true) }
    if (value != previous) {
        up = value > previous
        previous = value
    }
    return up
}

/**
 * [text] whose digits roll when they change: [rollUp] picks the direction. Characters are matched
 * from the end, so "9" → "10" rolls the last digit and adds a new one in front. Non-digits (like
 * the "/" of a page counter) change without moving.
 */
@Composable
fun RollingText(
    text: String,
    rollUp: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) {
    val reduced = LocalReducedMotion.current
    Row(
        modifier = modifier.clearAndSetSemantics { this.text = AnnotatedString(text) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Digits get their own slot, keyed by position from the end (units stay units when the
        // length changes); runs of other characters are plain text.
        val length = text.length
        var index = 0
        while (index < length) {
            val fromEnd = length - 1 - index
            val char = text[index]
            if (char.isDigit()) {
                key("d$fromEnd") { Digit(char, rollUp, reduced, style, color) }
                index++
            } else {
                var runEnd = index
                while (runEnd < length && !text[runEnd].isDigit()) runEnd++
                val run = text.substring(index, runEnd)
                key("t$fromEnd") { Text(text = run, style = style, color = color, maxLines = 1) }
                index = runEnd
            }
        }
    }
}

@Composable
private fun Digit(char: Char, rollUp: Boolean, reduced: Boolean, style: TextStyle, color: Color) {
    AnimatedContent(
        targetState = char,
        transitionSpec = {
            if (reduced) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val slide = tween<IntOffset>(Motion.DURATION_MEDIUM, easing = Motion.Emphasized)
                val fade = tween<Float>(Motion.DURATION_SHORT, easing = Motion.EmphasizedDecelerate)
                (slideInVertically(slide) { if (rollUp) it else -it } + fadeIn(fade)) togetherWith
                    (slideOutVertically(slide) { if (rollUp) -it else it } + fadeOut(fade))
            }.using(SizeTransform(clip = true))
        },
        label = "digit",
    ) { shown ->
        Text(text = shown.toString(), style = style, color = color, maxLines = 1)
    }
}

@ThemePreviews
@Composable
private fun RollingNumberPreview() {
    PreviewSurface {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.space8), modifier = Modifier.padding(Dimens.space16)) {
            RollingNumber(value = 12, style = MaterialTheme.typography.numeralLarge)
            RollingText(text = "3 / 12", rollUp = true, style = MaterialTheme.typography.labelLarge.tabularNumbers())
        }
    }
}
