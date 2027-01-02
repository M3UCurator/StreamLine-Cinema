package com.streamline.cinema.ui.player

import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import com.streamline.cinema.ui.TvButton
import com.streamline.cinema.ui.TvButtonStyle
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.streamline.cinema.ui.CinemaDimens
import com.streamline.cinema.ui.FocusScale
import com.streamline.cinema.ui.focusOnPointerPress
import com.streamline.cinema.ui.glassSurface
import com.streamline.cinema.ui.solidSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val OsdTopScrim = Brush.verticalGradient(
    listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
)
private val OsdBottomScrim = Brush.verticalGradient(
    listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
)
private val OsdPillShape = RoundedCornerShape(CinemaDimens.PillRadius)
private val OsdMenuRowShape = RoundedCornerShape(CinemaDimens.RowRadius)
private val OsdInfoRowShape = RoundedCornerShape(CinemaDimens.RowRadius)
private const val OSD_FOCUS_ATTEMPTS = 4
private const val OSD_FOCUS_RETRY_MS = 80L

/** The three focus zones of the OSD. Live skips [BOTTOM] when nothing there is focusable. */
internal enum class OsdZone { TOP, CENTER, BOTTOM, SKIP }

/**
 * Minimal OSD model, owned by the player screen.
 *
 * [visible], [isOverflowOpen], [locked] and [qualityBadge] change at UI pace.
 * [positionMs], [bufferedMs] and [durationMs] are VOD only: the bottom bar is
 * the only writer and the only reader, so a running playhead never recomposes
 * the top bar, transport row, overflow menu or video surface.
 */
@Stable
internal class PlayerOsdState(val isLive: Boolean) {
    var visible by mutableStateOf(true)
    var isOverflowOpen by mutableStateOf(false)
    var locked by mutableStateOf(false)
    var qualityBadge by mutableStateOf("AUTO")
    var positionMs by mutableLongStateOf(0L)
    var bufferedMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    /** Bumped to pull focus back into the overflow menu after a dialog closes. */
    var overflowFocusTick by mutableIntStateOf(0)
}

/**
 * One overflow-menu row. The player builds the list inside a composable lambda
 * that is only called while the menu is open, so closed-menu state stays cold.
 */
internal class OsdOverflowItem(
    val glyph: PlayerGlyph,
    val label: String,
    val value: String? = null,
    val closesMenu: Boolean = false,
    val testTag: String? = null,
    val section: String? = null,
    val onSelect: () -> Unit
)

/**
 * Minimal three-zone player OSD: top bar (back, title, quality, CC, lock, overflow),
 * centre transport (VOD skip/prev/next or Live channel surf) and bottom bar
 * (VOD scrub or Live badge and program). It is composed only while visible, so
 * hiding it unmounts every node, including the overflow menu.
 */
