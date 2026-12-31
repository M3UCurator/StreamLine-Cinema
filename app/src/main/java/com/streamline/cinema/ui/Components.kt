package com.streamline.cinema.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.streamline.cinema.data.CatalogExtra
import com.streamline.cinema.data.CatalogItem
import com.streamline.cinema.data.ProviderTile
import com.streamline.cinema.data.WatchProgress
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class AppTab(val label: String) {
    HOME("Home"),
    MOVIES("Movies"),
    SHOWS("TV Shows"),
    LIVE("Live"),
    FAVORITES("Favorites"),
    SETTINGS("Settings"),

    // Reachable from the top-bar SEARCH button (and Import from the library
    // toolbars); never rendered in the tab bar.
    PLAYROOM("Playroom"),
    IMPORT("Import")
}

val primaryTabs: List<AppTab> = listOf(
    AppTab.HOME,
    AppTab.MOVIES,
    AppTab.SHOWS,
    AppTab.LIVE,
    AppTab.FAVORITES,
    AppTab.SETTINGS
)

val hiddenTabs: Set<AppTab> = setOf(AppTab.PLAYROOM, AppTab.IMPORT)

enum class TvButtonStyle { PRIMARY, SECONDARY, GHOST, DANGER }

@Composable
fun TvButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TvButtonStyle = TvButtonStyle.SECONDARY,
    enabled: Boolean = true,
    icon: AppIcon? = null,
    glyph: String? = null,
    compact: Boolean = false,
    dense: Boolean = false,
    focusRequester: FocusRequester? = null,
    // Widest label the button must fit (same style as `label`), so callers can
    // swap a short and a long label in one button without changing its width.
    reserveLabel: String? = null
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(CinemaDimens.ControlRadius)
    val labelStyle = if (compact) CinemaType.ButtonCompact else CinemaType.Button
    val reserveLabelWidth = if (reserveLabel != null) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        remember(measurer, density, reserveLabel, labelStyle) {
            with(density) {
                measurer.measure(
                    text = reserveLabel,
                    style = labelStyle,
                    maxLines = 1
                ).size.width.toDp()
            }
        }
    } else {
        0.dp
    }
    val base = when (style) {
        TvButtonStyle.PRIMARY -> MaterialTheme.colorScheme.primary
        TvButtonStyle.SECONDARY -> MaterialTheme.colorScheme.surfaceContainerHighest
        TvButtonStyle.GHOST, TvButtonStyle.DANGER ->
            if (focused) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent
    }
    val tint = if (style == TvButtonStyle.DANGER) MaterialTheme.colorScheme.error.copy(alpha = 0.14f) else Color.Transparent
    val contentColor = when (style) {
        TvButtonStyle.PRIMARY -> MaterialTheme.colorScheme.background
        TvButtonStyle.SECONDARY -> if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        TvButtonStyle.GHOST -> if (focused) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        TvButtonStyle.DANGER -> MaterialTheme.colorScheme.error
    }

    FocusableSurface(
        onClick = onClick,
        modifier = modifier.defaultMinSize(
            minHeight = if (compact) CinemaTokens.SizeButtonCompact else CinemaTokens.SizeButton
        ),
        shape = shape,
        scale = if (compact) FocusScale.PILL else FocusScale.CONTROL,
        base = base,
        tint = tint,
        enabled = enabled,
        role = Role.Button,
        contentDescription = label,
        focusRequester = focusRequester,
        onFocusChange = { focused = it },
        contentAlignment = Alignment.Center
    ) {
        // The glyph occupies a leading slot that is mirrored after the label, so
        // the label's centre line is the button's centre line. Centring the
        // glyph+label pair instead pushed every labelled glyph button's text
        // right of centre.
        Layout(
            modifier = Modifier.padding(
                horizontal = when { compact -> 12.dp; dense -> 14.dp; else -> 22.dp }
            ),
            content = {
                // Vector icon first; the old text glyph stays as the fallback for
                // any caller that has no icon assigned yet.
                if (icon != null) {
                    AppIconGlyph(
                        icon = icon,
                        tint = contentColor,
                        size = if (compact) 13.dp else 16.dp
                    )
                } else if (glyph != null) {
                    Text(
                        text = glyph,
                        color = contentColor,
                        fontSize = if (compact) 13.sp else 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Text(
                    text = label,
                    color = contentColor,
                    style = labelStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val glyphPlaceable = if (measurables.size > 1) measurables.first().measure(loose) else null
            val labelPlaceable = measurables.last().measure(loose)
            val lead = glyphPlaceable?.let { it.width + 8.dp.roundToPx() } ?: 0
            // The label is centred in the wider of its own width and the reserved
            // label, so the button box never changes when the label is swapped.
            val labelWidth = maxOf(labelPlaceable.width, reserveLabelWidth.roundToPx())
            val height = maxOf(labelPlaceable.height, glyphPlaceable?.height ?: 0)
            layout(labelWidth + lead * 2, height) {
                labelPlaceable.placeRelative(
                    lead + (labelWidth - labelPlaceable.width) / 2,
                    (height - labelPlaceable.height) / 2
                )
                glyphPlaceable?.placeRelative(0, (height - glyphPlaceable.height) / 2)
            }
        }
    }
}

@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = 1,
    leadingGlyph: String? = null,
    focusRequester: FocusRequester? = null,
    onPaste: ((String) -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    // The IME is opt-in: D-pad focus alone must never throw a phone keyboard over
    // the screen. Only a direct tap or an OK press switches the field to editing.
    var editing by remember { mutableStateOf(false) }
    val fieldFocus = remember { focusRequester ?: FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val pasteValue: (String) -> Unit = onPaste ?: onValueChange
    var hasClipboardText by remember { mutableStateOf(clipboardHasText(context)) }
    LaunchedEffect(focused) { hasClipboardText = clipboardHasText(context) }
    val shape = RoundedCornerShape(CinemaDimens.CardRadius)

    LaunchedEffect(editing) {
        if (editing) {
            runCatching { fieldFocus.requestFocus() }
            delay(80)
            keyboard?.show()
        } else {
            keyboard?.hide()
        }
    }

    Box(modifier) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            readOnly = !editing,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(fieldFocus)
                .solidSurface(
                    shape = shape,
                    focused = focused,
                    base = MaterialTheme.colorScheme.surfaceContainerHighest,
                    scale = FocusScale.ROW
                )
                .onFocusChanged {
                    focused = it.isFocused
                    if (!it.isFocused) editing = false
                }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val ctrlPressed = event.nativeKeyEvent.isCtrlPressed ||
                        (event.nativeKeyEvent.metaState and android.view.KeyEvent.META_CTRL_ON) != 0 ||
                        (event.nativeKeyEvent.metaState and android.view.KeyEvent.META_META_ON) != 0
                    if (ctrlPressed) {
                        when (event.key) {
                            Key.V -> {
                                clipboardText(context)?.takeIf { it.isNotBlank() }?.let(pasteValue)
                                return@onPreviewKeyEvent true
                            }
                            Key.C -> {
                                copyToClipboard(context, value)
                                return@onPreviewKeyEvent true
                            }
                            else -> { }
                        }
                    }
                    when (event.key) {
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            editing = true
                            true
                        }
                        // A read-only field must not swallow the D-pad: arrows leave it.
                        Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight -> {
                            if (editing) {
                                false
                            } else {
                                focusManager.moveFocus(
                                    when (event.key) {
                                        Key.DirectionUp -> FocusDirection.Up
                                        Key.DirectionDown -> FocusDirection.Down
                                        Key.DirectionLeft -> FocusDirection.Left
                                        else -> FocusDirection.Right
                                    }
                                )
                                true
                            }
                        }
                        else -> false
                    }
                }
                .padding(horizontal = 16.dp, vertical = 13.dp),
            textStyle = CinemaType.Button.copy(
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 20.sp
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            keyboardOptions = KeyboardOptions(imeAction = if (singleLine) ImeAction.Done else ImeAction.Default),
            keyboardActions = KeyboardActions(
                onDone = {
                    editing = false
                    // Keep a focused node after submit, otherwise the D-pad is dead:
                    // hand focus to whatever sits below the field, else to the right.
                    if (!focusManager.moveFocus(FocusDirection.Down)) {
                        focusManager.moveFocus(FocusDirection.Right)
                    }
                }
            ),
            decorationBox = { innerTextField ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (leadingGlyph != null) {
                        Text(
                            text = leadingGlyph,
                            color = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp,
                                maxLines = maxLines,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    }
                }
            }
        )
        // While read-only, the field's own text-input node swallows the touch, so a
        // tap would only focus it. A transparent overlay owns the tap instead and
        // starts editing; it disappears once editing so the caret and selection work.
        if (!editing) {
            Box(
                Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                editing = true
                                runCatching { fieldFocus.requestFocus() }
                            },
                            onLongPress = {
                                clipboardText(context)?.takeIf { it.isNotBlank() }?.let(pasteValue)
                            }
                        )
                    }
            )
        }
        if (hasClipboardText) {
            TvButton(
                label = "PASTE",
                compact = true,
                style = TvButtonStyle.GHOST,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 8.dp),
                onClick = {
                    clipboardText(context)?.takeIf { it.isNotBlank() }?.let(pasteValue)
                    hasClipboardText = clipboardHasText(context)
                }
            )
        }
    }
}

