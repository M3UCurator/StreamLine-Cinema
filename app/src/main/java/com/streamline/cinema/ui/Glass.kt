package com.streamline.cinema.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer

private val DefaultGlassShape = RoundedCornerShape(CinemaDimens.CardRadius)
@Composable
private fun backdropBrush() = Brush.verticalGradient(
    listOf(MaterialTheme.colorScheme.surfaceContainerLowest, MaterialTheme.colorScheme.background),
    endY = 720f
)

/**
 * Glass material tokens. Surfaces stay inside a tight 10–40% opacity band so a
 * panel still reads as a solid object over artwork.
 *
 * Focus is not a material: it is the shared primitive in FocusSystem.kt — a
 * proportional grow, a lightened fill and a 2 dp warm ring. Nothing here draws
 * a separate underline or glow.
 */
/**
 * Frosted sheet: base tint, vertical sheen, optional accent wash, then the
 * focus primitive (grow + filled lift + warm ring). Use on panels, dialogs,
 * rows and pills.
 */
fun Modifier.glassSurface(
    shape: RoundedCornerShape = DefaultGlassShape,
    focused: Boolean = false,
    base: Color = Color(0xFF0B0F16).copy(alpha = 0.62f),
    tint: Color = Color.Transparent,
    indicator: Boolean = true,
    sheen: Float = 1f,
    scale: FocusScale = FocusScale.NONE,
    lift: Float = FocusTokens.FillLift
): Modifier = composed {
    val amount = rememberFocusAmount(focused = focused && indicator)
    val focusRingColor = MaterialTheme.colorScheme.primary
    val sheenBrush = remember(sheen) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.12f * sheen),
            0.45f to Color.White.copy(alpha = 0.02f * sheen),
            1f to Color.Black.copy(alpha = 0.10f * sheen)
        )
    }
    Modifier
        // The scale layer wraps the clip: growth has to happen outside the
        // rounded bounds or the clip would eat every visible millimetre. A
        // surface that never scales gets no layer at all — each one is an
        // offscreen buffer, and a rail can show twenty of them at once.
        .then(
            if (scale == FocusScale.NONE) Modifier else Modifier.graphicsLayer {
                val growth = 1f + (scale.factor - 1f) * amount.value
                scaleX = growth
                scaleY = growth
            }
        )
        .clip(shape)
        .drawBehind {
            drawRect(base)
            drawRect(sheenBrush)
            if (tint.alpha > 0f) drawRect(tint)
            if (amount.value > 0.01f) {
                drawRect(Color.White.copy(alpha = lift * amount.value))
                drawRect(Color.White.copy(alpha = 0.08f))
            }
        }
        .drawWithContent {
            drawContent()
            drawFocusRing(shape, amount.value, focusRingColor)
        }
}

/**
 * Edge treatment for surfaces whose fill is an image (posters, stills, video
 * frames): the same focus primitive without the sheet fill. The image lifts by
 * a quiet 4% so the ring never floats on a surface that ignored focus.
 */
fun Modifier.glassFrame(
    shape: RoundedCornerShape = DefaultGlassShape,
    focused: Boolean = false,
    indicator: Boolean = true,
    scale: FocusScale = FocusScale.NONE
): Modifier = composed {
    val amount = rememberFocusAmount(focused = focused && indicator)
    val focusRingColor = MaterialTheme.colorScheme.primary
    Modifier
        .then(
            if (scale == FocusScale.NONE) Modifier else Modifier.graphicsLayer {
                val growth = 1f + (scale.factor - 1f) * amount.value
                scaleX = growth
                scaleY = growth
            }
        )
        .clip(shape)
        .drawWithContent {
            drawContent()
            if (amount.value > 0.01f) {
                drawRect(Color.White.copy(alpha = FocusTokens.MediaLift * amount.value))
                drawFocusRing(shape, amount.value, focusRingColor)
            }
        }
}

/** Static edge for imagery that must keep its artwork untouched. */
fun Modifier.glassEdge(shape: RoundedCornerShape, focused: Boolean = false): Modifier = composed {
    val amount = rememberFocusAmount(focused)
    val focusRingColor = MaterialTheme.colorScheme.primary
    Modifier
        .clip(shape)
        .drawWithContent {
            drawContent()
            drawRect(Color.White.copy(alpha = 0.08f))
            drawFocusRing(shape, amount.value, focusRingColor)
        }
}

/**
 * Static backdrop: flat ink with a faint lift at the top edge. Posters and
 * stills carry the colour, so no wash competes with them.
 */
@Composable
fun AmbientGlassBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .background(backdropBrush())
    )
}

/**
 * Solid Material surface for ordinary content: solid fill, clip, focus scaling
 * and focus ring. Keeps the same call shape as glassSurface so call sites can
 * migrate without changing arguments; glass sheen is dropped.
 */
fun Modifier.solidSurface(
    shape: RoundedCornerShape = DefaultGlassShape,
    focused: Boolean = false,
    base: Color = Color(0xFF181C27),
    tint: Color = Color.Transparent,
    indicator: Boolean = true,
    scale: FocusScale = FocusScale.NONE,
    lift: Float = FocusTokens.FillLift
): Modifier = composed {
    val amount = rememberFocusAmount(focused = focused && indicator)
    val focusRingColor = MaterialTheme.colorScheme.primary
    Modifier
        .then(
            if (scale == FocusScale.NONE) Modifier else Modifier.graphicsLayer {
                val growth = 1f + (scale.factor - 1f) * amount.value
                scaleX = growth
                scaleY = growth
            }
        )
        .clip(shape)
        .background(base)
        .drawBehind {
            if (tint.alpha > 0f) drawRect(tint)
        }
        .drawWithContent {
            drawContent()
            if (indicator && amount.value > 0.01f) {
                drawRect(Color.White.copy(alpha = lift * amount.value))
                drawFocusRing(shape, amount.value, focusRingColor)
            }
        }
}