@Composable
internal fun PlayerOsd(
    state: PlayerOsdState,
    player: Player?,
    title: String,
    isPlaying: Boolean,
    controlsEnabled: Boolean,
    seekEnabled: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    nextHighlight: Boolean,
    skipLabel: String?,
    qualityShown: Boolean,
    qualityClickable: Boolean,
    subtitlesOn: Boolean,
    aspectRatioLabel: String,
    liveNowTitle: (Long) -> String?,
    liveChannelName: String,
    liveChannelNumber: Int?,
    isScrubbing: Boolean,
    scrubFraction: Float,
    backFocus: FocusRequester,
    playFocus: FocusRequester,
    seekFocus: FocusRequester,
    skipFocus: FocusRequester,
    moreFocus: FocusRequester,
    onZoneFocused: (OsdZone) -> Unit,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onQualityOptions: () -> Unit,
    onQuality: () -> Unit,
    onToggleSubtitles: () -> Unit,
    onSubtitlesOptions: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onLock: () -> Unit,
    onOpenOverflow: () -> Unit,
    onOpenChannels: (() -> Unit)? = null,
    channelsFocus: FocusRequester,
    onCloseOverflow: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRewind: () -> Unit,
    onForward: () -> Unit,
    onSkipSegment: () -> Unit,
    onScrubStart: () -> Unit,
    onScrub: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
    onSeekRelative: (Long) -> Unit,
    overflowItems: @Composable () -> List<OsdOverflowItem>,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxSize()) {
        // Tapping the empty picture area dismisses the OSD.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
        )
        // Light top edge gradient only.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(140.dp)
                .background(OsdTopScrim)
        )
        OsdTopBar(
            title = title,
            qualityBadge = state.qualityBadge,
            qualityShown = qualityShown,
            qualityClickable = qualityClickable,
            subtitlesOn = subtitlesOn,
            aspectRatioLabel = aspectRatioLabel,
            backFocus = backFocus,
            moreFocus = moreFocus,
            onZoneFocused = onZoneFocused,
            onBack = onBack,
            onQualityOptions = onQualityOptions,
            onQuality = onQuality,
            onToggleSubtitles = onToggleSubtitles,
            onSubtitlesOptions = onSubtitlesOptions,
            onCycleAspectRatio = onCycleAspectRatio,
            onLock = onLock,
            onOpenOverflow = onOpenOverflow,
            modifier = Modifier.align(Alignment.TopCenter)
        )
        OsdTransportRow(
            isLive = state.isLive,
            isPlaying = isPlaying,
            controlsEnabled = controlsEnabled,
            previousEnabled = previousEnabled,
            nextEnabled = nextEnabled,
            nextHighlight = nextHighlight,
            playFocus = playFocus,
            onZoneFocused = onZoneFocused,
            onPlayPause = onPlayPause,
            onPrevious = onPrevious,
            onNext = onNext,
            onRewind = onRewind,
            onForward = onForward,
            modifier = Modifier.align(Alignment.Center)
        )
        OsdBottomBar(
            state = state,
            player = player,
            isScrubbing = isScrubbing,
            scrubFraction = scrubFraction,
            seekEnabled = seekEnabled,
            seekFocus = seekFocus,
            liveNowTitle = liveNowTitle,
            liveChannelName = liveChannelName,
            liveChannelNumber = liveChannelNumber,
            channelsFocus = channelsFocus,
            onOpenChannels = onOpenChannels,
            onZoneFocused = onZoneFocused,
            onScrubStart = onScrubStart,
            onScrub = onScrub,
            onScrubEnd = onScrubEnd,
            onSeekRelative = onSeekRelative,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
        if (!state.isLive && skipLabel != null) {
            OsdSkipPill(
                text = skipLabel,
                focusRequester = skipFocus,
                onFocusChange = { focused -> if (focused) onZoneFocused(OsdZone.SKIP) },
                onClick = onSkipSegment,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 64.dp, bottom = 118.dp)
            )
        }
        if (state.isOverflowOpen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .pointerInput(Unit) { detectTapGestures { onCloseOverflow() } }
            )
            OsdOverflowMenu(
                items = overflowItems(),
                focusTick = state.overflowFocusTick,
                onClose = onCloseOverflow,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 78.dp, end = 24.dp)
            )
        }
    }
}