fun clipboardHasText(context: Context): Boolean {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
    val description = clipboard.primaryClipDescription
    if (description != null) {
        if (description.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) ||
            description.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)) {
            return true
        }
    }
    return clipboard.hasPrimaryClip()
}

fun clipboardText(context: Context): String? {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}

fun copyToClipboard(context: Context, text: String, label: String = "Text") {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
fun PinDisplay(
    label: String,
    value: String,
    active: Boolean,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(CinemaDimens.ControlRadius)
    Column(modifier) {
        FieldLabel(label)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .solidSurface(
                    shape = shape,
                    focused = active,
                    base = MaterialTheme.colorScheme.surfaceContainerHighest,
                    tint = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent
                )
                .then(
                    if (onClick != null) {
                        Modifier
                            .focusOnPointerPress()
                            .clickable(onClick = onClick)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 16.dp, vertical = 15.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(4) { index ->
                Box(
                    Modifier
                        .width(10.dp)
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(if (index < value.length) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                )
            }
        }
    }
}

/** On-screen keypad: TV boxes often have no usable soft keyboard. */
@Composable
fun PinPad(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    firstFocus: FocusRequester? = null
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "DEL", "0", "CLEAR")
            .chunked(3)
            .forEach { row ->
                Row(
                    modifier = Modifier.selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    row.forEach { key ->
                        TvButton(
                            label = key,
                            style = if (key == "DEL" || key == "CLEAR") {
                                TvButtonStyle.GHOST
                            } else {
                                TvButtonStyle.SECONDARY
                            },
                            compact = true,
                            modifier = Modifier.weight(1f),
                            focusRequester = if (key == "1") firstFocus else null,
                            onClick = {
                                when (key) {
                                    "CLEAR" -> onValueChange("")
                                    "DEL" -> onValueChange(value.dropLast(1))
                                    else -> if (value.length < 4) onValueChange(value + key)
                                }
                            }
                        )
                    }
                }
            }
    }
}

/**
 * Captures physical-keyboard PIN digits without an IME: typing fills the dots
 * directly and backspace deletes, while the on-screen keypad keeps working for
 * pointer-only boxes. Key events are consumed so a focused keypad button does
 * not also receive the digit.
 */
fun Modifier.pinKeyInput(
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit
): Modifier = onPreviewKeyEvent { event ->
    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
    val digit = when (event.key) {
        Key.Zero, Key.NumPad0 -> '0'
        Key.One, Key.NumPad1 -> '1'
        Key.Two, Key.NumPad2 -> '2'
        Key.Three, Key.NumPad3 -> '3'
        Key.Four, Key.NumPad4 -> '4'
        Key.Five, Key.NumPad5 -> '5'
        Key.Six, Key.NumPad6 -> '6'
        Key.Seven, Key.NumPad7 -> '7'
        Key.Eight, Key.NumPad8 -> '8'
        Key.Nine, Key.NumPad9 -> '9'
        else -> null
    }
    when {
        digit != null -> {
            onDigit(digit)
            true
        }
        event.key == Key.Backspace || event.key == Key.Delete -> {
            onBackspace()
            true
        }
        else -> false
    }
}

/**
 * Window-level PIN capture for surfaces that are not a dialog. The [pinKeyInput]
 * modifier only sees keys on the focus path, so a pane that lost focus to the top
 * bar would drop typed digits; the activity drains this sink instead. Compose
 * attaches it while a PIN surface is on screen and detaches it on dispose.
 */
object PinKeyCapture {
    private var digitSink: ((Char) -> Unit)? = null
    private var backspaceSink: (() -> Unit)? = null

    fun attach(onDigit: (Char) -> Unit, onBackspace: () -> Unit) {
        digitSink = onDigit
        backspaceSink = onBackspace
    }

    fun detach() {
        digitSink = null
        backspaceSink = null
    }

    fun consumeDigit(digit: Char): Boolean {
        val sink = digitSink ?: return false
        sink(digit)
        return true
    }

    fun consumeBackspace(): Boolean {
        val sink = backspaceSink ?: return false
        sink()
        return true
    }
}

@Composable
private fun posterFallbackBrush() = Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.surfaceContainerHighest))

