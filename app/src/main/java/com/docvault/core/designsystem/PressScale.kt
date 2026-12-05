package com.docvault.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How far a pressed card / tile / pill shrinks (section 11, rule 8). */
const val PRESSED_SCALE = 0.97f

/**
 * "Touch feels physical" (section 11, rule 8): the element shrinks to [pressedScale] while
 * [interactionSource] is pressed and springs back ([Motion.feedbackSpring]) on release.
 *
 * Pass the same interaction source the clickable uses (`Card(onClick, interactionSource = …)`,
 * `Surface(onClick, interactionSource = …)` or `Modifier.clickable(interactionSource, …)`).
 * Only the graphics layer changes: no recomposition or relayout per frame. Snaps when
 * "Remove animations" is on ([LocalReducedMotion]).
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = PRESSED_SCALE,
): Modifier = this then PressScaleElement(interactionSource, pressedScale)

private data class PressScaleElement(
    val interactionSource: InteractionSource,
    val pressedScale: Float,
) : ModifierNodeElement<PressScaleNode>() {
    override fun create() = PressScaleNode(interactionSource, pressedScale)

    override fun update(node: PressScaleNode) {
        node.update(interactionSource, pressedScale)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pressScale"
        properties["pressedScale"] = pressedScale
    }
}

private class PressScaleNode(
    private var interactionSource: InteractionSource,
    private var pressedScale: Float,
) : Modifier.Node(), LayoutModifierNode, CompositionLocalConsumerModifierNode {

    private val scale = Animatable(1f)
    private var collectJob: Job? = null

    override fun onAttach() {
        collectPresses()
    }

    fun update(source: InteractionSource, scaleWhenPressed: Float) {
        pressedScale = scaleWhenPressed
        if (source != interactionSource) {
            interactionSource = source
            if (isAttached) collectPresses()
        }
    }

    private fun collectPresses() {
        collectJob?.cancel()
        collectJob = coroutineScope.launch {
            val presses = mutableListOf<PressInteraction.Press>()
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> presses += interaction
                    is PressInteraction.Release -> presses -= interaction.press
                    is PressInteraction.Cancel -> presses -= interaction.press
                }
                val target = if (presses.isEmpty()) 1f else pressedScale
                if (scale.targetValue != target) {
                    launch {
                        if (currentValueOf(LocalReducedMotion)) {
                            scale.snapTo(target)
                        } else {
                            scale.animateTo(target, Motion.feedbackSpring())
                        }
                    }
                }
            }
        }
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            // Read in the layer block: a new scale only redraws the layer.
            placeable.placeWithLayer(0, 0) {
                scaleX = scale.value
                scaleY = scale.value
            }
        }
    }
}