@Composable
private fun OsdTopBar(
    title: String,
    qualityBadge: String,
    qualityShown: Boolean,
    qualityClickable: Boolean,
    subtitlesOn: Boolean,
    aspectRatioLabel: String,
    backFocus: FocusRequester,
    moreFocus: FocusRequester,
    onZoneFocused: (OsdZone) -> Unit,
    onBack: () -> Unit,
    onQualityOptions: () -> Unit,
    onQuality: () -> Unit,
    onToggleSubtitles: () -> Unit,
    onSubtitlesOptions: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onLock: () -> Unit,
    onOpenOverflow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val qualityFocus = remember { FocusRequester() }
    val aspectFocus = remember { FocusRequester() }
    val subtitlesFocus = remember { FocusRequester() }
    val lockFocus = remember { FocusRequester() }
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = 30.dp, end = 30.dp, top = 18.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OsdTopButton(
            glyph = PlayerGlyph.BACK,
            label = "Back",
            focusRequester = backFocus,
            leftTarget = backFocus,
            rightTarget = if (qualityShown && qualityClickable) qualityFocus else aspectFocus,
            onZoneFocused = onZoneFocused,
            onClick = onBack
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(16.dp))
        if (qualityShown) {
            if (qualityClickable) {
                // OK cycles the quality tier; hold OK opens the full quality
                // panel with the individual video track picker.
                OsdQualityChip(
                    text = qualityBadge,
                    focusRequester = qualityFocus,
                    leftTarget = backFocus,
                    rightTarget = aspectFocus,
                    onZoneFocused = onZoneFocused,
                    onLongClick = onQualityOptions,
                    onClick = onQuality
                )
            } else {
                Box(
                    Modifier
                        .background(Color.White.copy(alpha = 0.08f), OsdPillShape)
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = qualityBadge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
        }
        OsdTopButton(
            glyph = PlayerGlyph.ASPECT,
            label = "Aspect ratio · $aspectRatioLabel",
            focusRequester = aspectFocus,
            leftTarget = if (qualityShown && qualityClickable) qualityFocus else backFocus,
            rightTarget = subtitlesFocus,
            onZoneFocused = onZoneFocused,
            onClick = onCycleAspectRatio
        )
        Spacer(Modifier.width(8.dp))
        // OK turns captions on or off at once; hold OK opens the full subtitle
        // panel (tracks, sync, caption style, local and online files).
        OsdTopButton(
            glyph = PlayerGlyph.SUBTITLES,
            label = if (subtitlesOn) {
                "Subtitles on · hold OK for subtitle options"
            } else {
                "Subtitles off · hold OK for subtitle options"
            },
            focusRequester = subtitlesFocus,
            leftTarget = aspectFocus,
            rightTarget = lockFocus,
            active = subtitlesOn,
            onLongClick = onSubtitlesOptions,
            onZoneFocused = onZoneFocused,
            onClick = onToggleSubtitles
        )
        Spacer(Modifier.width(8.dp))
        OsdTopButton(
            glyph = PlayerGlyph.LOCK,
            label = "Lock controls",
            focusRequester = lockFocus,
            leftTarget = subtitlesFocus,
            rightTarget = moreFocus,
            onZoneFocused = onZoneFocused,
            onClick = onLock
        )
        Spacer(Modifier.width(8.dp))
        OsdTopButton(
            glyph = PlayerGlyph.MORE,
            label = "More",
            focusRequester = moreFocus,
            leftTarget = lockFocus,
            rightTarget = moreFocus,
            onZoneFocused = onZoneFocused,
            onClick = onOpenOverflow
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OsdTopButton(
    glyph: PlayerGlyph,
    label: String,
    focusRequester: FocusRequester,
    leftTarget: FocusRequester,
    rightTarget: FocusRequester,
    onZoneFocused: (OsdZone) -> Unit,
    active: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(46.dp)
            .focusOnPointerPress(focusRequester)
            .focusProperties {
                left = leftTarget
                right = rightTarget
            }
            .glassSurface(
                shape = CircleShape,
                focused = focused,
                base = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.08f),
                scale = FocusScale.ICON,
                lift = 0.14f
            )
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onZoneFocused(OsdZone.TOP)
            }
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onLongClickLabel = "Subtitle options",
                        onClick = onClick,
                        onLongClick = onLongClick
                    )
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick
                    )
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        PlayerGlyphIcon(
            glyph = glyph,
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            size = 22.dp
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OsdQualityChip(
    text: String,
    focusRequester: FocusRequester,
    leftTarget: FocusRequester,
    rightTarget: FocusRequester,
    onZoneFocused: (OsdZone) -> Unit,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .focusOnPointerPress(focusRequester)
            .focusProperties {
                left = leftTarget
                right = rightTarget
            }
            .glassSurface(
                shape = OsdPillShape,
                focused = focused,
                base = MaterialTheme.colorScheme.surfaceContainerHighest,
                scale = FocusScale.PILL,
                sheen = 0.45f
            )
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onZoneFocused(OsdZone.TOP)
            }
            .semantics {
                role = Role.Button
                contentDescription = "Quality · $text · hold OK for video tracks"
            }
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                        onLongClick = onLongClick
                    )
                } else {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick
                    )
                }
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun OsdTransportRow(
    isLive: Boolean,
    isPlaying: Boolean,
    controlsEnabled: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    nextHighlight: Boolean,
    playFocus: FocusRequester,
    onZoneFocused: (OsdZone) -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRewind: () -> Unit,
    onForward: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previousFocus = remember { FocusRequester() }
    val rewindFocus = remember { FocusRequester() }
    val forwardFocus = remember { FocusRequester() }
    val nextFocus = remember { FocusRequester() }
    val previousActive = previousEnabled && controlsEnabled
    val nextActive = nextEnabled && controlsEnabled
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (isLive) {
            OsdTransportButton(
                text = "CH−",
                label = "Channel -",
                enabled = previousActive,
                focusRequester = previousFocus,
                leftTarget = if (previousActive) previousFocus else playFocus,
                rightTarget = playFocus,
                onZoneFocused = onZoneFocused,
                onClick = onPrevious
            )
            Spacer(Modifier.width(14.dp))
            OsdTransportButton(
                glyph = if (isPlaying) PlayerGlyph.PAUSE else PlayerGlyph.PLAY,
                label = if (isPlaying) "Pause" else "Play",
                enabled = controlsEnabled,
                primary = true,
                focusRequester = playFocus,
                leftTarget = if (previousActive) previousFocus else playFocus,
                rightTarget = if (nextActive) nextFocus else playFocus,
                onZoneFocused = onZoneFocused,
                onClick = onPlayPause
            )
            Spacer(Modifier.width(14.dp))
            OsdTransportButton(
                text = "CH+",
                label = "Channel +",
                enabled = nextActive,
                focusRequester = nextFocus,
                leftTarget = playFocus,
                rightTarget = if (nextActive) nextFocus else playFocus,
                onZoneFocused = onZoneFocused,
                onClick = onNext
            )
        } else {
            OsdTransportButton(
                glyph = PlayerGlyph.PREVIOUS,
                label = "Previous episode",
                enabled = previousActive,
                focusRequester = previousFocus,
                leftTarget = if (previousActive) previousFocus else rewindFocus,
                rightTarget = if (previousActive) rewindFocus else playFocus,
                onZoneFocused = onZoneFocused,
                onClick = onPrevious
            )
            Spacer(Modifier.width(8.dp))
            OsdTransportButton(
                glyph = PlayerGlyph.REWIND,
                label = "Back 10 s",
                enabled = controlsEnabled,
                focusRequester = rewindFocus,
                leftTarget = if (previousActive) previousFocus else rewindFocus,
                rightTarget = playFocus,
                onZoneFocused = onZoneFocused,
                onClick = onRewind
            )
            Spacer(Modifier.width(8.dp))
            OsdTransportButton(
                glyph = if (isPlaying) PlayerGlyph.PAUSE else PlayerGlyph.PLAY,
                label = if (isPlaying) "Pause" else "Play",
                enabled = controlsEnabled,
                primary = true,
                focusRequester = playFocus,
                leftTarget = rewindFocus,
                rightTarget = forwardFocus,
                onZoneFocused = onZoneFocused,
                onClick = onPlayPause
            )
            Spacer(Modifier.width(8.dp))
            OsdTransportButton(
                glyph = PlayerGlyph.FORWARD,
                label = "Forward 10 s",
                enabled = controlsEnabled,
                focusRequester = forwardFocus,
                leftTarget = playFocus,
                rightTarget = if (nextActive) nextFocus else forwardFocus,
                onZoneFocused = onZoneFocused,
                onClick = onForward
            )
            Spacer(Modifier.width(8.dp))
            OsdTransportButton(
                glyph = PlayerGlyph.NEXT,
                label = "Next episode",
                enabled = nextActive,
                active = nextHighlight,
                focusRequester = nextFocus,
                leftTarget = if (nextActive) forwardFocus else playFocus,
                rightTarget = if (nextActive) nextFocus else playFocus,
                onZoneFocused = onZoneFocused,
                onClick = onNext
            )
        }
    }
}