@Composable
fun PosterImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    title: String = "",
    // Cards that carry their own spoken description pass null so the artwork is
    // not announced twice through the merged semantics node.
    description: String? = title,
    targetWidth: Int = 0,
    targetHeight: Int = 0
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val posterStyle = LocalPosterStyle.current
    // Default to the poster card's pixel size so Coil never decodes a full-size
    // source for a small card. Rows recompose often; without an explicit size
    // the first (unmeasured) pass decodes at the original resolution.
    val resolvedWidth = if (targetWidth > 0) targetWidth else with(density) { posterStyle.cardWidth.roundToPx() }
    val resolvedHeight = if (targetHeight > 0) targetHeight else with(density) {
        (posterStyle.cardWidth / posterStyle.aspectRatio).roundToPx()
    }
    // Coil restarts a request whenever it is handed a new instance, and every
    // focus change recomposes the card: one remembered request per URL keeps a
    // D-pad run through a rail from re-dispatching artwork already on screen.
    val request = remember(url, context, resolvedWidth, resolvedHeight) {
        url?.takeIf { it.isNotBlank() }
            ?.let { data ->
                ImageRequest.Builder(context)
                    .data(data)
                    .size(resolvedWidth, resolvedHeight)
                    .build()
            }
    }
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        if (request != null) {
            AsyncImage(
                model = request,
                contentDescription = description,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(posterFallbackBrush()),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = title.take(1).uppercase().ifBlank { "?" },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Full-screen backdrop that keeps the last decoded image underneath until the
 * new one has decoded, so a swap never drops to the flat panel colour. No
 * crossfade: one full-screen decode at rest.
 */
@Composable
fun HeldBackdrop(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    overscan: Float = 1f,
    placeholder: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    val target = url?.takeIf { it.isNotBlank() }
    var loaded by remember { mutableStateOf<String?>(null) }
    Box(modifier) {
        val held = loaded
        if (held != null) {
            val heldRequest = remember(held) {
                ImageRequest.Builder(context).data(held).build()
            }
            AsyncImage(
                model = heldRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = overscan
                        scaleY = overscan
                        // Hidden once the top layer shows the same image.
                        alpha = if (held == target) 0f else 1f
                    }
            )
        }
        if (target != null) {
            val targetRequest = remember(target) {
                ImageRequest.Builder(context).data(target).build()
            }
            AsyncImage(
                model = targetRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onSuccess = { loaded = target },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = overscan
                        scaleY = overscan
                    }
            )
        }
        if (target == null) placeholder()
    }
}

