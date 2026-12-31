package com.streamline.cinema.ui.splash

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import android.provider.Settings
import com.streamline.cinema.ui.isActivateKey
import kotlinx.coroutines.delay

/**
 * Start screen drawn entirely in Compose: the brand tile wipes in, the play
 * glyph is revealed left to right, a glint crosses the tile, then the wordmark
 * rises under it. Timing lives in [SplashTimeline]; this file only renders a
 * sampled [SplashTimeline.Frame].
 */
@Composable
fun SplashScreen(onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var elapsedMs by remember { mutableLongStateOf(0L) }
    val finish by rememberUpdatedState(onFinished)
    val focusRequester = remember { FocusRequester() }
    val reduceMotion = remember {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
        if (reduceMotion) {
            delay(100)
            finish()
            return@LaunchedEffect
        }
        val startedAt = withFrameNanos { it }
        var elapsed = 0L
        while (elapsed < SplashTimeline.TOTAL_MS) {
            withFrameNanos { now ->
                elapsed = (now - startedAt) / 1_000_000L
                elapsedMs = elapsed
            }
        }
        finish()
    }

    val frame = SplashTimeline.frame(elapsedMs)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (isActivateKey(event.key) || event.key == Key.Back)
                ) {
                    finish()
                    true
                } else {
                    false
                }
            }
            .semantics { invisibleToUser() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.offset(y = (-14).dp)
        ) {
            SplashTile(frame)
            Spacer(Modifier.height(26.dp))
            Text(
                text = "STREAMLINE",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = frame.wordmarkAlpha),
                fontSize = 36.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.offset(y = (frame.wordmarkRise * 12f).dp)
            )
            Text(
                text = "CINEMA",
                color = MaterialTheme.colorScheme.primary.copy(alpha = frame.subtitleAlpha),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.offset(y = (frame.subtitleRise * 10f).dp)
            )
            Spacer(Modifier.height(22.dp))
            Box(
                modifier = Modifier
                    .width(220.dp)
                    .height(2.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .width(220.dp * frame.rule)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.9f))
                )
            }
        }
    }
}

@Composable
private fun SplashTile(frame: SplashTimeline.Frame) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    Canvas(
        Modifier
            .size(104.dp)
            .graphicsLayer {
                scaleX = frame.tileScale
                scaleY = frame.tileScale
                alpha = frame.tileAlpha
            }
    ) {
        val w = size.width
        val h = size.height
        val radius = CornerRadius(w * 0.2f)
        drawRoundRect(color = primaryColor, cornerRadius = radius)
        clipPath(Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, w, h), radius)) }) {
            if (frame.glyph > 0f) {
                val glyphPath = Path().apply {
                    moveTo(w * 0.36f, h * 0.26f)
                    lineTo(w * 0.72f, h * 0.5f)
                    lineTo(w * 0.36f, h * 0.74f)
                    close()
                }
                // The play mark is wiped in from its left edge instead of fading.
                clipRect(right = w * lerp(0.36f, 0.72f, frame.glyph)) {
                    drawPath(glyphPath, onPrimaryColor)
                }
            }
            if (frame.sweep >= 0f) {
                val band = w * 0.7f
                val left = -band + (w + band * 2f) * frame.sweep
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.5f),
                            Color.Transparent
                        ),
                        startX = left,
                        endX = left + band
                    ),
                    topLeft = Offset.Zero,
                    size = Size(w, h)
                )
            }
        }
    }
}