@Composable
private fun OsdTransportButton(
    glyph: PlayerGlyph? = null,
    text: String? = null,
    label: String,
    enabled: Boolean,
    active: Boolean = false,
    primary: Boolean = false,
    focusRequester: FocusRequester,
    leftTarget: FocusRequester,
    rightTarget: FocusRequester,
    onZoneFocused: (OsdZone) -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val diameter = if (primary) 68.dp else 54.dp
    val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .size(diameter)
            .focusOnPointerPress(focusRequester)
            .focusProperties {
                left = leftTarget
                right = rightTarget
            }
            .graphicsLayer { alpha = if (enabled) 1f else 0.32f }
            .glassSurface(
                shape = CircleShape,
                focused = focused,
                base = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                scale = FocusScale.ICON,
                lift = 0.12f
            )
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onZoneFocused(OsdZone.CENTER)
            }
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (text != null) {
            Text(
                text = text,
                color = tint,
                fontSize = if (text.length > 3) 11.sp else 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        } else if (glyph != null) {
            PlayerGlyphIcon(
                glyph = glyph,
                tint = tint,
                size = if (primary) 30.dp else 24.dp
            )
        }
    }
}

@Composable
private fun OsdBottomBar(
    state: PlayerOsdState,
    player: Player?,
    isScrubbing: Boolean,
    scrubFraction: Float,
    seekEnabled: Boolean,
    seekFocus: FocusRequester,
    liveNowTitle: (Long) -> String?,
    liveChannelName: String,
    liveChannelNumber: Int?,
    channelsFocus: FocusRequester,
    onOpenChannels: (() -> Unit)?,
    onZoneFocused: (OsdZone) -> Unit,
    onScrubStart: () -> Unit,
    onScrub: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
    onSeekRelative: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(OsdBottomScrim)
            .padding(start = 40.dp, end = 40.dp, top = 28.dp, bottom = 24.dp)
    ) {
        if (state.isLive) {
            OsdLiveRow(
                liveNowTitle = liveNowTitle,
                channelName = liveChannelName,
                channelNumber = liveChannelNumber,
                channelsFocus = channelsFocus,
                onOpenChannels = onOpenChannels,
                onZoneFocused = onZoneFocused
            )
        } else {
            OsdVodProgressRow(
                state = state,
                player = player,
                isScrubbing = isScrubbing,
                scrubFraction = scrubFraction,
                seekEnabled = seekEnabled,
                seekFocus = seekFocus,
                onZoneFocused = onZoneFocused,
                onScrubStart = onScrubStart,
                onScrub = onScrub,
                onScrubEnd = onScrubEnd,
                onSeekRelative = onSeekRelative
            )
        }
    }
}