@Composable
fun ResumeBadge(
    label: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Text(
        text = label,
        color = MaterialTheme.colorScheme.background,
        fontSize = if (compact) 10.sp else 11.sp,
        lineHeight = if (compact) 12.sp else 13.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.4.sp,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(CinemaDimens.PillRadius))
            .background(MaterialTheme.colorScheme.primary)
            .padding(
                horizontal = if (compact) 9.dp else 11.dp,
                vertical = if (compact) 3.dp else 4.dp
            )
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PosterCard(
    item: CatalogItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: WatchProgress? = null,
    focusRequester: FocusRequester? = null,
    favorite: Boolean = false,
    onRemove: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    leftFocus: FocusRequester? = null,
    upFocus: FocusRequester? = null,
    downFocus: FocusRequester? = null,
    upFocusProvider: (() -> FocusRequester?)? = null,
    downFocusProvider: (() -> FocusRequester?)? = null,
    starOnLeft: Boolean = true,
    statusText: String? = null,
    rank: Int? = null,
    focusSurface: String? = null
) {
    var focused by remember { mutableStateOf(false) }
    var starFocused by remember { mutableStateOf(false) }
    val sounds = LocalUiSounds.current
    val starFocus = remember { FocusRequester() }
    val cardFocus = remember { FocusRequester() }
    val selfFocus = focusRequester ?: cardFocus
    val focusMemory = LocalFocusMemory.current
    val style = LocalPosterStyle.current
    val cardShape = RoundedCornerShape(CinemaDimens.CardRadius)
    // Two reserved title lines keep the meta row level across a grid, even when
    // one card wraps and its neighbour does not.
    val titleBlock = with(LocalDensity.current) { (style.titleLineHeight * 2).toDp() }

    LaunchedEffect(focusSurface, focusMemory.restoreTick(focusSurface)) {
        if (focusSurface != null && focusMemory.recall(focusSurface) == item.key) {
            delay(90)
            runCatching { selfFocus.requestFocus() }
        }
    }
    val spoken = buildString {
        append(item.title)
        if (rank != null) append(", number $rank")
        item.yearLabel.takeIf { it.isNotBlank() }?.let { append(", $it") }
        progress?.takeIf { it.isResumable }?.let { append(", resume ${it.resumeLabel}") }
        statusText?.let { append(", $it") }
        if (onRemove != null) append(", press OK to remove")
    }
    Column(
        modifier = modifier
            .width(style.cardWidth)
            .zIndex(if (focused) 2f else 0f)
            .focusScale(focused, FocusScale.CARD)
            .focusOnPointerPress(selfFocus)
            .then(
                if (onToggleFavorite != null || leftFocus != null || upFocus != null || downFocus != null || upFocusProvider != null || downFocusProvider != null) {
                    // LEFT returns to the previous column whenever one exists; the star
                    // stays the LEFT target of the row-start poster only. UP and DOWN
                    // stay on the same column in the neighbouring row when known.
                    Modifier.focusProperties {
                        val target = leftFocus
                            ?: if (starOnLeft && onToggleFavorite != null) starFocus else null
                        if (target != null) left = target
                        val upTarget = upFocus ?: upFocusProvider?.invoke()
                        val downTarget = downFocus ?: downFocusProvider?.invoke()
                        if (upTarget != null) up = upTarget
                        if (downTarget != null) down = downTarget
                    }
                } else {
                    Modifier
                }
            )
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) sounds.focus()
                if (it.isFocused && focusSurface != null) {
                    focusMemory.record(focusSurface, item.key)
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = spoken
            }
            .combinedClickable(
                onClick = {
                    runCatching { selfFocus.requestFocus() }
                    sounds.select()
                    if (onRemove != null) onRemove() else onClick()
                },
                onLongClick = onToggleFavorite?.let { toggle ->
                    {
                        runCatching { selfFocus.requestFocus() }
                        sounds.select()
                        toggle()
                    }
                }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(style.aspectRatio)
                .glassFrame(cardShape, focused = focused)
        ) {
            PosterImage(
                url = if (style.isLandscape) item.backdropUrl ?: item.posterUrl else item.posterUrl,
                title = item.title,
                description = null,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.55f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.65f)
                        )
                    )
            )
            if (onToggleFavorite != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .size(30.dp)
                        .solidSurface(
                            shape = CircleShape,
                            focused = starFocused,
                            base = if (favorite) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.55f),
                            scale = FocusScale.ICON
                        )
                        .focusProperties { right = selfFocus }
                        .focusOnPointerPress(starFocus)
                        .onFocusChanged { starFocused = it.isFocused }
                        .clickable {
                            runCatching { starFocus.requestFocus() }
                            onToggleFavorite()
                        }
                        .semantics {
                            contentDescription =
                                if (favorite) "Remove ${item.title} from favorites"
                                else "Add ${item.title} to favorites"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AppIconGlyph(
                        icon = if (favorite) AppIcon.STAR else AppIcon.STAR_OUTLINE,
                        tint = if (favorite) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.primary,
                        size = 15.dp
                    )
                }
            } else if (favorite) {
                AppIconGlyph(
                    icon = AppIcon.STAR,
                    tint = MaterialTheme.colorScheme.background,
                    size = 12.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
            if (progress != null && progress.isResumable) {
                ResumeBadge(
                    label = progress.resumeLabel,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                )
            }
            if (rank != null) {
                Text(
                    text = "$rank",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 8.dp, bottom = 2.dp)
                )
            }
            if (rank == null) item.rating?.let { rating ->
                InfoPill(
                    text = "%.1f".format(rating),
                    icon = AppIcon.STAR,
                    color = MaterialTheme.colorScheme.primary,
                    background = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                )
            }
            if (onRemove != null) {
                AppIconGlyph(
                    icon = AppIcon.CLOSE,
                    tint = MaterialTheme.colorScheme.onSurface,
                    size = 11.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.9f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
            if (progress != null && progress.fraction > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(Color.Black.copy(alpha = 0.6f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.fraction)
                            .height(4.dp)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(
            text = item.title,
            color = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontSize = style.titleSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = style.titleLineHeight,
            modifier = Modifier.height(titleBlock)
        )
        val meta = listOfNotNull(
            item.yearLabel.takeIf { it.isNotBlank() },
            item.genres.firstOrNull()
        ).joinToString("  ·  ")
        if (meta.isNotBlank()) {
            Text(
                text = meta,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = style.metaSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        statusText?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.primary,
                fontSize = style.metaSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
fun ContinueCard(
    item: CatalogItem,
    progress: WatchProgress,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    focusSurface: String? = null
) {
    var focused by remember { mutableStateOf(false) }
    var removeFocused by remember { mutableStateOf(false) }
    val sounds = LocalUiSounds.current
    val focusMemory = LocalFocusMemory.current
    val cardFocus = remember { FocusRequester() }
    val removeFocus = remember { FocusRequester() }
    val style = LocalPosterStyle.current
    val cardShape = RoundedCornerShape(CinemaDimens.CardRadius)
    val scope = rememberCoroutineScope()
    var holdJob by remember { mutableStateOf<Job?>(null) }
    var holding by remember { mutableStateOf(false) }
    // Held remotes repeat KeyDown; the repeats that arrive after the menu opens
    // must not re-arm the timer or the release would also start playback.
    var consumed by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { holdJob?.cancel() } }
    val spoken = buildString {
        append(item.title)
        if (progress.season != null && progress.episode != null) {
            append(", season ${progress.season} episode ${progress.episode}")
        }
        progress.episodeTitle?.let { append(", $it") }
        append(", ${progress.resumeLabel}")
    }

    LaunchedEffect(focusSurface, focusMemory.restoreTick(focusSurface)) {
        if (focusSurface != null && focusMemory.recall(focusSurface) == item.key) {
            delay(90)
            runCatching { cardFocus.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .width(style.continueWidth)
            .zIndex(if (focused || removeFocused) 2f else 0f)
            .focusScale(focused || removeFocused, FocusScale.CARD)
            .focusOnPointerPress(cardFocus)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) sounds.focus()
                if (it.isFocused && focusSurface != null) {
                    focusMemory.record(focusSurface, item.key)
                }
                if (!it.isFocused) {
                    holdJob?.cancel()
                    holdJob = null
                    holding = false
                    consumed = false
                }
            }
            .focusable()
            .onKeyEvent { event ->
                if (!isActivateKey(event.key)) return@onKeyEvent false
                when (event.type) {
                    KeyEventType.KeyDown -> {
                        if (onLongPress != null && !consumed && !holding) {
                            holding = true
                            holdJob = scope.launch {
                                delay(LONG_PRESS_MS)
                                holding = false
                                consumed = true
                                sounds.select()
                                onLongPress.invoke()
                            }
                        }
                        true
                    }
                    KeyEventType.KeyUp -> {
                        holdJob?.cancel()
                        holdJob = null
                        if (consumed) {
                            consumed = false
                        } else if (holding) {
                            holding = false
                            sounds.select()
                            onClick()
                        } else if (onLongPress == null) {
                            sounds.select()
                            onClick()
                        }
                        true
                    }
                    else -> false
                }
            }
            .pointerInput(onLongPress) {
                detectTapGestures(
                    onTap = {
                        runCatching { cardFocus.requestFocus() }
                        sounds.select()
                        onClick()
                    },
                    onLongPress = onLongPress?.let {
                        {
                            runCatching { cardFocus.requestFocus() }
                            sounds.select()
                            it()
                        }
                    }
                )
            }
            .semantics {
                role = Role.Button
                contentDescription = spoken
                onClick(label = "Play") {
                    onClick()
                    true
                }
                if (onLongPress != null) {
                    onLongClick(label = "Episode options") {
                        onLongPress()
                        true
                    }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .glassFrame(cardShape, focused = focused || removeFocused)
        ) {
            PosterImage(
                url = item.backdropUrl ?: item.posterUrl,
                title = item.title,
                description = null,
                targetWidth = with(LocalDensity.current) { style.continueWidth.roundToPx() },
                targetHeight = with(LocalDensity.current) { (style.continueWidth * 9f / 16f).roundToPx() },
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.4f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.9f)
                        )
                    )
            )
            if (progress.isResumable) {
                ResumeBadge(
                    label = progress.resumeLabel,
                    compact = true,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )
            }
            if (onRemove != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .solidSurface(
                            shape = CircleShape,
                            focused = removeFocused,
                            base = if (removeFocused) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.55f),
                            scale = FocusScale.ICON
                        )
                        .focusOnPointerPress(removeFocus)
                        .onFocusChanged {
                            removeFocused = it.isFocused
                            if (it.isFocused) sounds.focus()
                        }
                        .semantics {
                            role = Role.Button
                            contentDescription = "Remove ${item.title} from Continue Watching"
                        }
                        .clickable {
                            runCatching { removeFocus.requestFocus() }
                            sounds.select()
                            onRemove()
                        }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    AppIconGlyph(
                        icon = AppIcon.CLOSE,
                        tint = if (removeFocused) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
                        size = 12.dp
                    )
                }
            }
            AppIconGlyph(
                icon = AppIcon.PLAY,
                tint = MaterialTheme.colorScheme.primary,
                size = 18.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 15.dp, vertical = 8.dp)
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = item.title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = style.titleSize,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = style.titleLineHeight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (progress.season != null && progress.episode != null) {
                    Text(
                        text = "S${progress.season} E${progress.episode}" +
                            (progress.episodeTitle?.let { " · $it" } ?: ""),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = style.metaSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(CinemaDimens.RowRadius))
                        .background(Color.White.copy(alpha = 0.20f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.fraction)
                            .height(4.dp)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
    }
}

private const val LONG_PRESS_MS = 600L

/**
 * Long-press actions for a series episode. Used by the Detail episode list and
 * the Continue Watching rail so both surfaces offer the same four options.
 */
@Composable
fun EpisodeActionsDialog(
    kicker: String,
    title: String,
    watched: Boolean,
    canRemoveFromContinue: Boolean,
    onMarkWatched: () -> Unit,
    onMarkWatchedUntilHere: () -> Unit,
    onRemoveFromContinue: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val firstAction = remember { FocusRequester() }
        // The hold that opened this sheet began outside it. Swallow the centre
        // key's release (and its auto-repeats) so the menu's first action does
        // not fire the moment the key comes up.
        var pressedInside by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(90)
            runCatching { firstAction.requestFocus() }
        }
        Column(
            modifier = Modifier
                .width(560.dp)
                .onPreviewKeyEvent { event ->
                    if (!isActivateKey(event.key)) {
                        return@onPreviewKeyEvent false
                    }
                    when (event.type) {
                        KeyEventType.KeyDown -> {
                            if (event.nativeKeyEvent.repeatCount == 0) pressedInside = true
                            false
                        }
                        KeyEventType.KeyUp -> {
                            if (pressedInside) {
                                pressedInside = false
                                false
                            } else {
                                true
                            }
                        }
                        else -> false
                    }
                }
                .clip(RoundedCornerShape(CinemaDimens.CardRadius)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(24.dp)
        ) {
            Text(
                kicker,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                title,
                color = MaterialTheme.colorScheme.onSurface,
                style = CinemaType.SectionTitle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(18.dp))
            TvButton(
                label = if (watched) "MARK AS UNWATCHED" else "MARK AS WATCHED",
                icon = if (watched) AppIcon.CLOSE else AppIcon.CHECK,
                modifier = Modifier.fillMaxWidth(),
                focusRequester = firstAction,
                onClick = onMarkWatched
            )
            Spacer(Modifier.height(10.dp))
            TvButton(
                label = "MARK AS WATCHED UNTIL HERE",
                icon = AppIcon.CHECK,
                modifier = Modifier.fillMaxWidth(),
                onClick = onMarkWatchedUntilHere
            )
            Spacer(Modifier.height(10.dp))
            TvButton(
                label = "REMOVE FROM CONTINUE WATCHING",
                icon = AppIcon.CLOSE,
                modifier = Modifier.fillMaxWidth(),
                enabled = canRemoveFromContinue,
                onClick = onRemoveFromContinue
            )
            Spacer(Modifier.height(10.dp))
            TvButton(
                label = "CANCEL",
                style = TvButtonStyle.GHOST,
                modifier = Modifier.fillMaxWidth(),
                onClick = onDismiss
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(18.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(CinemaDimens.RowRadius))
        )
        Spacer(Modifier.width(10.dp))
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                style = CinemaType.SectionTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .semantics { heading() }
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.width(12.dp))
                Text(
                    text = subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = CinemaType.SectionSubtitle,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.width(12.dp))
            TvButton(actionLabel, onAction, style = TvButtonStyle.GHOST, compact = true)
        }
    }
}

@Composable
fun PosterRow(
    title: String,
    items: List<CatalogItem>,
    onItemClick: (CatalogItem) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    progressFor: (CatalogItem) -> WatchProgress? = { null },
    focusFirst: Boolean = false,
    favoriteKeys: Set<String> = emptySet(),
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onItemRemove: ((CatalogItem) -> Unit)? = null,
    onItemFavorite: ((CatalogItem) -> Unit)? = null,
    ranked: Boolean = false,
    focusSurface: String? = null,
    firstFocusRequester: FocusRequester? = null,
    upFocusRow: String? = null,
    downFocusRow: String? = null,
    rowFocusRegistry: MutableMap<String, List<FocusRequester>>? = null
) {
    if (items.isEmpty()) return
    val requesters = remember(items, firstFocusRequester) {
        items.mapIndexed { index, _ ->
            if (index == 0 && firstFocusRequester != null) firstFocusRequester else FocusRequester()
        }
    }
    if (rowFocusRegistry != null && focusSurface != null) {
        androidx.compose.runtime.SideEffect {
            rowFocusRegistry[focusSurface] = requesters
        }
    }
    val rowState = rememberScreenListState("posterRow.${focusSurface ?: title}")
    val snap = rememberSnapFlingBehavior(lazyListState = rowState)
    Column(modifier = modifier.fillMaxWidth().padding(bottom = 26.dp)) {
        SectionHeader(title = title, subtitle = subtitle, actionLabel = actionLabel, onAction = onAction)
        val posterStyle = LocalPosterStyle.current
        // Half the focused card's growth plus 2 dp, so the ring never clips at the
        // row's start edge at any poster size.
        val startInset = posterStyle.cardWidth * (FocusScale.CARD.factor - 1f) / 2f + 2.dp
        LazyRow(
            state = rowState,
            flingBehavior = snap,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            // A wider end padding leaves the next card peeking at the right edge.
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = startInset,
                // Leave exactly 16 dp of the next card visible as a peek.
                end = posterStyle.cardWidth - 16.dp,
                // Room for the focused card's 5% growth so the ring is not clipped.
                top = 10.dp,
                bottom = 10.dp
            )
        ) {
            itemsIndexed(items, key = { _, item -> item.key + item.source }) { index, item ->
                val requester = requesters[index]
                if (focusFirst && index == 0) {
                    androidx.compose.runtime.LaunchedEffect(item.key) {
                        kotlinx.coroutines.delay(120)
                        runCatching { requester.requestFocus() }
                    }
                }
                PosterCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    progress = progressFor(item),
                    focusRequester = requester,
                    leftFocus = requesters.getOrNull(index - 1),
                    upFocusProvider = if (upFocusRow != null && rowFocusRegistry != null) {
                        { rowFocusRegistry[upFocusRow]?.getOrNull(index) ?: rowFocusRegistry[upFocusRow]?.lastOrNull() }
                    } else null,
                    downFocusProvider = if (downFocusRow != null && rowFocusRegistry != null) {
                        { rowFocusRegistry[downFocusRow]?.getOrNull(index) ?: rowFocusRegistry[downFocusRow]?.lastOrNull() }
                    } else null,
                    starOnLeft = index == 0,
                    favorite = item.key in favoriteKeys,
                    onRemove = onItemRemove?.let { remove -> { remove(item) } },
                    onToggleFavorite = onItemFavorite?.let { toggle -> { toggle(item) } },
                    rank = if (ranked) index + 1 else null,
                    focusSurface = focusSurface
                )
            }
            if (onAction != null) {
                item(key = "seeAll-${title}") {
                    val style = LocalPosterStyle.current
                    val titleBlock = with(LocalDensity.current) { (style.titleLineHeight * 2).toDp() }
                    val metaBlock = with(LocalDensity.current) { (style.metaSize * 1.3f).toDp() }
                    var seeAllFocused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                    val seeAllFocus = androidx.compose.runtime.remember { FocusRequester() }
                    val sounds = LocalUiSounds.current
                    Column(
                        modifier = Modifier
                            .width(style.cardWidth)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(style.aspectRatio)
                                .solidSurface(
                                    shape = RoundedCornerShape(CinemaDimens.CardRadius),
                                    focused = seeAllFocused,
                                    base = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    scale = FocusScale.CARD)
                                .focusOnPointerPress(seeAllFocus)
                                .focusable()
                                .onFocusChanged {
                                    seeAllFocused = it.isFocused
                                    if (it.isFocused) sounds.focus()
                                }
                                .clickable {
                                    runCatching { seeAllFocus.requestFocus() }
                                    sounds.select()
                                    onAction()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            AppIconGlyph(
                                icon = AppIcon.ARROW_RIGHT,
                                tint = MaterialTheme.colorScheme.primary,
                                size = 34.dp
                            )
                        }
                        Spacer(Modifier.height(9.dp))
                        Text(
                            text = actionLabel ?: "See all",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = style.titleSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = style.titleLineHeight,
                            modifier = Modifier.height(titleBlock)
                        )
                        Spacer(Modifier.height(3.dp + metaBlock))
                    }
                }
            }
        }
    }
}

/**
 * "Browse by Provider" rail: one logo tile per streaming service. Tiles mirror
 * the poster rails' focus ring, scale and row registry so D-pad UP/DOWN moves
 * between the other Home rows and this one by column.
 */
@Composable
fun ProviderRow(
    providers: List<ProviderTile>,
    logoFor: (ProviderTile) -> String?,
    onProviderClick: (ProviderTile) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    upFocusRow: String? = null,
    rowFocusRegistry: MutableMap<String, List<FocusRequester>>? = null,
    focusSurface: String = "home.providers"
) {
    if (providers.isEmpty()) return
    val requesters = remember(providers) { providers.map { FocusRequester() } }
    if (rowFocusRegistry != null) {
        androidx.compose.runtime.SideEffect { rowFocusRegistry[focusSurface] = requesters }
    }
    val style = LocalPosterStyle.current
    val rowState = rememberScreenListState("providerRow.$focusSurface")
    val snap = rememberSnapFlingBehavior(lazyListState = rowState)
    val focusMemory = LocalFocusMemory.current
    val tileWidth = style.channelWidth
    // Re-claim the provider tile the viewer left. Scroll the row to it first
    // when it is off-screen, then focus it once it is composed and placed.
    LaunchedEffect(focusSurface, focusMemory.restoreTick(focusSurface)) {
        val rememberedId = focusMemory.recall(focusSurface)?.toIntOrNull()
            ?: return@LaunchedEffect
        val index = providers.indexOfFirst { it.id == rememberedId }
        if (index < 0) return@LaunchedEffect
        delay(90)
        if (rowState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            rowState.scrollToItem(index)
            delay(60)
        }
        runCatching { requesters.getOrNull(index)?.requestFocus() }
    }
    Column(modifier.fillMaxWidth().padding(bottom = 26.dp)) {
        SectionHeader(title = "Browse by Provider", subtitle = subtitle)
        LazyRow(
            state = rowState,
            flingBehavior = snap,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = tileWidth * (FocusScale.CARD.factor - 1f) / 2f + 2.dp,
                end = tileWidth - 16.dp,
                top = 10.dp,
                bottom = 10.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            itemsIndexed(providers, key = { _, provider -> provider.id }) { index, provider ->
                val requester = requesters[index]
                var focused by remember { mutableStateOf(false) }
                val sounds = LocalUiSounds.current
                Column(
                    modifier = Modifier
                        .width(tileWidth)
                        .zIndex(if (focused) 2f else 0f)
                        .focusOnPointerPress(requester)
                        .focusProperties {
                            requesters.getOrNull(index - 1)?.let { left = it }
                            if (upFocusRow != null && rowFocusRegistry != null) {
                                val target = rowFocusRegistry[upFocusRow]
                                    ?.let { it.getOrNull(index) ?: it.lastOrNull() }
                                if (target != null) up = target
                            }
                        }
                        .onFocusChanged {
                            focused = it.isFocused
                            if (it.isFocused) {
                                sounds.focus()
                                focusMemory.record(focusSurface, provider.id.toString())
                            }
                        }
                        .semantics {
                            role = Role.Button
                            contentDescription = "${provider.name}, browse movies and TV shows"
                        }
                        .clickable {
                            runCatching { requester.requestFocus() }
                            sounds.select()
                            onProviderClick(provider)
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .solidSurface(
                                shape = RoundedCornerShape(CinemaDimens.CardRadius),
                                focused = focused,
                                base = MaterialTheme.colorScheme.surfaceContainerHighest,
                                scale = FocusScale.CARD),
                        contentAlignment = Alignment.Center
                    ) {
                        val logo = logoFor(provider)
                        if (logo != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(logo)
                                    .crossfade(false)
                                    .build(),
                                contentDescription = provider.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(20.dp)
                            )
                        } else {
                            Text(
                                text = provider.name,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = style.titleSize,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(9.dp))
                    Text(
                        text = provider.name,
                        color = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        fontSize = style.titleSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Chip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    compact: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val sounds = LocalUiSounds.current
    val fallbackChipFocus = remember { FocusRequester() }
    val chipFocus = focusRequester ?: fallbackChipFocus
    val shape = RoundedCornerShape(CinemaDimens.PillRadius)
    Box(
        modifier = modifier
            .focusOnPointerPress(chipFocus)
            .solidSurface(
                shape = shape,
                focused = focused,
                base = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                scale = FocusScale.PILL)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) sounds.focus()
            }
            .semantics {
                role = Role.RadioButton
                this.selected = selected
            }
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        onClick = {
                            runCatching { chipFocus.requestFocus() }
                            sounds.select()
                            onClick()
                        },
                        onLongClick = {
                            runCatching { chipFocus.requestFocus() }
                            sounds.select()
                            onLongClick()
                        }
                    )
                } else {
                    Modifier.clickable {
                        runCatching { chipFocus.requestFocus() }
                        sounds.select()
                        onClick()
                    }
                }
            )
            .padding(
                horizontal = if (compact) 12.dp else 18.dp,
                vertical = if (compact) 6.dp else 9.dp
            )
    ) {
        Text(
            text = label,
            color = when {
                selected -> MaterialTheme.colorScheme.primary
                focused -> MaterialTheme.colorScheme.onSurface
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            style = CinemaType.Pill,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * One catalog `extra` rendered as a labelled row of chips, with an "All" chip
 * that clears the group. [stateKeyPrefix] keeps each screen's scroll position.
 */
@Composable
fun SelectionGroup(
    extra: CatalogExtra,
    selected: String?,
    onSelect: (String) -> Unit,
    stateKeyPrefix: String,
    arranging: Boolean = false,
    onMove: (String, Int) -> Unit = { _, _ -> }
) {
    // The group label is a fixed gutter, so it has to widen with the font or
    // "GROUP TITLE" gets clipped at 1.5x.
    val labelWidth = (88f * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)).dp
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = extra.name.replace('-', ' ').uppercase(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
            maxLines = 1,
            modifier = Modifier.width(labelWidth)
        )
        LazyRow(
            state = rememberScreenListState("$stateKeyPrefix.${extra.name}"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            item(key = "all") {
                Chip(label = "All", selected = selected == null, onClick = { onSelect("") })
            }
            items(extra.options.size, key = { index -> extra.options[index] }) { index ->
                val value = extra.options[index]
                Chip(
                    label = value,
                    selected = selected == value,
                    onClick = { onSelect(value) },
                    modifier = if (arranging) {
                        Modifier.onKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                            when (event.key) {
                                Key.DirectionLeft -> {
                                    onMove(value, -1); true
                                }
                                Key.DirectionRight -> {
                                    onMove(value, 1); true
                                }
                                else -> false
                            }
                        }
                    } else {
                        Modifier
                    }
                )
            }
        }
    }
}

@Composable
fun ToggleRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null
) {
    var focused by remember { mutableStateOf(false) }
    val sounds = LocalUiSounds.current
    val rowFocus = remember { FocusRequester() }
    val shape = RoundedCornerShape(CinemaDimens.ControlRadius)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .focusOnPointerPress(rowFocus)
            .solidSurface(
                shape = shape,
                focused = focused,
                base = MaterialTheme.colorScheme.surfaceContainerHighest,
                scale = FocusScale.ROW
            )
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) sounds.focus()
            }
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = {
                    runCatching { rowFocus.requestFocus() }
                    sounds.select()
                    onChange(it)
                }
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (description != null) {
                Text(
                    description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(24.dp)
                .clip(RoundedCornerShape(CinemaDimens.ControlRadius))
                .background(if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                .padding(3.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(
                Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(if (checked) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant)
            )
        }
    }
}

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = CinemaType.Overline,
        modifier = modifier.padding(bottom = 6.dp)
    )
}

@Composable
fun InfoPill(
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    background: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    modifier: Modifier = Modifier,
    solid: Boolean = false,
    icon: AppIcon? = null,
    maxLines: Int = 1
) {
    // Opaque palette colours are eased into the glass opacity band so pills read
    // as layered material instead of painted chips. Solid status pills opt out:
    // their Ink-on-colour pairing only holds at full strength.
    val fill = if (solid || background.alpha < 1f) background else background.copy(alpha = 0.62f)
    val pillModifier = modifier
        .clip(RoundedCornerShape(CinemaDimens.PillRadius)).background(fill)
        .padding(horizontal = 9.dp, vertical = 4.dp)
    if (icon != null) {
        Row(
            modifier = pillModifier,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconGlyph(icon = icon, tint = color, size = 11.dp)
            Text(
                text = text,
                color = color,
                style = CinemaType.Pill,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        Text(
            text = text,
            color = color,
            style = CinemaType.Pill,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = pillModifier
        )
    }
}

/** Two-tone pill: an accent key plus a bright value, e.g. `TMDB 8.1`. */
@Composable
fun InfoBadge(
    label: String,
    value: String,
    accent: Color = MaterialTheme.colorScheme.onSurface,
    background: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    modifier: Modifier = Modifier
) {
    val fill = if (background.alpha >= 1f) background.copy(alpha = 0.62f) else background
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(CinemaDimens.PillRadius)).background(fill)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = accent,
            style = CinemaType.Pill,
            maxLines = 1
        )
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            style = CinemaType.Pill,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun LoadingBlock(message: String = "Loading…", modifier: Modifier = Modifier) {    Column(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp)
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
    }
}

@Composable
fun ErrorBanner(message: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CinemaDimens.ControlRadius)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("⚠", color = MaterialTheme.colorScheme.error, fontSize = 16.sp)
        Spacer(Modifier.width(10.dp))
        Text(
            message,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (onRetry != null) {
            Spacer(Modifier.width(12.dp))
            TvButton("Retry", onRetry, style = TvButtonStyle.GHOST, compact = true)
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 56.dp, horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(CinemaDimens.CardRadius)).background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center
        ) {
            Text("▤", color = MaterialTheme.colorScheme.primaryContainer, fontSize = 28.sp)
        }
        Spacer(Modifier.height(16.dp))
        Text(title, color = MaterialTheme.colorScheme.onSurface, style = CinemaType.SectionTitle)
        Spacer(Modifier.height(8.dp))
        Text(
            message,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            modifier = Modifier.widthIn(max = 560.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            TvButton(actionLabel, onAction, style = TvButtonStyle.PRIMARY)
        }
    }
}

