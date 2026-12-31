package com.streamline.cinema.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.streamline.cinema.data.AppSettings
import com.streamline.cinema.data.IptvSource
import com.streamline.cinema.data.JsonBackup
import com.streamline.cinema.data.PlaybackEngine
import com.streamline.cinema.data.SyncCadence
import com.streamline.cinema.ui.AppIcon
import com.streamline.cinema.ui.AppIconGlyph
import com.streamline.cinema.ui.CinemaDimens
import com.streamline.cinema.ui.CinemaType
import com.streamline.cinema.ui.FieldLabel
import com.streamline.cinema.ui.FocusScale
import com.streamline.cinema.ui.InfoPill
import com.streamline.cinema.ui.LocalScreenState
import com.streamline.cinema.ui.LocalUiSounds
import com.streamline.cinema.ui.TvButton
import com.streamline.cinema.ui.TvButtonStyle
import com.streamline.cinema.ui.TvTextField
import com.streamline.cinema.ui.focusOnPointerPress
import com.streamline.cinema.ui.solidSurface
import kotlinx.coroutines.delay
import org.json.JSONObject

@Composable
internal fun IptvEditDialog(
    source: IptvSource,
    name: String,
    location: String,
    epgUrl: String,
    busy: Boolean,
    error: String?,
    onNameChange: (String) -> Unit,
    onLocationChange: (String) -> Unit,
    onEpgChange: (String) -> Unit,
    onPickFile: () -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    val firstField = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(180)
        runCatching { firstField.requestFocus() }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        // The window wraps this column instead of painting a full-screen overlay:
        // taps and the D-pad land on the controls the viewer can actually see.
        Column(
            Modifier
                .width(720.dp)
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(CinemaDimens.CardRadius)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
                Text(
                    "Edit IPTV source",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = CinemaType.SectionTitle
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "${source.kind.label} · ${source.channelCount} channels · a new address reloads first.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    FieldLabel("Display name (optional)")
                    TvTextField(
                        value = name,
                        onValueChange = onNameChange,
                        placeholder = "My provider",
                        focusRequester = firstField
                    )
                    Spacer(Modifier.height(8.dp))
                    FieldLabel("Playlist URL or local path")
                    TvTextField(
                        value = location,
                        onValueChange = onLocationChange,
                        placeholder = "https://provider.example/playlist.m3u"
                    )
                    Spacer(Modifier.height(8.dp))
                    FieldLabel("EPG URL override (optional · XMLTV .xml / .xml.gz)")
                    TvTextField(
                        value = epgUrl,
                        onValueChange = onEpgChange,
                        placeholder = "https://provider.example/guide.xml.gz"
                    )
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp, lineHeight = 15.sp)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvButton(
                        label = if (busy) "SAVING…" else "SAVE CHANGES",
                        onClick = onSave,
                        style = TvButtonStyle.PRIMARY,
                        enabled = !busy,
                        icon = AppIcon.CHECK
                    )
                    TvButton(
                        label = "OPEN LOCAL FILE",
                        onClick = onPickFile,
                        style = TvButtonStyle.SECONDARY,
                        enabled = !busy,
                        glyph = "▤"
                    )
                    TvButton(
                        label = "CANCEL",
                        onClick = onDismiss,
                        style = TvButtonStyle.GHOST,
                        enabled = !busy
                    )
                }
            }
    }
}

internal fun settingsJson(settings: AppSettings): String {
    val root = JSONObject()
    root.put("app", "StreamLine Cinema")
    root.put("version", 1)
    root.put("exportedAt", JsonBackup.isoTimestamp())
    root.put("settings", settings.toJson())
    return root.toString(2)
}

internal fun parseSettingsJson(text: String): AppSettings {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) error("The selected file is empty")
    val root = JSONObject(trimmed)
    val settingsJson = root.optJSONObject("settings")
    if (settingsJson == null) {
        val known = listOf(
            "tmdbApiKey", "proxyBaseUrl", "playbackEngine", "dnsMode", "addons", "posterSize"
        ).any { root.has(it) }
        require(known) { "No settings object found in that file" }
    }
    return AppSettings.fromJson(settingsJson ?: root)
}

internal fun PlaybackEngine.settingLabel(): String = when (this) {
    PlaybackEngine.AUTO -> "AUTO"
    PlaybackEngine.BUILT_IN -> "BUILT-IN"
    PlaybackEngine.EXTERNAL -> "EXTERNAL"
    PlaybackEngine.VLC -> "VLC"
    PlaybackEngine.MPV -> "MPV"
}