/**
 * VOD progress. The playhead poll lives here so position, buffered position and
 * duration only invalidate this row, never the rest of the OSD.
 */
@Composable
private fun OsdVodProgressRow(
    state: PlayerOsdState,
    player: Player?,
    isScrubbing: Boolean,
    scrubFraction: Float,
    seekEnabled: Boolean,
    seekFocus: FocusRequester,
    onZoneFocused: (OsdZone) -> Unit,
    onScrubStart: () -> Unit,
    onScrub: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
    onSeekRelative: (Long) -> Unit
) {
    // No poll while scrubbing: the row follows the drag position instead.
    LaunchedEffect(player, isScrubbing) {
        if (isScrubbing) return@LaunchedEffect
        while (true) {
            val target = player
            if (target != null) {
                state.positionMs = target.currentPosition.coerceAtLeast(0L)
                state.bufferedMs = target.bufferedPosition.coerceAtLeast(0L)
                val duration = target.duration
                if (duration > 0) state.durationMs = duration
            }
            delay(500L)
        }
    }
    val duration = state.durationMs
    val displayPosition = if (isScrubbing && duration > 0L) {
        (scrubFraction * duration).toLong()
    } else {
        state.positionMs
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = formatTime(displayPosition),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.width(16.dp))
        PlayerSeekBar(
            positionMs = displayPosition,
            bufferedMs = state.bufferedMs,
            durationMs = duration,
            enabled = seekEnabled,
            focusRequester = seekFocus,
            onFocusChange = { focused ->
                if (focused) onZoneFocused(OsdZone.BOTTOM)
            },
            onScrubStart = onScrubStart,
            onScrub = onScrub,
            onScrubEnd = onScrubEnd,
            onSeekRelative = onSeekRelative,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            // A VOD row with nothing loaded yet is not live; claiming so
            // reads as a channel when the search simply found no source.
            text = if (duration > 0) formatTime(duration) else "",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** Live bottom bar: LIVE badge, channel number and the current EPG title. */
@Composable
private fun OsdLiveRow(
    liveNowTitle: (Long) -> String?,
    channelName: String,
    channelNumber: Int?,
    channelsFocus: FocusRequester,
    onOpenChannels: (() -> Unit)?,
    onZoneFocused: (OsdZone) -> Unit
) {
    val nowMs by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(1_000L)
            value = System.currentTimeMillis()
        }
    }
    val nowTitle = liveNowTitle(nowMs)?.takeIf { it.isNotBlank() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .background(Color.Black.copy(alpha = 0.55f), OsdPillShape)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(7.dp)
                    .background(MaterialTheme.colorScheme.error, CircleShape)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "LIVE",
                color = MaterialTheme.colorScheme.error,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = buildString {
                channelNumber?.let { append("CH $it") }
                if (channelName.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(channelName)
                }
            }.ifBlank { "Live" },
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (nowTitle != null) {
            Spacer(Modifier.width(14.dp))
            Text(
                text = "NOW · $nowTitle",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        onOpenChannels?.let { open ->
            Spacer(Modifier.width(14.dp))
            var focused by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .focusOnPointerPress(channelsFocus)
                    .glassSurface(
                        shape = OsdPillShape,
                        focused = focused,
                        base = MaterialTheme.colorScheme.surfaceContainerHighest,
                        scale = FocusScale.PILL,
                        sheen = 0.45f
                    )
                    .onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) onZoneFocused(OsdZone.BOTTOM)
                    }
                    .semantics { role = Role.Button; contentDescription = "Channel list" }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = open
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "CHANNELS",
                    color = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

/** Contextual skip offer that floats just above the VOD bottom bar. */
@Composable
private fun OsdSkipPill(
    text: String,
    focusRequester: FocusRequester,
    onFocusChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .focusOnPointerPress(focusRequester)
            .focusProperties {
                up = FocusRequester.Cancel
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
            }
            .glassSurface(
                shape = OsdPillShape,
                focused = focused,
                base = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                scale = FocusScale.PILL,
                lift = 0.16f
            )
            .onFocusChanged {
                focused = it.isFocused
                onFocusChange(it.isFocused)
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 22.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.primary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Anchored overflow menu. Only composed while open. Every row clamps its own
 * D-pad edges, so Up/Down cannot leak to the controls behind the menu.
 */
@Composable
private fun OsdOverflowMenu(
    items: List<OsdOverflowItem>,
    focusTick: Int,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequesters = remember(items.size) { List(items.size) { FocusRequester() } }
    var rowFocused by remember { mutableStateOf(false) }
    LaunchedEffect(items.size, focusTick) {
        rowFocused = false
        val first = focusRequesters.firstOrNull() ?: return@LaunchedEffect
        repeat(OSD_FOCUS_ATTEMPTS) { attempt ->
            // Never pull focus back once a row already holds it.
            if (rowFocused) return@LaunchedEffect
            runCatching { first.requestFocus() }
            delay(if (attempt == 0) 60L else OSD_FOCUS_RETRY_MS)
        }
    }
    var lastSection: String? = null
    Column(
        modifier
            .fillMaxWidth(0.44f)
            .widthIn(max = 380.dp)
            .heightIn(max = 400.dp)
            .clip(RoundedCornerShape(CinemaDimens.CardRadius))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEachIndexed { index, item ->
            if (item.section != null && item.section != lastSection) {
                lastSection = item.section
                Text(
                    text = item.section.uppercase(),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
                )
            }
            OsdOverflowRow(
                item = item,
                focusRequester = focusRequesters[index],
                upTarget = focusRequesters.getOrNull(index - 1),
                downTarget = focusRequesters.getOrNull(index + 1),
                onRowFocus = { rowFocused = it },
                onClick = {
                    item.onSelect()
                    if (item.closesMenu) onClose()
                }
            )
        }
    }
}

@Composable
private fun OsdOverflowRow(
    item: OsdOverflowItem,
    focusRequester: FocusRequester,
    upTarget: FocusRequester?,
    downTarget: FocusRequester?,
    onRowFocus: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(item.testTag?.let { Modifier.testTag(it) } ?: Modifier)
            .heightIn(min = 40.dp)
            // Scroll the menu so a row focused below the fold is fully shown.
            .bringIntoViewRequester(bringIntoViewRequester)
            .focusOnPointerPress(focusRequester)
            .focusProperties {
                up = upTarget ?: FocusRequester.Cancel
                down = downTarget ?: FocusRequester.Cancel
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
            }
            .solidSurface(
                shape = OsdMenuRowShape,
                focused = focused,
                scale = FocusScale.ROW,
                lift = 0.1f
            )
            .onFocusChanged {
                focused = it.isFocused
                onRowFocus(it.isFocused)
                if (it.isFocused) {
                    scope.launch { bringIntoViewRequester.bringIntoView() }
                }
            }
            .semantics { role = Role.Button }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlayerGlyphIcon(
            glyph = item.glyph,
            tint = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            size = 18.dp
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = item.label,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!item.value.isNullOrBlank()) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = item.value,
                color = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 140.dp)
            )
        }
    }
}

@Composable
internal fun InfoRow(
    label: String,
    value: String,
    focusRequester: FocusRequester? = null,
    copyable: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusOnPointerPress(focusRequester)
            .glassSurface(
                shape = OsdInfoRowShape,
                focused = focused,
                scale = FocusScale.ROW,
                lift = 0.06f
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label.uppercase(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(132.dp)
        )
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        if (copyable) {
            TvButton(
                label = "COPY",
                onClick = { clipboardManager.setText(AnnotatedString(value)) },
                style = TvButtonStyle.SECONDARY,
                compact = true
            )
        }
    }
}

@Composable
internal fun PlayerSeekBar(
    positionMs: Long,
    durationMs: Long,
    enabled: Boolean,
    focusRequester: FocusRequester,
    onFocusChange: (Boolean) -> Unit,
    onScrubStart: () -> Unit,
    onScrub: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
    onSeekRelative: (Long) -> Unit,
    bufferedMs: Long = 0L,
    modifier: Modifier = Modifier
) {
    val progressFraction = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    // The buffer can never lag the playhead: engines that only publish a
    // playhead (VLC/MPV report buffered = position) then draw no band.
    val bufferedFraction = if (durationMs > 0) {
        (bufferedMs.toFloat() / durationMs).coerceIn(progressFraction, 1f)
    } else {
        0f
    }
    var focused by remember { mutableStateOf(false) }
    val seekBarColor = MaterialTheme.colorScheme.primary
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .focusOnPointerPress(focusRequester)
            .onFocusChanged {
                focused = it.isFocused
                onFocusChange(it.isFocused)
            }
            .focusable(enabled = enabled)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        onSeekRelative(-10_000L)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        onSeekRelative(10_000L)
                        true
                    }
                    else -> false
                }
            }
            // One gesture handler for tap and drag: two parallel detectors
            // cancel each other's tap when the finger lifts without slop.
            .pointerInput(enabled, durationMs) {
                if (!enabled || durationMs <= 0) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat()
                    if (width <= 0f) return@awaitEachGesture
                    var fraction = (down.position.x / width).coerceIn(0f, 1f)
                    onScrubStart()
                    onScrub(fraction)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUpIgnoreConsumed()) break
                        fraction = (change.position.x / width).coerceIn(0f, 1f)
                        onScrub(fraction)
                        change.consume()
                    }
                    onScrubEnd(fraction)
                }
            }
    ) {
        val centerY = size.height / 2f
        val capsuleHeight = 30.dp.toPx()
        if (focused) {
            drawRoundRect(
                color = Color.White.copy(alpha = 0.1f),
                topLeft = Offset(0f, centerY - capsuleHeight / 2f),
                size = Size(size.width, capsuleHeight),
                cornerRadius = CornerRadius(capsuleHeight / 2f)
            )
        }
        val barHeight = if (focused) 8.dp.toPx() else 6.dp.toPx()
        val radius = CornerRadius(barHeight / 2f)
        drawRoundRect(
            color = if (enabled) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f),
            topLeft = Offset(0f, centerY - barHeight / 2f),
            size = Size(size.width, barHeight),
            cornerRadius = radius
        )
        if (durationMs > 0) {
            // Loaded-but-unwatched span: a solid grey band that starts where the
            // gold playhead ends, so buffer headroom is readable at a glance.
            if (bufferedFraction > progressFraction) {
                drawRoundRect(
                    color = Color.White.copy(alpha = if (enabled) 0.55f else 0.14f),
                    topLeft = Offset(0f, centerY - barHeight / 2f),
                    size = Size(size.width * bufferedFraction, barHeight),
                    cornerRadius = radius
                )
            }
            drawRoundRect(
                color = seekBarColor,
                topLeft = Offset(0f, centerY - barHeight / 2f),
                size = Size(size.width * progressFraction, barHeight),
                cornerRadius = radius
            )
            val handleRadius = if (focused) 9.dp.toPx() else 7.dp.toPx()
            val center = Offset(size.width * progressFraction, centerY)
            drawCircle(Color.White, handleRadius, center)
            if (focused) {
                drawCircle(
                    color = seekBarColor,
                    radius = handleRadius + 2.dp.toPx(),
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
    }
}

internal fun formatTime(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