@Composable
fun TopTabBar(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
    modifier: Modifier = Modifier,
    profileName: String = "",
    profileAvatar: Int = 0,
    onProfileClick: (() -> Unit)? = null,
    // Playroom search lives in the bar; Kids profiles pass null so the control
    // never renders (the tab gate behind it stays armed regardless).
    onSearchClick: (() -> Unit)? = null,
    // Down out of the tab strip cannot be resolved spatially when the page paints
    // under the bar, so full-bleed screens supply their entry focus explicitly.
    downFocusRequester: FocusRequester? = null,
    // Restores the tab (or the profile chip) that opened a PIN dialog once the
    // dialog closes; the bar stays composed underneath the dialog window.
    restoreTarget: String? = null,
    restoreTick: Int = 0
) {
    // At large font scales the bar has to shed spacing so every tab, the
    // profile chip and the status dot stay visible and focusable.
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(CinemaDimens.TopBarHeight + CinemaDimens.TopBarScrim)
            .background(
                Brush.verticalGradient(
                    0f to MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                    0.55f to MaterialTheme.colorScheme.background.copy(alpha = 0.82f),
                    1f to Color.Transparent
                )
            )
    ) {
        // Six tabs, the search pill, the clock and the chip do not fit the
        // generous spacing below ~1000 dp; the row would then measure its last
        // child (the chip) into whatever sliver is left. Shed spacing first.
        val dense = LocalDensity.current.fontScale > 1.15f || maxWidth < 1000.dp
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(CinemaDimens.TopBarHeight)
                .padding(horizontal = if (dense) 16.dp else 28.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrandMark(subtitle = selected.label.uppercase())
            Spacer(Modifier.width(if (dense) 12.dp else 26.dp))
            val tabRequesters = remember { primaryTabs.associateWith { FocusRequester() } }
            val profileFocus = remember { FocusRequester() }
            val searchFocus = remember { FocusRequester() }
            val lastTabFocus = tabRequesters.getValue(primaryTabs.last())
            val view = LocalView.current
            LaunchedEffect(restoreTarget, restoreTick) {
                if (restoreTick == 0 || restoreTarget.isNullOrBlank()) return@LaunchedEffect
                delay(140)
                // A dialog closing may leave the window without view focus; claim
                // it back before asking Compose to focus the bar control.
                if (!view.hasFocus()) runCatching { view.requestFocusFromTouch() }
                val requester = if (restoreTarget == "profile") {
                    profileFocus
                } else {
                    primaryTabs.firstOrNull { it.name == restoreTarget }?.let { tabRequesters[it] }
                }
                requester?.let { runCatching { it.requestFocus() } }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .focusGroup()
                    .clip(RoundedCornerShape(CinemaDimens.PillRadius)).background(Color.White.copy(alpha = 0.035f))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                primaryTabs.forEachIndexed { index, tab ->
                    val left = primaryTabs.getOrNull(index - 1)
                    val right = primaryTabs.getOrNull(index + 1)
                    TabItem(
                        tab = tab,
                        selected = tab == selected,
                        tight = dense,
                        focusRequester = tabRequesters.getValue(tab),
                        modifier = Modifier
                            .focusProperties {
                                if (left != null) this.left = tabRequesters.getValue(left)
                                if (right != null) {
                                    this.right = tabRequesters.getValue(right)
                                } else if (onSearchClick != null) {
                                    this.right = searchFocus
                                }
                                if (downFocusRequester != null) down = downFocusRequester
                            }
                    ) { onSelect(tab) }
                }
            }
            Spacer(Modifier.weight(1f))
            if (onSearchClick != null) {
                TvButton(
                    label = "SEARCH",
                    onClick = onSearchClick,
                    style = TvButtonStyle.GHOST,
                    icon = AppIcon.SEARCH,
                    compact = true,
                    focusRequester = searchFocus,
                    modifier = Modifier.focusProperties {
                        left = lastTabFocus
                        if (onProfileClick != null) right = profileFocus
                        if (downFocusRequester != null) down = downFocusRequester
                    }
                )
                Spacer(Modifier.width(if (dense) 10.dp else 18.dp))
            }
            TopBarClock()
            Spacer(Modifier.width(if (dense) 10.dp else 16.dp))
            if (onProfileClick != null) {
                ProfileChip(
                    name = profileName,
                    avatarIndex = profileAvatar,
                    focusRequester = profileFocus,
                    leftFocusRequester = if (onSearchClick != null) searchFocus else null,
                    onClick = onProfileClick
                )
                Spacer(Modifier.width(if (dense) 10.dp else 18.dp))
            }
        }
    }
}