internal fun epgShiftLabel(minutes: Int): String {
    if (minutes == 0) return "OFF"
    val sign = if (minutes > 0) "+" else "-"
    val total = kotlin.math.abs(minutes)
    val hours = total / 60
    val rest = total % 60
    return when {
        hours == 0 -> "$sign${rest}M"
        rest == 0 -> "$sign${hours}H"
        else -> "$sign${hours}H${rest}M"
    }
}

internal fun formatCacheSize(bytes: Long): String {
    if (bytes < 1_024) return "$bytes B"
    val kb = bytes / 1_024.0
    if (kb < 1_024) return "%.1f KB".format(kb)
    return "%.1f MB".format(kb / 1_024.0)
}

internal fun syncAgo(at: Long): String {
    val minutes = ((System.currentTimeMillis() - at).coerceAtLeast(0L)) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 24 * 60 -> "${minutes / 60} h ago"
        else -> "${minutes / (24 * 60)} d ago"
    }
}

@Composable
internal fun SyncCadenceRow(
    title: String,
    summary: String,
    cadence: SyncCadence,
    running: Boolean,
    lastRun: Long,
    error: String?,
    onSelect: (SyncCadence) -> Unit,
    onSyncNow: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CinemaDimens.RowRadius))
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(summary, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, lineHeight = 14.sp)
                Text(
                    text = when {
                        running -> "Refreshing now…"
                        error != null -> "Last attempt failed · $error"
                        lastRun <= 0L -> "Never refreshed"
                        else -> "Last refresh ${syncAgo(lastRun)}"
                    },
                    color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp
                )
            }
            TvButton(
                label = if (running) "REFRESHING…" else "SYNC NOW",
                icon = AppIcon.REFRESH,
                style = TvButtonStyle.GHOST,
                compact = true,
                enabled = !running,
                onClick = onSyncNow
            )
        }
        SettingsSelectRow(
            title = "Schedule",
            selected = cadence,
            options = SyncCadence.entries,
            optionLabel = { it.label },
            onSelect = onSelect
        )
    }
}

@Composable
internal fun SettingsNavRow(
    section: SettingsSection,
    selected: Boolean,
    focusRequester: FocusRequester,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val sounds = LocalUiSounds.current
    val shape = RoundedCornerShape(CinemaDimens.RowRadius)
    val highlight = selected || focused
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 22.dp)
            .focusOnPointerPress(focusRequester)
            .solidSurface(
                shape = shape,
                focused = focused,
                base = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                scale = FocusScale.ROW)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) sounds.focus()
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    runCatching { focusRequester.requestFocus() }
                    sounds.select()
                    onClick()
                }
            )
            .padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            section.label,
            color = if (highlight) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(14.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(CinemaDimens.PillRadius))
            )
        }
    }
}

internal val SettingsRowShape = RoundedCornerShape(CinemaDimens.RowRadius)

@Composable
internal fun SettingsRowFrame(
    focused: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .solidSurface(
                shape = SettingsRowShape,
                focused = focused,
                base = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.42f),
                scale = FocusScale.ROW)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
internal fun SettingsSwitch(checked: Boolean) {
    Box(
        modifier = Modifier
            .width(40.dp)
            .height(22.dp)
            .clip(RoundedCornerShape(CinemaDimens.ControlRadius))
            .background(if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(if (checked) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant)
        )
    }
}

