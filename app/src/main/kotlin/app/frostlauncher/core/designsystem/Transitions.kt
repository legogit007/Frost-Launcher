package app.frostlauncher.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Something on its way out: [shown] is still drawn until [onGone] is called. */
class Lingering<T : Any>(val shown: T?, val isLeaving: Boolean, val onGone: () -> Unit)

/**
 * Keeps the last non-null [value] after it becomes null, so what it opened can fade out. Focus
 * and state move on at once; only the picture stays behind.
 */
@Composable
fun <T : Any> rememberLingering(value: T?): Lingering<T> {
    var last by remember { mutableStateOf<T?>(null) }
    SideEffect { if (value != null) last = value }
    return Lingering(shown = value ?: last, isLeaving = value == null, onGone = { last = null })
}

/**
 * Opacity for content that is replaced in place: each new [target] fades in quickly. It never
 * starts from nothing, so moving fast through pages doesn't flicker, and the first content shows
 * at once.
 */
@Composable
fun rememberFadeIn(target: Any?): State<Float> {
    val hasShown = remember { BooleanArray(1) }
    val alpha = remember(target) { Animatable(if (hasShown[0]) CONTENT_FADE_START else 1f) }
    LaunchedEffect(alpha) {
        hasShown[0] = true
        alpha.animateTo(1f, GlassMotion.contentFadeSpec)
    }
    return alpha.asState()
}

private const val CONTENT_FADE_START = 0.3f