@Composable
private fun TopBarClock() {
    val clock = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    var time by remember { mutableStateOf(clock.format(Date())) }
    LaunchedEffect(Unit) {
        while (true) {
            time = clock.format(Date())
            // Wake on the next minute boundary so the label never lags the system clock.
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    Text(
        text = time,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp
    )
}

@Composable
private fun ProfileChip(
    name: String,
    avatarIndex: Int,
    focusRequester: FocusRequester,
    leftFocusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val sounds = LocalUiSounds.current
    val shape = RoundedCornerShape(CinemaDimens.PillRadius)
    Row(
        modifier = Modifier
            .focusOnPointerPress(focusRequester)
            .focusProperties {
                if (leftFocusRequester != null) left = leftFocusRequester
            }
            .solidSurface(
                shape = shape,
                focused = focused,
                base = if (focused) MaterialTheme.colorScheme.surfaceContainerHighest else Color.White.copy(alpha = 0.045f),
                scale = FocusScale.PILL)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) sounds.focus()
            }
            .clickable {
                runCatching { focusRequester.requestFocus() }
                sounds.select()
                onClick()
            }
            .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ProfileAvatar(index = avatarIndex, size = 26.dp)
        Text(
            text = name.ifBlank { "Profile" },
            color = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            letterSpacing = 0.3.sp
        )
    }
}