@Composable
internal fun SettingsToggleRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    description: String? = null
) {
    var focused by remember { mutableStateOf(false) }
    val rowFocus = remember { FocusRequester() }
    val sounds = LocalUiSounds.current
    SettingsRowFrame(
        focused = focused,
        modifier = Modifier
            .focusOnPointerPress(rowFocus)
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
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (description != null) {
                Text(
                    description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }
        SettingsSwitch(checked)
    }
}

@Composable
internal fun IptvSourceCard(
    source: IptvSource,
    guide: String,
    expanded: Boolean,
    autoShift: Int?,
    iptvBusy: Boolean,
    iptvBusyId: String?,
    editFocus: FocusRequester,
    onToggle: () -> Unit,
    onShift: (Int) -> Unit,
    onResetShift: () -> Unit,
    onEdit: () -> Unit,
    onReload: () -> Unit,
    onToggleEnabled: () -> Unit,
    onRemove: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val cardFocus = remember { FocusRequester() }
    val sounds = LocalUiSounds.current
    val effectiveShift = if (source.epgShiftAuto) autoShift ?: 0 else source.epgShiftMinutes
    val shiftLabel = if (source.epgShiftAuto) {
        if (effectiveShift == 0) "AUTO" else "AUTO ${epgShiftLabel(effectiveShift)}"
    } else {
        epgShiftLabel(effectiveShift)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SettingsRowFrame(
            focused = focused,
            modifier = Modifier
                .focusOnPointerPress(cardFocus)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) sounds.focus()
                }
                .semantics {
                    role = Role.Button
                    stateDescription = if (expanded) "Expanded" else "Collapsed"
                    contentDescription = buildString {
                        append(source.name.ifBlank { "Unnamed playlist" })
                        append(if (source.enabled) ", active" else ", paused")
                        append(", ${source.kind.label}, ${source.channelCount} channels")
                        append(if (guide.isBlank()) ", no EPG" else ", EPG linked")
                        append(if (expanded) ", expanded" else ", collapsed")
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    runCatching { cardFocus.requestFocus() }
                    sounds.select()
                    onToggle()
                }
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    source.name.ifBlank { "Unnamed playlist" },
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${source.kind.label} · ${source.channelCount} channels · " +
                        if (guide.isBlank()) "no EPG" else "EPG linked",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            InfoPill(
                if (source.enabled) "ACTIVE" else "PAUSED",
                if (source.enabled) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.surfaceContainerHigh
            )
            Text(
                if (expanded) "▴" else "▾",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp
            )
        }
        if (expanded) {
            Column(
                Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    source.cleanLocation,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (source.lastReport.isNotBlank()) {
                    Text(
                        "Parsed · ${source.lastReport}",
                        color = if (source.lastReport.contains("malformed")) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (guide.isBlank()) {
                    Text(
                        "No EPG guide linked · add one with EDIT",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
                } else {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "EPG SHIFT $shiftLabel",
                            color = if (effectiveShift == 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                            fontSize = 9.sp,
                            letterSpacing = 0.6.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        listOf(-60 to "-1H", -30 to "-30M", 30 to "+30M", 60 to "+1H")
                            .forEach { (step, label) ->
                                TvButton(
                                    label = label,
                                    style = TvButtonStyle.GHOST,
                                    compact = true,
                                    onClick = { onShift(step) }
                                )
                            }
                        if (!source.epgShiftAuto) {
                            TvButton(
                                label = "AUTO",
                                style = TvButtonStyle.GHOST,
                                compact = true,
                                onClick = onResetShift
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvButton(
                        label = "EDIT",
                        icon = AppIcon.EDIT,
                        style = TvButtonStyle.GHOST,
                        compact = true,
                        enabled = iptvBusyId == null && !iptvBusy,
                        focusRequester = editFocus,
                        onClick = onEdit
                    )
                    TvButton(
                        label = if (iptvBusyId == source.id) "LOADING…" else "RELOAD",
                        icon = AppIcon.REFRESH,
                        style = TvButtonStyle.GHOST,
                        compact = true,
                        enabled = iptvBusyId == null && !iptvBusy,
                        onClick = onReload
                    )
                    Spacer(Modifier.weight(1f))
                    TvButton(
                        label = if (source.enabled) "PAUSE" else "RESUME",
                        icon = if (source.enabled) AppIcon.PAUSE else AppIcon.PLAY,
                        style = TvButtonStyle.GHOST,
                        compact = true,
                        onClick = onToggleEnabled
                    )
                    TvButton(
                        label = "REMOVE",
                                                            icon = AppIcon.CLOSE,
                        style = TvButtonStyle.GHOST,
                        compact = true,
                        onClick = onRemove
                    )
                }
            }
        }
    }
}

@Composable
internal fun <T> SettingsSelectRow(
    title: String,
    selected: T,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    description: String? = null
) {
    var expanded by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    var groupFocused by remember { mutableStateOf(false) }
    var leaveTick by remember { mutableIntStateOf(0) }
    var restoreTick by remember { mutableIntStateOf(0) }
    val sounds = LocalUiSounds.current
    val triggerFocus = remember { FocusRequester() }
    val optionFocus = remember(options) { List(options.size) { FocusRequester() } }
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)

    LaunchedEffect(expanded) {
        if (expanded) {
            delay(60)
            runCatching { optionFocus.getOrNull(selectedIndex)?.requestFocus() }
        }
    }
    // Moving focus into the option list clears the trigger's focus for a frame, which would
    // look like "focus left" and close the menu. Only close when focus stays outside the group.
    LaunchedEffect(leaveTick) {
        if (leaveTick == 0) return@LaunchedEffect
        delay(160)
        if (!groupFocused && expanded) expanded = false
    }
    LaunchedEffect(restoreTick) {
        if (restoreTick == 0) return@LaunchedEffect
        delay(80)
        runCatching { triggerFocus.requestFocus() }
    }
    // Back closes the open option list first and hands focus back to the row.
    BackHandler(enabled = expanded) {
        expanded = false
        restoreTick++
        runCatching { triggerFocus.requestFocus() }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .focusGroup()
            .onFocusChanged {
                groupFocused = it.hasFocus
                if (!it.hasFocus && expanded) leaveTick++
            },
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        SettingsRowFrame(
            focused = focused,
            modifier = Modifier
                .focusOnPointerPress(triggerFocus)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) sounds.focus()
                }
                .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                runCatching { triggerFocus.requestFocus() }
                sounds.select()
                expanded = !expanded
            }
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (description != null) {
                    Text(
                        description,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
            Text(
                optionLabel(selected),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                if (expanded) "▴" else "▾",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp
            )
        }
        if (expanded) {
            // Bounded list: long menus scroll inside the group so the trigger above
            // stays on screen instead of being pushed out of view.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                options.forEachIndexed { index, option ->
                    SettingsOptionRow(
                        label = optionLabel(option),
                        selected = option == selected,
                        focusRequester = optionFocus.getOrNull(index),
                        onClick = {
                            sounds.select()
                            onSelect(option)
                            expanded = false
                            restoreTick++
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsOptionRow(
    label: String,
    selected: Boolean,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val sounds = LocalUiSounds.current
    val fallbackFocus = remember { FocusRequester() }
    val rowFocus = focusRequester ?: fallbackFocus
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .focusOnPointerPress(rowFocus)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) sounds.focus()
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    runCatching { rowFocus.requestFocus() }
                    onClick()
                }
            )
            .solidSurface(
                shape = SettingsRowShape,
                focused = focused,
                base = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.28f),
                scale = FocusScale.ROW)
            .padding(start = 28.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = when {
                selected -> MaterialTheme.colorScheme.primary
                focused -> MaterialTheme.colorScheme.onSurface
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            AppIconGlyph(icon = AppIcon.CHECK, tint = MaterialTheme.colorScheme.primary, size = 12.dp)
        }
    }
}

@Composable
internal fun SettingsInfoRow(title: String, value: String) {
    SettingsRowFrame(focused = false) {
        Text(
            title,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            modifier = Modifier.weight(0.9f)
        )
        Text(
            value,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.5f)
        )
    }
}

@Composable
internal fun SettingsGroup(
    title: String,
    hint: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val screenState = LocalScreenState.current
    val stateKey = settingsGroupKey(title)
    // Accordion: the header toggles the group body. Open/closed lives in the screen
    // state store so it survives tab switches and other code can open a group.
    val expanded = screenState.value(stateKey)?.toBooleanStrictOrNull()
        ?: (title in DEFAULT_OPEN_GROUPS)
    var focused by remember { mutableStateOf(false) }
    val groupFocus = remember { FocusRequester() }
    val sounds = LocalUiSounds.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CinemaDimens.ControlRadius)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 16.dp, vertical = if (expanded) 14.dp else 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .focusOnPointerPress(groupFocus)
                .solidSurface(
                    shape = RoundedCornerShape(CinemaDimens.RowRadius),
                    focused = focused,
                    base = if (focused) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                    scale = FocusScale.ROW)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) sounds.focus()
                }
                .semantics {
                    role = Role.Button
                    contentDescription = buildString {
                        append(title)
                        hint?.takeIf { it.isNotBlank() }?.let { append(", $it") }
                    }
                    stateDescription = if (expanded) "Expanded" else "Collapsed"
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    runCatching { groupFocus.requestFocus() }
                    sounds.select()
                    screenState.setValue(stateKey, (!expanded).toString())
                }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(CinemaDimens.PillRadius))
                    .background(MaterialTheme.colorScheme.primary)
            )
            Text(
                title.uppercase(),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            hint?.let { InfoPill(it, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.surfaceContainerHigh) }
            Text(
                if (expanded) "▴" else "▾",
                color = if (focused) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp
            )
        }
        if (expanded) {
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                content = content
            )
            Spacer(Modifier.height(4.dp))
        }
    }
    Spacer(Modifier.height(if (expanded) 14.dp else 8.dp))
}
