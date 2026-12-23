package app.frostlauncher.feature.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextOverflow
import app.frostlauncher.core.designsystem.GlassColors
import app.frostlauncher.core.designsystem.GlassMotion
import app.frostlauncher.core.designsystem.GlassTypography
import app.frostlauncher.core.designsystem.pt

/**
 * One line of Settings: a title, an optional summary under it, and an optional value at the end.
 * Focused, it fills white with dark text.
 *
 * @param onClick what Select does; null if Select does nothing (an information row).
 * @param onAdjust for a choice: Left and Right step through the choices (-1 / +1), and the value
 *   shows arrows while focused. Select steps forward when there is no [onClick].
 * @param isSelected keeps a light fill without focus, for the open category.
 */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    onAdjust: ((step: Int) -> Unit)? = null,
    isSelected: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) GlassMotion.PRESSED_ROW_SCALE else 1f,
        animationSpec = GlassMotion.reducedFocusSpring,
        label = "settingsRowScale",
    )
    val focus by animateFloatAsState(
        targetValue = if (isFocused) 1f else 0f,
        animationSpec = GlassMotion.reducedFocusSpring,
        label = "settingsRowFocus",
    )
    val amount = { focus.coerceIn(0f, 1f) }
    val content = { lerp(GlassColors.primaryLabel, GlassColors.focusedContent, amount()) }
    val secondary = { lerp(GlassColors.secondaryLabel, GlassColors.focusedSecondary, amount()) }
    val select = onClick ?: onAdjust?.let { adjust -> { adjust(1) } } ?: {}
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = RowHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RowShape)
            .drawBehind {
                if (isSelected) drawRect(Color.White.copy(alpha = SELECTED_FILL))
                drawRect(Color.White, alpha = amount())
            }
            .then(
                if (onAdjust != null) {
                    Modifier.onPreviewKeyEvent { event ->
                        val step = when (event.key) {
                            Key.DirectionLeft -> -1
                            Key.DirectionRight -> 1
                            else -> return@onPreviewKeyEvent false
                        }
                        if (event.type == KeyEventType.KeyDown) onAdjust(step)
                        true
                    }
                } else {
                    Modifier
                },
            )
            .clickable(interactionSource = interactionSource, indication = null, onClick = select)
            .padding(horizontal = 32.pt, vertical = 14.pt),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = title,
                style = GlassTypography.callout,
                color = content,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (summary != null) {
                BasicText(
                    text = summary,
                    style = GlassTypography.bodyRegular,
                    color = secondary,
                    maxLines = SUMMARY_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            Spacer(Modifier.width(ValueSpacing))
            BasicText(
                text = value,
                style = GlassTypography.callout,
                color = secondary,
                maxLines = 1,
                modifier = if (onAdjust != null) {
                    Modifier.drawBehind { drawAdjustArrows(secondary(), amount()) }
                } else {
                    Modifier
                },
            )
        }
    }
}

/**
 * An arrow on each side of a value that Left and Right change, fading in with focus. Drawn in the
 * space around the value, so the value itself never moves.
 */
private fun DrawScope.drawAdjustArrows(color: Color, amount: Float) {
    if (amount == 0f) return
    val width = ArrowWidth.toPx()
    val halfHeight = width * ARROW_HALF_HEIGHT_RATIO
    val gap = ArrowGap.toPx()

    fun arrow(tipX: Float, baseX: Float) {
        for (side in listOf(-1f, 1f)) {
            drawLine(
                color = color,
                start = Offset(baseX, center.y + side * halfHeight),
                end = Offset(tipX, center.y),
                strokeWidth = ArrowStroke.toPx(),
                cap = StrokeCap.Round,
                alpha = amount,
            )
        }
    }
    arrow(tipX = -gap - width, baseX = -gap)
    arrow(tipX = size.width + gap + width, baseX = size.width + gap)
}

/** A heading above a group of rows. */
@Composable
fun SettingsHeading(text: String, modifier: Modifier = Modifier) {
    BasicText(
        text = text,
        style = GlassTypography.bodyRegular.copy(color = GlassColors.secondaryLabel),
        modifier = modifier.padding(start = 32.pt, top = 28.pt, bottom = 8.pt),
    )
}

/** Cycles [step] places through [values] from [current], wrapping at either end. */
internal fun <T> List<T>.cycle(current: T, step: Int): T {
    val index = indexOf(current).coerceAtLeast(0)
    return this[Math.floorMod(index + step, size)]
}

private val RowHeight = 84.pt
private val RowShape = RoundedCornerShape(42.pt)
private const val SELECTED_FILL = 0.16f

/** Enough for the longest description at the narrowest width (Settings in Quick Settings). */
private const val SUMMARY_LINES = 7

/** Room for the left arrow; the right one sits in the row's own end padding. */
private val ValueSpacing = 36.pt
private val ArrowWidth = 7.pt
private val ArrowGap = 11.pt
private val ArrowStroke = 3.pt
private const val ARROW_HALF_HEIGHT_RATIO = 1.1f