@Composable
private fun TabItem(
    tab: AppTab,
    selected: Boolean,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    tight: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val sounds = LocalUiSounds.current
    val shape = RoundedCornerShape(CinemaDimens.PillRadius)
    val dense = tight || LocalDensity.current.fontScale > 1.15f
    Column(
        modifier = modifier
            .padding(horizontal = 2.dp)
            .focusOnPointerPress(focusRequester)
            .solidSurface(
                shape = shape,
                focused = focused,
                base = if (focused) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                scale = FocusScale.PILL)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) sounds.focus()
            }
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .clickable {
                runCatching { focusRequester.requestFocus() }
                sounds.select()
                onClick()
            }
            .padding(horizontal = if (dense) 8.dp else 14.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top space matches gap + rail below so the label sits dead centre
        // whether or not the tab is selected.
        Spacer(Modifier.height(5.dp))
        Text(
            text = tab.label,
            color = when {
                selected -> MaterialTheme.colorScheme.primary
                focused -> MaterialTheme.colorScheme.onSurface
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp,
            maxLines = 1
        )
        Spacer(Modifier.height(3.dp))
        Box(
            Modifier
                .width(18.dp)
                .height(2.dp)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
        )
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.11f),
                        Color.Transparent
                    )
                )
            )
    )
}

/**
 * Static placeholder for a rail or card that is still loading. The design
 * deliberately has no shimmer: a moving sweep on a TV reads as progress that
 * never finishes and pulls the eye off the controls.
 */
@Composable
fun SkeletonBox(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(CinemaDimens.RowRadius)) {
    Box(
        modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.055f))
    )
}

@Composable
fun SkeletonPoster(
    modifier: Modifier = Modifier,
    width: androidx.compose.ui.unit.Dp? = null
) {
    val style = LocalPosterStyle.current
    // Mirrors PosterCard's geometry: 9 dp gap, two title lines, 3 dp gap, one meta line.
    val titleBlock = with(LocalDensity.current) { (style.titleLineHeight * 2f).toDp() }
    val metaBlock = with(LocalDensity.current) { (style.metaSize * 1.3f).toDp() }
    Column(modifier.width(width ?: style.cardWidth)) {
        SkeletonBox(
            Modifier
                .fillMaxWidth()
                .aspectRatio(style.aspectRatio),
            shape = RoundedCornerShape(CinemaDimens.CardRadius)
        )
        Spacer(Modifier.height(9.dp))
        SkeletonBox(
            Modifier.fillMaxWidth(0.85f).height(titleBlock),
            shape = RoundedCornerShape(CinemaDimens.RowRadius)
        )
        Spacer(Modifier.height(3.dp))
        SkeletonBox(
            Modifier.fillMaxWidth(0.5f).height(metaBlock),
            shape = RoundedCornerShape(CinemaDimens.RowRadius)
        )
    }
}

@Composable
fun SkeletonRail(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String = "Loading…",
    cards: Int = 6
) {
    // Static card placeholders at the real card geometry. No pulse or shimmer:
    // looping decoration breaks the app's motion rule.
    Column(modifier.fillMaxWidth().padding(bottom = 26.dp)) {
        SectionHeader(title = title, subtitle = subtitle)
        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .padding(start = 6.dp, top = 10.dp, bottom = 10.dp)
        ) {
            repeat(cards) {
                SkeletonPoster()
            }
        }
    }
}

fun formatRuntime(minutes: Int?): String? =    minutes?.takeIf { it > 0 }?.let { "${it / 60}h ${it % 60}m".replace("0h ", "") }

fun countLabel(count: Int, singular: String, plural: String = singular + "s"): String =
    "$count ${if (count == 1) singular else plural}"
