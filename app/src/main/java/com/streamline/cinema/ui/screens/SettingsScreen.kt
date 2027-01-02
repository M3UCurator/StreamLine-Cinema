package com.streamline.cinema.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.streamline.cinema.BuildConfig
import com.streamline.cinema.CinemaViewModel
import com.streamline.cinema.data.BandwidthCap
import com.streamline.cinema.data.BufferTier
import com.streamline.cinema.data.CacheBreakdown
import com.streamline.cinema.data.CacheCleaner
import com.streamline.cinema.data.CinemaDns
import com.streamline.cinema.data.ContentCountry
import com.streamline.cinema.data.ContentLanguage
import com.streamline.cinema.data.DEAD_CHANNEL_FAILURES
import com.streamline.cinema.data.DecoderType
import com.streamline.cinema.data.DeviceProfile
import com.streamline.cinema.data.DnsMode
import com.streamline.cinema.data.FullBackup
import com.streamline.cinema.data.InstallFailure
import com.streamline.cinema.data.IptvSource
import com.streamline.cinema.data.JsonBackup
import com.streamline.cinema.data.LanguageRule
import com.streamline.cinema.data.ParentalPin
import com.streamline.cinema.data.PlaybackEngine
import com.streamline.cinema.data.PlayerUaPreset
import com.streamline.cinema.data.PosterOrientation
import com.streamline.cinema.data.PosterSize
import com.streamline.cinema.data.PowerPolicy
import com.streamline.cinema.data.QualityLimit
import com.streamline.cinema.data.SourceSizeLimit
import com.streamline.cinema.data.SortMode
import com.streamline.cinema.data.StreamBadgeCatalog
import com.streamline.cinema.data.StremioAddons
import com.streamline.cinema.data.SyncCadence
import com.streamline.cinema.data.SyncTarget
import com.streamline.cinema.ui.AppIcon
import com.streamline.cinema.data.testOpenSubtitlesKey
import com.streamline.cinema.data.testSubdlKey
import com.streamline.cinema.ui.CinemaDimens
import com.streamline.cinema.ui.CinemaType
import com.streamline.cinema.ui.Divider
import com.streamline.cinema.ui.FieldLabel
import com.streamline.cinema.ui.InfoPill
import com.streamline.cinema.ui.LocalFocusMemory
import com.streamline.cinema.ui.LocalScreenState
import com.streamline.cinema.ui.PinDisplay
import com.streamline.cinema.ui.PinKeyCapture
import com.streamline.cinema.ui.PinPad
import com.streamline.cinema.ui.TvButton
import com.streamline.cinema.ui.TvButtonStyle
import com.streamline.cinema.ui.TvTextField
import com.streamline.cinema.ui.countLabel
import com.streamline.cinema.ui.player.describeBuffer
import com.streamline.cinema.ui.player.describeMemoryBudget
import com.streamline.cinema.ui.player.describeNativeCache
import com.streamline.cinema.ui.player.playbackProfile
import com.streamline.cinema.ui.rememberScreenScrollState
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val HLS_SAMPLE = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
private const val DASH_SAMPLE = "https://dash.akamaized.net/akamai/bbb_30fps/bbb_30fps.mpd"
private const val BADGE_SAMPLE =
    "https://raw.githubusercontent.com/farizmohd70/FR-Badges/main/badges.json"

internal enum class SettingsSection(val label: String, val subtitle: String) {
    PLAYBACK("Playback", "Engine, quality, memory, buffering and audio"),
    LIBRARY("Library", "TMDB access, playlists, search and sync"),
    APPEARANCE("Appearance", "Artwork, library order, language, subtitles and interface"),
    PARENTAL("Profiles & Parental", "PIN, Kids Mode and the 18+ gate"),
    ADDONS("Addons", "Stremio addons, catalog sources and streams"),
    NETWORK("Network", "DNS and connectivity"),
    ADVANCED("Advanced", "Rarely used options, fixes, maintenance and backups"),
    ABOUT("About", "Build and application details")
}

/** Groups open the first time a section is shown so the accordion starts with one example. */
internal val DEFAULT_OPEN_GROUPS = setOf(
    "Playback engine",
    "TMDB access",
    "Parental PIN",
    "Resolver",
    "Updates"
)

/** Key for one group's open/closed state in the screen state store. */
internal fun settingsGroupKey(title: String) = "settings.group.$title"

@Composable
fun SettingsScreen(
    vm: CinemaViewModel,
    onPreviewStream: (String, String) -> Unit,
    onCurateKids: () -> Unit,
    onKidsModeEnabled: () -> Unit,
    focusSignal: Int = 0
) {
    val settings by vm.settings.collectAsState()
    val update by vm.update.collectAsState()
    val profile by vm.activeProfile.collectAsState()
    val kidsApproved by vm.kidsMode.approved.collectAsState()
    val test by vm.tmdbTest.collectAsState()
    val dnsTest by vm.dnsTest.collectAsState()
    val players by vm.externalPlayers.collectAsState()

    var keyDraft by remember { mutableStateOf("") }
    var keyHidden by remember { mutableStateOf(true) }
    var proxyDraft by remember { mutableStateOf("") }
    var openSubtitlesDraft by remember(settings.openSubtitlesApiKey) { mutableStateOf(settings.openSubtitlesApiKey) }
    var subdlDraft by remember(settings.subdlApiKey) { mutableStateOf(settings.subdlApiKey) }
    var dnsDraft by remember { mutableStateOf("") }
    var dnsError by remember { mutableStateOf<String?>(null) }
    var addonName by remember { mutableStateOf("") }
    var addonUrl by remember { mutableStateOf("") }
    var addonError by remember { mutableStateOf<String?>(null) }
    var addonNotice by remember { mutableStateOf<String?>(null) }
    var addonBusy by remember { mutableStateOf(false) }
    val badgeCatalog by vm.badges.collectAsState()
    val badgeState by vm.badgeState.collectAsState()
    var badgeDraft by remember { mutableStateOf("") }
    var badgeError by remember { mutableStateOf<String?>(null) }
    val iptvSources by vm.iptvSources.collectAsState()
    val epgState by vm.epg.collectAsState()
    val syncState by vm.sync.collectAsState()
    val importSources by vm.sources.collectAsState()
    val channelHealth by vm.channelHealth.collectAsState()
    val deadEntries = remember(channelHealth) {
        channelHealth.filterValues { it.dead }.entries
            .map { it.key to it.value }
            .sortedByDescending { it.second.lastFailureAt }
    }
    val deadChannels = remember(deadEntries) { deadEntries.map { it.first } }
    var confirmClearApproved by remember { mutableStateOf(false) }
    var iptvUrl by remember { mutableStateOf("") }
    var iptvName by remember { mutableStateOf("") }
    var iptvEpgUrl by remember { mutableStateOf("") }
    var iptvError by remember { mutableStateOf<String?>(null) }
    var iptvNotice by remember { mutableStateOf<String?>(null) }
    var iptvBusy by remember { mutableStateOf(false) }
    var iptvBusyId by remember { mutableStateOf<String?>(null) }
    var expandedIptvId by remember { mutableStateOf<String?>(null) }
    var iptvEditSource by remember { mutableStateOf<IptvSource?>(null) }
    var iptvEditName by remember { mutableStateOf("") }
    var iptvEditUrl by remember { mutableStateOf("") }
    var iptvEditEpgUrl by remember { mutableStateOf("") }
    var iptvEditError by remember { mutableStateOf<String?>(null) }
    var iptvEditBusy by remember { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            iptvUrl = uri.toString()
            iptvError = null
            iptvNotice = "Local file selected · press ADD SOURCE to load it"
        }
    }
    val editFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            iptvEditUrl = uri.toString()
            iptvEditError = null
        }
    }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Battery exemptions can only be granted or revoked in system UI, so the
    // switch mirrors PowerManager instead of storing a claim in settings.
    var batteryExempt by remember { mutableStateOf(PowerPolicy.isExempt(context)) }
    var batteryNotice by remember { mutableStateOf<String?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                batteryExempt = PowerPolicy.isExempt(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val lowRamDevice = remember { DeviceProfile.isLowRam(context) }
    val totalRamBytes = remember { DeviceProfile.totalRamBytes(context) }
    var cacheBreakdown by remember { mutableStateOf<CacheBreakdown?>(null) }
    var cacheNotice by remember { mutableStateOf<String?>(null) }

    fun refreshCache() {
        scope.launch {
            cacheBreakdown = withContext(Dispatchers.IO) { CacheCleaner.breakdown(context) }
        }
    }

    fun clearCachePart(label: String, action: () -> Long) {
        cacheNotice = null
        scope.launch {
            val freed = withContext(Dispatchers.IO) { runCatching(action).getOrDefault(0L) }
            cacheBreakdown = withContext(Dispatchers.IO) { CacheCleaner.breakdown(context) }
            cacheNotice = "$label · freed ${formatCacheSize(freed)}"
        }
    }

    var backupNotice by remember { mutableStateOf<String?>(null) }
    var backupFailed by remember { mutableStateOf(false) }
    var fullBackupNotice by remember { mutableStateOf<String?>(null) }
    var fullBackupFailed by remember { mutableStateOf(false) }
    var pendingFullBackup by remember { mutableStateOf<FullBackup.Document?>(null) }
    var pendingBackupName by remember { mutableStateOf("") }
    var fullBackupBusy by remember { mutableStateOf(false) }
    val screenState = LocalScreenState.current
    val view = LocalView.current
    // Section, rail scroll and pane scroll survive tab switches; the store keeps
    // the actual state objects for the life of the process.
    var section by remember {
        mutableStateOf(
            screenState.value("settings.section")
                ?.let { name -> SettingsSection.entries.firstOrNull { it.name == name } }
                ?: SettingsSection.LIBRARY
        )
    }
    LaunchedEffect(section) { screenState.setValue("settings.section", section.name) }
    val railScroll = rememberScreenScrollState("settings.rail")
    // A scrollable that comes back from tab disposal can report offset 0 before it
    // re-attaches, so the offset is mirrored into the store and re-applied on entry.
    LaunchedEffect(railScroll) {
        snapshotFlow { railScroll.value }.collect {
            screenState.setValue("settings.rail.offset", it.toString())
        }
    }
    val railResumeOffset = remember { screenState.value("settings.rail.offset")?.toIntOrNull() }
    val focusMemory = LocalFocusMemory.current
    val railFocus = remember { SettingsSection.entries.associateWith { FocusRequester() } }
    var railFocused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Entering the tab should land on the section the viewer last used, with
        // the rail where it was. Focusing the row makes Compose bring it into view,
        // and that shuffle can drag the rail, so the resume offset is pinned after.
        val keep = railResumeOffset ?: railScroll.value
        runCatching { railScroll.scrollTo(keep) }
        delay(170)
        repeat(8) { attempt ->
            // Leave focus alone once the rail already has it. Auto-focus on entry is
            // kept even when the tab bar owns focus so the rail stays reachable.
            if (railFocused) return@LaunchedEffect
            if (!view.hasFocus()) runCatching { view.requestFocusFromTouch() }
            runCatching { railFocus.getValue(section).requestFocus() }
            runCatching { railScroll.scrollTo(keep) }
            if (attempt < 7) delay(80)
        }
    }
    val manageKidsFocus = remember { FocusRequester() }
    LaunchedEffect(focusSignal) {
        if (focusSignal > 0 && section == SettingsSection.PARENTAL) {
            // The Kids mode group may be collapsed, so open it to compose the button.
            screenState.setValue(settingsGroupKey("Kids mode"), "true")
            delay(180)
            if (!view.hasFocus()) runCatching { view.requestFocusFromTouch() }
            runCatching { manageKidsFocus.requestFocus() }
        }
    }
    var currentPinDraft by remember { mutableStateOf("") }
    var newPinDraft by remember { mutableStateOf("") }
    var confirmPinDraft by remember { mutableStateOf("") }
    var adultGateOpen by remember { mutableStateOf(false) }
    var adultPinDraft by remember { mutableStateOf("") }
    var pinTarget by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var pinNotice by remember { mutableStateOf<String?>(null) }
    var kidsNotice by remember { mutableStateOf<String?>(null) }
    // The pane keeps its own offset per section instead of jumping to the top.
    val sectionScroll = rememberScreenScrollState("settings.pane.${section.name}")
    val iptvEditFocus = remember { mutableMapOf<String, FocusRequester>() }
    var iptvFocusReturnId by remember { mutableStateOf<String?>(null) }
    var iptvFocusTick by remember { mutableIntStateOf(0) }
    // Offsets captured when the edit dialog opens. Re-focusing the EDIT button
    // after the dialog closes makes Compose bring the focused control into view,
    // and that focus shuffle can drag the rail or the pane with it. Pinning the
    // captured offsets for a few frames keeps both columns where the viewer left them.
    var railReturnOffset by remember { mutableIntStateOf(0) }
    var paneReturnOffset by remember { mutableIntStateOf(0) }
    LaunchedEffect(iptvFocusTick) {
        if (iptvFocusTick == 0) return@LaunchedEffect
        // The window can take a moment to win focus back after the dialog window
        // closes, so the focus request is retried until it sticks.
        val target = iptvFocusReturnId?.let { iptvEditFocus[it] }
        delay(170)
        // Wait for the dialog window to release focus, then claim it once. A
        // repeated request would drag focus back while the viewer is navigating.
        repeat(10) {
            if (!view.hasFocus()) runCatching { view.requestFocusFromTouch() }
            if (view.hasFocus()) {
                if (!focusMemory.appFocused) target?.let { runCatching { it.requestFocus() } }
                runCatching { railScroll.scrollTo(railReturnOffset) }
                runCatching { sectionScroll.scrollTo(paneReturnOffset) }
                return@LaunchedEffect
            }
            delay(80)
        }
    }
    val settingsImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        parseSettingsJson(JsonBackup.readText(context, uri))
                    }
                }
                result.onSuccess { imported ->
                    vm.saveSettings { imported }
                    vm.onTmdbSettingsChanged()
                    keyDraft = imported.tmdbApiKey
                    keyHidden = imported.tmdbApiKey.isNotBlank()
                    proxyDraft = imported.proxyBaseUrl
                    backupFailed = false
                    badgeDraft = imported.badgeSourceUrl
                    if (imported.badgeSourceUrl.isNotBlank()) vm.refreshBadges()
                    backupNotice = "Settings restored from ${uri.lastPathSegment ?: "file"}"
                }.onFailure { error ->
                    backupFailed = true
                    backupNotice = "Import failed: ${error.message ?: "invalid settings JSON"}"
                }
            }
        }
    }

    val fullBackupImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        FullBackup.parse(JsonBackup.readText(context, uri))
                    }
                }
                result.onSuccess { document ->
                    pendingFullBackup = document
                    pendingBackupName = uri.lastPathSegment ?: "backup file"
                    fullBackupNotice = null
                    fullBackupFailed = false
                }.onFailure { error ->
                    fullBackupFailed = true
                    fullBackupNotice = "Restore failed: ${error.message ?: "invalid backup file"}"
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        cacheBreakdown = withContext(Dispatchers.IO) { CacheCleaner.breakdown(context) }
    }

    LaunchedEffect(Unit) {
        keyDraft = vm.settings.value.tmdbApiKey
        keyHidden = vm.settings.value.tmdbApiKey.isNotBlank()
        proxyDraft = vm.settings.value.proxyBaseUrl
        badgeDraft = vm.settings.value.badgeSourceUrl
    }

    // Digits typed on a physical keyboard fill the PIN fields directly, with no IME,
    // and the on-screen keypad keeps working. The activity drains the sink so the
    // digits land no matter where focus sits, and it is scoped to the Parental
    // section so the other sections' text fields keep their normal typing.
    DisposableEffect(section, settings.hasParentalPin) {
        if (section != SettingsSection.PARENTAL) {
            onDispose { }
        } else {
            PinKeyCapture.attach(
                onDigit = { digit ->
                    pinError = null
                    val hasPin = settings.hasParentalPin
                    val target = when {
                        adultGateOpen || pinTarget == "adult" -> "adult"
                        pinTarget == "current" && hasPin && currentPinDraft.length < 4 -> "current"
                        pinTarget == "confirm" && confirmPinDraft.length < 4 -> "confirm"
                        pinTarget == "new" && newPinDraft.length < 4 -> "new"
                        hasPin && currentPinDraft.length < 4 -> "current"
                        newPinDraft.length < 4 -> "new"
                        else -> "confirm"
                    }
                    pinTarget = target
                    when (target) {
                        "current" -> if (currentPinDraft.length < 4) currentPinDraft += digit
                        "confirm" -> if (confirmPinDraft.length < 4) confirmPinDraft += digit
                        "adult" -> if (adultPinDraft.length < 4) adultPinDraft += digit
                        else -> if (newPinDraft.length < 4) newPinDraft += digit
                    }
                },
                onBackspace = {
                    when {
                        (adultGateOpen || pinTarget == "adult") && adultPinDraft.isNotEmpty() ->
                            adultPinDraft = adultPinDraft.dropLast(1)
                        pinTarget == "confirm" && confirmPinDraft.isNotEmpty() ->
                            confirmPinDraft = confirmPinDraft.dropLast(1)
                        pinTarget == "new" && newPinDraft.isNotEmpty() ->
                            newPinDraft = newPinDraft.dropLast(1)
                        pinTarget == "current" && currentPinDraft.isNotEmpty() ->
                            currentPinDraft = currentPinDraft.dropLast(1)
                        confirmPinDraft.isNotEmpty() -> confirmPinDraft = confirmPinDraft.dropLast(1)
                        newPinDraft.isNotEmpty() -> newPinDraft = newPinDraft.dropLast(1)
                        currentPinDraft.isNotEmpty() -> currentPinDraft = currentPinDraft.dropLast(1)
                        else -> adultPinDraft = adultPinDraft.dropLast(1)
                    }
                }
            )
            onDispose { PinKeyCapture.detach() }
        }
    }

    Row(
        Modifier
            .fillMaxSize()
            .padding(start = 44.dp, end = 40.dp, top = 10.dp, bottom = 8.dp)
    ) {
        Column(Modifier.width(220.dp).fillMaxHeight()) {
            Text(
                "Settings",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (profile.isKids) "Kids profile · parental controls apply" else
                    "Preferences for this TV",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(railScroll)
                    .focusGroup()
                    .onFocusChanged { railFocused = it.hasFocus }
            ) {
                SettingsSection.entries.forEach { item ->
                    SettingsNavRow(
                        section = item,
                        selected = section == item,
                        focusRequester = railFocus.getValue(item),
                        onClick = { section = item }
                    )
                    Spacer(Modifier.height(1.dp))
                }
            }
        }
        Spacer(Modifier.width(36.dp))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    section.label,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = CinemaType.PageTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(16.dp))
                val statusPills: List<Pair<String, Color>> = when (section) {
                    SettingsSection.PLAYBACK -> listOf(
                        settings.playbackEngine.settingLabel() to MaterialTheme.colorScheme.primary,
                        (if (settings.qualityLimit == QualityLimit.OFF) "NO LIMIT"
                        else settings.qualityLimit.label) to MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SettingsSection.APPEARANCE -> listOf(
                        settings.posterOrientation.label.uppercase() to MaterialTheme.colorScheme.primary,
                        settings.posterSize.label.uppercase() to MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SettingsSection.LIBRARY -> listOf(
                        if (settings.hasTmdbAccess) "ACCESS READY" to MaterialTheme.colorScheme.tertiary
                        else "NOT CONFIGURED" to MaterialTheme.colorScheme.primary,
                        if (listOf(settings.importsSync, settings.iptvSync, settings.addonsSync)
                                .all { it == SyncCadence.MANUAL }
                        ) "MANUAL ONLY" to MaterialTheme.colorScheme.primary else "AUTOMATIC" to MaterialTheme.colorScheme.tertiary
                    )
                    SettingsSection.PARENTAL -> listOf(
                        if (settings.hasParentalPin) "CUSTOM PIN" to MaterialTheme.colorScheme.tertiary
                        else "DEFAULT PIN" to MaterialTheme.colorScheme.primary,
                        if (profile.isKids) "KIDS ON" to MaterialTheme.colorScheme.primary
                        else "KIDS OFF" to MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SettingsSection.ADDONS -> listOf(
                        "${settings.addons.count { it.enabled }} ADDONS" to MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SettingsSection.NETWORK -> listOf(
                        settings.dnsMode.label.uppercase() to MaterialTheme.colorScheme.primary
                    )
                    SettingsSection.ADVANCED -> listOf("EXTRA OPTIONS" to MaterialTheme.colorScheme.onSurfaceVariant)
                    SettingsSection.ABOUT -> listOf("v${BuildConfig.VERSION_NAME}" to MaterialTheme.colorScheme.primary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    statusPills.forEach { (text, color) ->
                        InfoPill(text, color, MaterialTheme.colorScheme.surfaceContainerHigh)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                section.subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(12.dp))
            Divider()
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(sectionScroll)
            ) {
                when (section) {
                    SettingsSection.PLAYBACK -> {
                        SettingsGroup("Playback engine", hint = settings.playbackEngine.settingLabel()) {
                        SettingsSelectRow(
                            title = "Preferred engine",
                            description = "MPV needs Android 8+; DRM feeds fall back to built-in",
                            selected = settings.playbackEngine,
                            options = PlaybackEngine.entries,
                            optionLabel = { it.settingLabel() },
                            onSelect = { engine ->
                                vm.saveSettings { it.copy(playbackEngine = engine) }
                            }
                        )
                        // Blank is the in-app player; a stored package that is no
                        // longer installed stays selectable so the pick is visible.
                        val vodPlayers = remember(players, settings.externalVodPlayer) {
                            buildList {
                                add("")
                                players.forEach { add(it.packageName) }
                                if (settings.externalVodPlayer.isNotBlank() &&
                                    none { it == settings.externalVodPlayer }
                                ) {
                                    add(settings.externalVodPlayer)
                                }
                            }
                        }
                        fun vodPlayerLabel(packageName: String): String = when {
                            packageName.isBlank() -> "IN-APP PLAYER"
                            else -> players.firstOrNull { it.packageName == packageName }
                                ?.label?.takeIf { it.isNotBlank() }
                                ?: "$packageName (not installed)"
                        }
                        SettingsSelectRow(
                            title = "VOD default player",
                            description = when {
                                settings.externalVodPlayer.isNotBlank() ->
                                    "Movies and episodes open in the selected app; live stays " +
                                        "built-in and gated streams are relayed on-device"
                                players.isEmpty() ->
                                    "No external video players detected; install one to give " +
                                        "movies and episodes a default player"
                                else ->
                                    "Movies and episodes stay in the built-in player; OPEN WITH " +
                                        "still hands any stream out"
                            },
                            selected = settings.externalVodPlayer,
                            options = vodPlayers,
                            optionLabel = ::vodPlayerLabel,
                            onSelect = { packageName ->
                                vm.saveSettings { it.copy(externalVodPlayer = packageName) }
                            }
                        )
                        }

                        SettingsGroup(
                            "Player signature",
                            hint = settings.playerUserAgent.label
                        ) {
                        SettingsSelectRow(
                            title = "HTTP User-Agent",
                            description = settings.userAgentString.ifBlank { "Stock ExoPlayer signature" },
                            selected = settings.playerUserAgent,
                            options = PlayerUaPreset.entries,
                            optionLabel = { it.label },
                            onSelect = { preset ->
                                vm.saveSettings { it.copy(playerUserAgent = preset) }
                            }
                        )
                        }
                        SettingsGroup(
                            "Stream quality",
                            hint = buildList {
                                if (settings.qualityLimit != QualityLimit.OFF) {
                                    add("UP TO ${settings.qualityLimit.label}")
                                }
                                if (settings.sourceSizeLimit != SourceSizeLimit.OFF) {
                                    add("FILES ≤ ${settings.sourceSizeLimit.label}")
                                }
                            }.joinToString(" · ").ifEmpty { "NO LIMIT" }
                        ) {
                        SettingsSelectRow(
                            title = "Quality exclusion",
                            description = if (settings.qualityLimit == QualityLimit.OFF) {
                                "Every source plays, including 4K and 8K"
                            } else {
                                "Plays ${settings.qualityLimit.label} and below; sources above are skipped. " +
                                    "Built-in and VLC also cap the stream height; MPV caps HLS bitrate as an approximate height limit"
                            },
                            selected = settings.qualityLimit,
                            options = QualityLimit.entries,
                            optionLabel = { it.label },
                            onSelect = { limit ->
                                vm.saveSettings { it.copy(qualityLimit = limit) }
                            }
                        )
                        SettingsSelectRow(
                            title = "File size cap",
                            description = if (settings.sourceSizeLimit == SourceSizeLimit.OFF) {
                                "Stremio addon VOD sources play at any size, like catalog, " +
                                    "direct and live sources"
                            } else {
                                "Skips Stremio addon VOD sources above ${settings.sourceSizeLimit.label}; " +
                                    "sources with no stated size still play. " +
                                    "Catalog, direct and live sources play at any size"
                            },
                            selected = settings.sourceSizeLimit,
                            options = SourceSizeLimit.entries,
                            optionLabel = { it.label },
                            onSelect = { limit ->
                                vm.saveSettings { it.copy(sourceSizeLimit = limit) }
                            }
                        )
                        }
                        SettingsGroup("Low-RAM mode") {
                        SettingsSelectRow(
                            title = "Low-RAM mode",
                            selected = settings.lowRamOverride,
                            options = listOf(null, true, false),
                            optionLabel = { value ->
                                when (value) {
                                    null -> "AUTO"
                                    true -> "FORCE ON"
                                    false -> "FORCE OFF"
                                }
                            },
                            onSelect = { value ->
                                vm.saveSettings { s -> s.copy(lowRamOverride = value) }
                            },
                            description = "Detected: ${if (lowRamDevice) "low-RAM" else "standard"} device"
                        )
                        }
                        SettingsGroup(
                            "Source selection",
                            hint = if (settings.autoPlaySearchedStream) "AUTO" else "MANUAL"
                        ) {
                        SettingsToggleRow(
                            label = "Auto-play searched streams",
                            checked = settings.autoPlaySearchedStream,
                            onChange = { vm.saveSettings { s -> s.copy(autoPlaySearchedStream = it) } },
                            description = if (settings.autoPlaySearchedStream) {
                                "Starts the first retrieved source when the search ends"
                            } else {
                                "Waits for a pick from the retrieved source list"
                            } + " · live tunes directly"
                        )
                        }
                        SettingsGroup(
                            "Bandwidth & buffering",
                            hint = when {
                                settings.weakNetworkPreset -> "WEAK NETWORK"
                                settings.highCapacityBuffer -> "HIGH CAPACITY"
                                else -> settings.bandwidthCap.display
                            }
                        ) {
                        SettingsToggleRow(
                            label = "Weak network",
                            checked = settings.weakNetworkPreset,
                            onChange = { vm.saveSettings { s -> s.withWeakNetworkPreset(it) } },
                            description = if (settings.weakNetworkPreset) {
                                "LEAN buffer · 2 Mbps ceiling · no fast start — all set in one tap"
                            } else {
                                "One tap sets the LEAN buffer, a 2 Mbps cap and no fast start"
                            }
                        )
                        SettingsToggleRow(
                            label = "Fast-start buffering",
                            checked = settings.lowLatency,
                            onChange = { vm.saveSettings { s -> s.copy(lowLatency = it) } },
                            description = "Live IPTV (HLS/TS): 3–10 s window, 1.2 s start, 3 s re-buffer " +
                                "(LEAN live: 2–15 s, 1 s start, 2 s re-buffer); " +
                                "HLS with fast start off relaxes to 6–30 s, 3.5 s start, 6 s re-buffer · " +
                                "HLS/DASH VOD uses the VOD window (15 s / 50 s, 2.5 s start, 5 s re-buffer) · " +
                                "Live anti-burst lowers the video ceiling when the forward buffer drops below 10 s " +
                                "at 720p, 1080p or 4K, and recovers after 30 s of healthy buffer · " +
                                "no LL-HLS/LL-DASH part loading · VLC and MPV use their own live cache"
                        )
                        SettingsToggleRow(
                            label = "Adaptive bitrate (ABR)",
                            checked = settings.abrEnabled,
                            onChange = { vm.saveSettings { s -> s.copy(abrEnabled = it) } },
                            description = "Built-in and VLC step renditions down as bandwidth shifts. " +
                                "MPV picks one rendition and does not use ABR"
                        )
                        SettingsSelectRow(
                            title = "Bandwidth cap",
                            description = settings.bandwidthCap.detail +
                                " Applies to the built-in player and MPV HLS streams; VLC and MPV DASH streams do not use this cap.",
                            selected = settings.bandwidthCap,
                            options = BandwidthCap.entries,
                            optionLabel = { it.display },
                            onSelect = { cap ->
                                vm.saveSettings { it.copy(bandwidthCap = cap) }
                            }
                        )
                        SettingsSelectRow(
                            title = "Video buffer size",
                            description = settings.bufferTier.detail,
                            selected = settings.bufferTier,
                            options = BufferTier.entries,
                            optionLabel = { it.label },
                            onSelect = { tier ->
                                vm.saveSettings { it.copy(bufferTier = tier) }
                            }
                        )
                        SettingsToggleRow(
                            label = "High-capacity buffering (MP4 / MKV)",
                            checked = settings.highCapacityBuffer,
                            onChange = { vm.saveSettings { s -> s.copy(highCapacityBuffer = it) } },
                            description = "30 s fill · 90 s forward · 2.5 s start · 8 s re-buffer; " +
                                "wins over the buffer tier for MP4/MKV, shortened to what the byte budget holds"
                        )
                        }
                        SettingsGroup(
                            "Decoder & audio",
                            hint = settings.decoderType.label.uppercase()
                        ) {
                        SettingsSelectRow(
                            title = "Decoder type",
                            description = settings.decoderType.detail,
                            selected = settings.decoderType,
                            options = DecoderType.entries,
                            optionLabel = { it.label },
                            onSelect = { type ->
                                vm.saveSettings { it.copy(decoderType = type) }
                            }
                        )
                        SettingsToggleRow(
                            label = "Normalize volume",
                            checked = settings.normalizeVolume,
                            onChange = { vm.saveSettings { s -> s.copy(normalizeVolume = it) } },
                            description = "Even loudness curve (−18 dB, 4:1); disables passthrough"
                        )
                        SettingsToggleRow(
                            label = "Force stereo downmix",
                            checked = settings.forceStereoDownmix,
                            onChange = { vm.saveSettings { s -> s.copy(forceStereoDownmix = it) } },
                            description = "Downmixes multichannel audio for TV speakers and soundbars"
                        )
                        }

                    }
                    SettingsSection.APPEARANCE -> {
                        SettingsGroup(
                            "Artwork layout",
                            hint = "${settings.posterOrientation.label.uppercase()} · " +
                                settings.posterSize.label.uppercase()
                        ) {
                        SettingsSelectRow(
                            title = "Orientation",
                            description = "Landscape uses 16:9 backdrops, portrait keeps 2:3 posters",
                            selected = settings.posterOrientation,
                            options = PosterOrientation.entries,
                            optionLabel = { it.label.uppercase() },
                            onSelect = { orientation ->
                                vm.saveSettings { it.copy(posterOrientation = orientation) }
                            }
                        )
                        SettingsSelectRow(
                            title = "Poster size",
                            description = "Rescales every grid, rail and result list",
                            selected = settings.posterSize,
                            options = PosterSize.entries,
                            optionLabel = { it.label.uppercase() },
                            onSelect = { size ->
                                vm.saveSettings { it.copy(posterSize = size) }
                            }
                        )
                        }
                        SettingsGroup(
                            "Library order",
                            hint = "Movies: ${settings.movieSortMode.label} · TV: ${settings.showSortMode.label}"
                        ) {
                            SettingsSelectRow(
                                title = "Sort movies by",
                                description = "Applies to the Movies screen",
                                selected = settings.movieSortMode,
                                options = SortMode.entries,
                                optionLabel = { it.label },
                                onSelect = { mode ->
                                    vm.saveSettings { it.copy(movieSortMode = mode) }
                                }
                            )
                            SettingsSelectRow(
                                title = "Sort TV shows by",
                                description = "Applies to the TV Shows screen",
                                selected = settings.showSortMode,
                                options = SortMode.entries,
                                optionLabel = { it.label },
                                onSelect = { mode ->
                                    vm.saveSettings { it.copy(showSortMode = mode) }
                                }
                            )
                        }
                        SettingsGroup("Accent colour", hint = if (settings.accentColor.isBlank()) "DEFAULT" else settings.accentColor) {
                            var accentDraft by remember(settings.accentColor) { mutableStateOf(settings.accentColor) }
                            val accentValid = accentDraft.isBlank() || accentDraft.trim().matches(Regex("#?([0-9A-Fa-f]{3}|[0-9A-Fa-f]{4}|[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})"))
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Column(Modifier.weight(1f)) {
                                    FieldLabel("Accent colour (hex, e.g. #F4B942)")
                                    TvTextField(
                                        value = accentDraft,
                                        onValueChange = { accentDraft = it },
                                        placeholder = "#F4B942"
                                    )
                                    if (!accentValid) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "Enter a hex colour: #RGB, #RRGGBB or #AARRGGBB",
                                            color = MaterialTheme.colorScheme.error,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvButton(
                                    label = "APPLY",
                                    icon = AppIcon.CHECK,
                                    style = TvButtonStyle.PRIMARY,
                                    compact = true,
                                    enabled = accentValid,
                                    onClick = {
                                        vm.saveSettings { it.copy(accentColor = accentDraft.trim()) }
                                    }
                                )
                                TvButton(
                                    label = "RESET",
                                    icon = AppIcon.CLOSE,
                                    style = TvButtonStyle.GHOST,
                                    compact = true,
                                    onClick = {
                                        accentDraft = ""
                                        vm.saveSettings { it.copy(accentColor = "") }
                                    }
                                )
                            }
                        }
                        SettingsGroup("Interface") {
                            SettingsToggleRow(
                                label = "UI sound effects",
                                checked = settings.uiSounds,
                                onChange = { vm.saveSettings { s -> s.copy(uiSounds = it) } },
                                description = "Ticks on focus and confirm; follows the TV sound-effects volume"
                            )
                        }
                        SettingsGroup(
                            "Subtitles",
                            hint = when (settings.subtitleScale) {
                                0.85f -> "SMALL"
                                1.2f -> "LARGE"
                                else -> "STANDARD"
                            }
                        ) {
                            SettingsSelectRow(
                                title = "Caption size",
                                selected = settings.subtitleScale,
                                options = listOf(0.85f, 1f, 1.2f),
                                optionLabel = {
                                    when (it) {
                                        0.85f -> "SMALL"
                                        1.2f -> "LARGE"
                                        else -> "STANDARD"
                                    }
                                },
                                onSelect = { scale ->
                                    vm.saveSettings { it.copy(subtitleScale = scale) }
                                }
                            )
                            SettingsSelectRow(
                                title = "Caption backdrop",
                                selected = settings.subtitleBackdrop,
                                options = listOf(0, 1, 2),
                                optionLabel = {
                                    when (it) {
                                        0 -> "NONE"
                                        1 -> "DIM"
                                        else -> "BLACK"
                                    }
                                },
                                onSelect = { backdrop ->
                                    vm.saveSettings { it.copy(subtitleBackdrop = backdrop) }
                                }
                            )
                        }
                        SettingsGroup(
                            "Smart search & play",
                            hint = if (settings.contentLanguage.isBlank() && settings.contentCountry.isBlank()) "OFF"
                            else "ON"
                        ) {
                            SettingsSelectRow(
                                title = "Content language",
                                description = "TMDB metadata language and the language matches move up for",
                                selected = ContentLanguage.from(settings.contentLanguage),
                                options = ContentLanguage.entries.toList(),
                                optionLabel = { it.label.uppercase() },
                                onSelect = { language ->
                                    vm.saveSettings { it.copy(contentLanguage = language.code) }
                                    vm.onContentPreferencesChanged()
                                }
                            )
                            SettingsSelectRow(
                                title = "Preferred country",
                                description = "Filters discovery by origin country and picks that market's release dates and ratings",
                                selected = ContentCountry.from(settings.contentCountry),
                                options = ContentCountry.entries.toList(),
                                optionLabel = { it.label.uppercase() },
                                onSelect = { country ->
                                    vm.saveSettings { it.copy(contentCountry = country.code) }
                                    vm.onContentPreferencesChanged()
                                }
                            )
                            SettingsSelectRow(
                                title = "Language rule",
                                description = if (settings.languageRule == LanguageRule.ONLY) {
                                    "Hides every known title in another language; unknown-language titles stay"
                                } else {
                                    "Moves language matches to the top and keeps everything else listed"
                                },
                                selected = settings.languageRule,
                                options = LanguageRule.entries.toList(),
                                optionLabel = { it.label.uppercase() },
                                onSelect = { rule ->
                                    vm.saveSettings { it.copy(languageRule = rule) }
                                    vm.onContentPreferencesChanged()
                                }
                            )
                        }
                        SettingsGroup(
                            "Source order",
                            hint = if (settings.preferLanguageSources) "LANGUAGE FIRST" else "OFF"
                        ) {
                            SettingsToggleRow(
                                label = "Prefer language-tagged sources",
                                checked = settings.preferLanguageSources,
                                onChange = { enabled ->
                                    vm.saveSettings { s -> s.copy(preferLanguageSources = enabled) }
                                },
                                description = "Moves addon streams tagged with the content language, or MULTI, above untagged and foreign ones"
                            )
                        }
                    }
                    SettingsSection.LIBRARY -> {
                        SettingsGroup(
                            "TMDB access",
                            hint = if (settings.hasTmdbAccess) "READY" else "REQUIRED"
                        ) {
                            val keyStored = settings.tmdbApiKey.isNotBlank()
                            val keyMasked = keyStored && keyHidden
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Column(Modifier.weight(1f)) {
                                    FieldLabel("TMDB API key (v3 or v4 bearer)")
                                    TvTextField(
                                        value = if (keyMasked) "*****" else keyDraft,
                                        onValueChange = { if (!keyMasked) keyDraft = it },
                                        placeholder = "e.g. 8f4c1d… or eyJhbGciOi…",
                                        onPaste = { pasted ->
                                            keyDraft = pasted
                                            keyHidden = pasted.isBlank()
                                        }
                                    )
                                    if (keyStored) {
                                        Spacer(Modifier.height(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TvButton(
                                                label = if (keyHidden) "REVEAL" else "HIDE",
                                                icon = if (keyHidden) AppIcon.CIRCLE_FILLED else AppIcon.CIRCLE,
                                                style = TvButtonStyle.GHOST,
                                                compact = true,
                                                onClick = { keyHidden = !keyHidden }
                                            )
                                            TvButton(
                                                label = "CLEAR KEY",
                                                icon = AppIcon.CLOSE,
                                                style = TvButtonStyle.DANGER,
                                                compact = true,
                                                onClick = {
                                                    keyDraft = ""
                                                    keyHidden = false
                                                    vm.saveSettings { it.copy(tmdbApiKey = "") }
                                                    vm.onTmdbSettingsChanged()
                                                }
                                            )
                                        }
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    FieldLabel("Express proxy base URL")
                                    TvTextField(
                                        value = proxyDraft,
                                        onValueChange = { proxyDraft = it },
                                        placeholder = "http://192.168.1.20:8787"
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "Routes TMDB requests through this proxy",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 10.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TvButton(
                                    label = "SAVE ACCESS",
                                    icon = AppIcon.CHECK,
                                    style = TvButtonStyle.PRIMARY,
                                    onClick = {
                                        vm.saveSettings {
                                            it.copy(
                                                tmdbApiKey = keyDraft.trim(),
                                                proxyBaseUrl = proxyDraft.trim().trimEnd('/')
                                            )
                                        }
                                        keyHidden = keyDraft.isNotBlank()
                                        vm.onTmdbSettingsChanged()
                                    }
                                )
                                TvButton(
                                    label = if (test.busy) "TESTING" else "TEST CONNECTION",
                                    glyph = "⌁",
                                    style = TvButtonStyle.SECONDARY,
                                    enabled = !test.busy,
                                    onClick = {
                                        vm.saveSettings {
                                            it.copy(
                                                tmdbApiKey = keyDraft.trim(),
                                                proxyBaseUrl = proxyDraft.trim().trimEnd('/')
                                            )
                                        }
                                        keyHidden = keyDraft.isNotBlank()
                                        vm.testTmdb()
                                    }
                                )
                                Spacer(Modifier.weight(1f))
                                test.message?.let {
                                    InfoPill(
                                        it,
                                        if (test.success) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "The key is stored on this device and sent only to the configured proxy " +
                                    "or TMDB. 18+ filtering lives in the Parental section.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                lineHeight = 15.sp
                            )
                        }
                        SettingsGroup(
                            "Search",
                            hint = "${settings.recentSearches.size} RECENT"
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Terms appear as one-tap chips under Playroom search",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TvButton(
                                    label = "CLEAR HISTORY",
                                    icon = AppIcon.CLOSE,
                                    style = TvButtonStyle.GHOST,
                                    compact = true,
                                    enabled = settings.recentSearches.isNotEmpty(),
                                    onClick = { vm.clearRecentSearches() }
                                )
                            }
                        }

                        SettingsGroup(
                            "Playlists",
                            hint = "${iptvSources.count { it.enabled }} ACTIVE"
                        ) {
                        Text(
                            "Load remote M3U/M3U8 and XSPF playlists, local files or single UDP/RTP/RTSP streams. " +
                                "tvg-id, tvg-name, tvg-logo, group-title and tvg-chno are read from extended M3U; " +
                                "groups become the Live filter chips. XMLTV guides (.xml / .xml.gz) supply now/next.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        if (iptvSources.isEmpty()) {
                            Text(
                                "No IPTV sources yet. Paste a playlist URL, or open a local .m3u/.m3u8/.xspf file.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            iptvSources.forEach { source ->
                                val guide = source.epgUrl.ifBlank { source.extractedEpgUrl }
                                key(source.id) {
                                    IptvSourceCard(
                                        source = source,
                                        guide = guide,
                                        expanded = expandedIptvId == source.id,
                                        autoShift = epgState.autoShifts[source.id],
                                        iptvBusy = iptvBusy,
                                        iptvBusyId = iptvBusyId,
                                        editFocus = iptvEditFocus.getOrPut(source.id) {
                                            FocusRequester()
                                        },
                                        onToggle = {
                                            expandedIptvId =
                                                if (expandedIptvId == source.id) null else source.id
                                        },
                                        onShift = { step ->
                                            val effective = if (source.epgShiftAuto) {
                                                epgState.autoShifts[source.id] ?: 0
                                            } else {
                                                source.epgShiftMinutes
                                            }
                                            vm.setIptvEpgShift(source.id, effective + step)
                                        },
                                        onResetShift = { vm.resetIptvEpgShift(source.id) },
                                        onEdit = {
                                            iptvEditSource = source
                                            iptvFocusReturnId = source.id
                                            railReturnOffset = railScroll.value
                                            paneReturnOffset = sectionScroll.value
                                            iptvEditName = source.name
                                            iptvEditUrl = source.location
                                            iptvEditEpgUrl = source.epgUrl
                                            iptvEditError = null
                                        },
                                        onReload = {
                                            iptvBusyId = source.id
                                            iptvError = null
                                            iptvNotice = null
                                            scope.launch {
                                                val error = vm.refreshIptvSourceNow(source.id)
                                                iptvBusyId = null
                                                if (error == null) {
                                                    iptvNotice = "${source.name} reloaded"
                                                } else {
                                                    iptvError = error
                                                }
                                            }
                                        },
                                        onToggleEnabled = {
                                            vm.setIptvEnabled(source.id, !source.enabled)
                                        },
                                        onRemove = { vm.removeIptvSource(source.id) }
                                    )
                                }
                            }
                        }
                        }
                        SettingsGroup("Add a playlist", hint = "M3U · XSPF · STREAM") {
                        FieldLabel("Add an IPTV source")
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Column(Modifier.weight(0.8f)) {
                                FieldLabel("Display name (optional)")
                                TvTextField(
                                    value = iptvName,
                                    onValueChange = { iptvName = it },
                                    placeholder = "My provider"
                                )
                            }
                            Column(Modifier.weight(1.6f)) {
                                FieldLabel("Playlist URL or local path")
                                TvTextField(
                                    value = iptvUrl,
                                    onValueChange = { iptvUrl = it },
                                    placeholder = "https://provider.example/playlist.m3u"
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        FieldLabel("EPG URL override (optional · XMLTV .xml / .xml.gz)")
                        TvTextField(
                            value = iptvEpgUrl,
                            onValueChange = { iptvEpgUrl = it },
                            placeholder = "https://provider.example/guide.xml.gz"
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvButton(
                                label = "OPEN LOCAL FILE",
                                glyph = "▤",
                                style = TvButtonStyle.SECONDARY,
                                enabled = !iptvBusy,
                                onClick = { filePicker.launch(arrayOf("*/*")) }
                            )
                            TvButton(
                                label = if (iptvBusy) "LOADING PLAYLIST…" else "ADD SOURCE",
                                                                        icon = AppIcon.PLUS,
                                style = TvButtonStyle.PRIMARY,
                                enabled = !iptvBusy,
                                onClick = {
                                    val entered = iptvUrl.trim()
                                    iptvError = null
                                    iptvNotice = null
                                    if (entered.isBlank()) {
                                        iptvError = "Enter a playlist URL or pick a local file"
                                    } else {
                                        iptvBusy = true
                                        scope.launch {
                                            val error = vm.addIptvSource(entered, iptvName, iptvEpgUrl)
                                            iptvBusy = false
                                            if (error == null) {
                                                iptvNotice = "Playlist loaded · channels appear on the Live tab"
                                                iptvUrl = ""
                                                iptvName = ""
                                                iptvEpgUrl = ""
                                            } else {
                                                iptvError = error
                                            }
                                        }
                                    }
                                }
                            )
                            TvButton(
                                label = if (epgState.loading) "EPG LOADING…" else "REFRESH EPG",
                                glyph = "⌁",
                                style = TvButtonStyle.GHOST,
                                enabled = !epgState.loading && iptvSources.any { it.enabled },
                                onClick = { vm.refreshEpg(force = true) }
                            )
                            iptvError?.let {
                                Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                            }
                            iptvNotice?.let {
                                Text(it, color = MaterialTheme.colorScheme.tertiary, fontSize = 11.sp)
                            }
                        }
                        epgState.message?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, lineHeight = 15.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Pipes inject headers per channel: " +
                                "http://host/live.m3u8|User-Agent=VLC/3.0&Referer=https://site. " +
                                "Playlists may declare url-tvg / x-tvg-url / tvg-url to supply the guide " +
                                "automatically. EPG SHIFT detects a guide whose provider stamps every programme " +
                                "with the wrong UTC offset and corrects it; the steppers make that correction " +
                                "manual and AUTO hands the source back to detection. " +
                                "UDP/RTP/RTSP channels open in an external player.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 15.sp
                        )
                        }

                        SettingsGroup("Refresh schedules", hint = "PER SOURCE TYPE") {
                        Text(
                            "Schedules run at launch and every 10 minutes while open.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(14.dp))
                        SyncCadenceRow(
                            title = "Imported lists",
                            summary = "${importSources.size} saved source(s) · MDBList, TMDB lists and JSON manifests",
                            cadence = settings.importsSync,
                            running = SyncTarget.IMPORTS in syncState.running,
                            lastRun = syncState.lastRun[SyncTarget.IMPORTS] ?: 0L,
                            error = syncState.errors[SyncTarget.IMPORTS],
                            onSelect = { vm.setSyncCadence(SyncTarget.IMPORTS, it) },
                            onSyncNow = { vm.syncNow(SyncTarget.IMPORTS) }
                        )
                        Spacer(Modifier.height(10.dp))
                        SyncCadenceRow(
                            title = "IPTV playlists",
                            summary = "${iptvSources.count { it.enabled }} enabled playlist(s) · " +
                                "playlists and their XMLTV guide",
                            cadence = settings.iptvSync,
                            running = SyncTarget.IPTV in syncState.running,
                            lastRun = syncState.lastRun[SyncTarget.IPTV] ?: 0L,
                            error = syncState.errors[SyncTarget.IPTV],
                            onSelect = { vm.setSyncCadence(SyncTarget.IPTV, it) },
                            onSyncNow = { vm.syncNow(SyncTarget.IPTV) }
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Timestamps are stored per type and survive restarts; a source that fails " +
                                "keeps the titles and playlists it already cached.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 15.sp
                        )
                        }


                    }
                    SettingsSection.PARENTAL -> {
                        val hasPin = settings.hasParentalPin
                        SettingsGroup(
                            "Parental PIN",
                            hint = if (hasPin) "CUSTOM" else "DEFAULT 1234"
                        ) {
                        Text(
                            if (hasPin) {
                                "Change or remove the 4-digit PIN that guards Kids Mode, adult " +
                                    "profiles and 18+ titles. Removing it restores the default PIN 1234."
                            } else {
                                "Set a 4-digit PIN to guard Kids Mode, adult profiles and 18+ " +
                                    "titles. Until then the default PIN 1234 applies."
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            if (hasPin) {
                                PinDisplay(
                                    label = "Current PIN",
                                    value = currentPinDraft,
                                    active = pinTarget == "current",
                                    onClick = { pinTarget = "current" },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            PinDisplay(
                                label = if (hasPin) "New PIN" else "PIN",
                                value = newPinDraft,
                                active = pinTarget == "new",
                                onClick = { pinTarget = "new" },
                                modifier = Modifier.weight(1f)
                            )
                            PinDisplay(
                                label = "Confirm PIN",
                                value = confirmPinDraft,
                                active = pinTarget == "confirm",
                                onClick = { pinTarget = "confirm" },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pinTarget == "current" || pinTarget == "new" || pinTarget == "confirm") {
                            Spacer(Modifier.height(10.dp))
                            PinPad(
                                value = when (pinTarget) {
                                    "current" -> currentPinDraft
                                    "confirm" -> confirmPinDraft
                                    else -> newPinDraft
                                },
                                onValueChange = { next ->
                                    pinError = null
                                    when (pinTarget) {
                                        "current" -> currentPinDraft = next
                                        "confirm" -> confirmPinDraft = next
                                        else -> newPinDraft = next
                                    }
                                },
                                modifier = Modifier.width(420.dp)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvButton(
                                label = "SAVE PIN",
                                icon = AppIcon.CHECK,
                                style = TvButtonStyle.PRIMARY,
                                enabled = ParentalPin.isValid(newPinDraft) &&
                                    newPinDraft == confirmPinDraft,
                                onClick = {
                                    pinError = when {
                                        !ParentalPin.isValid(newPinDraft) -> "PIN must be 4 digits"
                                        newPinDraft != confirmPinDraft -> "PINs do not match"
                                        hasPin && !ParentalPin.matches(
                                            currentPinDraft,
                                            settings.parentalPinHash
                                        ) -> "Current PIN is incorrect"
                                        else -> null
                                    }
                                    if (pinError == null) {
                                        vm.saveSettings {
                                            it.copy(parentalPinHash = ParentalPin.hash(newPinDraft))
                                        }
                                        pinNotice = "Parental PIN saved"
                                        currentPinDraft = ""
                                        newPinDraft = ""
                                        confirmPinDraft = ""
                                        pinTarget = ""
                                    } else {
                                        pinNotice = null
                                    }
                                }
                            )
                            if (hasPin) {
                                TvButton(
                                    label = "REMOVE PIN",
                                    icon = AppIcon.CLOSE,
                                    style = TvButtonStyle.DANGER,
                                    compact = true,
                                    onClick = {
                                        if (!ParentalPin.matches(
                                                currentPinDraft,
                                                settings.parentalPinHash
                                            )
                                        ) {
                                            pinNotice = null
                                            pinError = "Enter the current PIN to remove it"
                                        } else {
                                            if (settings.includeAdult) vm.setIncludeAdult(false)
                                            vm.saveSettings { it.copy(parentalPinHash = "") }
                                            currentPinDraft = ""
                                            newPinDraft = ""
                                            confirmPinDraft = ""
                                            pinTarget = ""
                                            adultGateOpen = false
                                            pinError = null
                                            pinNotice = "Parental PIN removed · 18+ hidden"
                                        }
                                    }
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            pinError?.let { InfoPill(it, MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.surfaceContainerHigh) }
                            pinNotice?.let { InfoPill(it, MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.surfaceContainerHigh) }
                        }
                        }
                        SettingsGroup(
                            "Kids mode",
                            hint = if (profile.isKids) "ON · ${profile.name}" else "OFF"
                        ) {
                        SettingsToggleRow(
                            label = "Kids Mode",
                            checked = profile.isKids,
                            onChange = { next ->
                                pinError = null
                                kidsNotice = null
                                if (next) {
                                    val kids = vm.enableKidsMode()
                                    kidsNotice = "Kids Mode on · ${kids.name}"
                                    onKidsModeEnabled()
                                } else if (vm.disableKidsMode()) {
                                    kidsNotice = "Kids Mode off · full catalog restored"
                                } else {
                                    pinError = "Create an adult profile first"
                                }
                            },
                            description = "Approved titles only; Search, Imports and Settings ask for the PIN"
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Whitelist shared by every Kids profile",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            InfoPill("${kidsApproved.size} APPROVED", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.surfaceContainerHigh)
                            TvButton(
                                label = "MANAGE KIDS LIBRARY",
                                icon = AppIcon.SHIELD,
                                style = TvButtonStyle.SECONDARY,
                                compact = true,
                                focusRequester = manageKidsFocus,
                                onClick = onCurateKids
                            )
                        }
                        kidsNotice?.let {
                            Spacer(Modifier.height(10.dp))
                            InfoPill(it, MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.surfaceContainerHigh)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (kidsApproved.isEmpty()) "No titles approved yet"
                                else "Clearing moves every approved title back to the adult library",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TvButton(
                                label = if (confirmClearApproved) "CONFIRM CLEAR" else "CLEAR APPROVED",
                                icon = AppIcon.CLOSE,
                                style = TvButtonStyle.DANGER,
                                compact = true,
                                enabled = kidsApproved.isNotEmpty(),
                                onClick = {
                                    if (confirmClearApproved) {
                                        vm.kidsMode.clearApproved()
                                        confirmClearApproved = false
                                        kidsNotice = "Approved Kids library cleared"
                                    } else {
                                        confirmClearApproved = true
                                    }
                                }
                            )
                        }
                        }
                        SettingsGroup("Maturity") {
                        SettingsToggleRow(
                            label = "Include adult content (18+)",
                            checked = settings.includeAdult,
                            onChange = { next ->
                                pinError = null
                                pinNotice = null
                                if (!next) {
                                    adultGateOpen = false
                                    adultPinDraft = ""
                                    if (pinTarget == "adult") pinTarget = ""
                                    vm.setIncludeAdult(false)
                                } else if (!settings.hasParentalPin) {
                                    pinError = "Set a parental PIN first"
                                } else {
                                    adultGateOpen = true
                                    adultPinDraft = ""
                                    pinTarget = "adult"
                                }
                            },
                            description = "Enabling asks for the parental PIN; disabling never does"
                        )
                        if (adultGateOpen) {
                            Spacer(Modifier.height(10.dp))
                            PinDisplay(
                                label = "Enter parental PIN to enable 18+",
                                value = adultPinDraft,
                                active = pinTarget == "adult",
                                onClick = { pinTarget = "adult" },
                                modifier = Modifier.width(420.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            PinPad(
                                value = adultPinDraft,
                                onValueChange = {
                                    adultPinDraft = it
                                    pinError = null
                                },
                                modifier = Modifier.width(420.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TvButton(
                                    label = "UNLOCK",
                                    glyph = "◆",
                                    style = TvButtonStyle.PRIMARY,
                                    enabled = adultPinDraft.length == 4,
                                    onClick = {
                                        if (ParentalPin.matches(
                                                adultPinDraft,
                                                settings.parentalPinHash
                                            )
                                        ) {
                                            adultGateOpen = false
                                            adultPinDraft = ""
                                            if (pinTarget == "adult") pinTarget = ""
                                            vm.setIncludeAdult(true)
                                            pinNotice = "18+ content enabled"
                                        } else {
                                            adultPinDraft = ""
                                            pinError = "Incorrect PIN"
                                        }
                                    }
                                )
                                TvButton(
                                    label = "CANCEL",
                                    style = TvButtonStyle.GHOST,
                                    compact = true,
                                    onClick = {
                                        adultGateOpen = false
                                        adultPinDraft = ""
                                        if (pinTarget == "adult") pinTarget = ""
                                    }
                                )
                            }
                        }
                        }

                    }
                    SettingsSection.NETWORK -> {
                        SettingsGroup("Resolver", hint = settings.dnsMode.label.uppercase()) {
                        SettingsSelectRow(
                            title = "DNS preset",
                            description = CinemaDns.describe(settings),
                            selected = settings.dnsMode,
                            options = DnsMode.entries,
                            optionLabel = { it.label },
                            onSelect = { mode -> vm.setDnsMode(mode) }
                        )
                        if (settings.dnsMode != DnsMode.SYSTEM) {
                            settings.activeDnsServers.forEach { server ->
                                SettingsInfoRow(title = "Resolver", value = server)
                            }
                        }
                        }
                        SettingsGroup(
                            "Custom servers",
                            hint = "${settings.customDnsServers.size} SAVED"
                        ) {
                        if (settings.dnsMode == DnsMode.CUSTOM) {
                            FieldLabel("Your DNS servers")
                            if (settings.customDnsServers.isEmpty()) {
                                Text(
                                    "No custom servers yet. Add an IP for plain DNS/UDP or an https:// endpoint for DoH.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                settings.customDnsServers.forEach { server ->
                                    key(server) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(CinemaDimens.RowRadius)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                .padding(horizontal = 14.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                server,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TvButton(
                                                label = "REMOVE SERVER",
                                                icon = AppIcon.CLOSE,
                                                style = TvButtonStyle.DANGER,
                                                compact = true,
                                                onClick = { vm.removeCustomDnsServer(server) }
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.weight(1f)) {
                                    TvTextField(
                                        value = dnsDraft,
                                        onValueChange = { dnsDraft = it },
                                        placeholder = "1.1.1.1 or https://dns.example/dns-query"
                                    )
                                }
                                TvButton(
                                    label = "ADD SERVER",
                                                                            icon = AppIcon.PLUS,
                                    style = TvButtonStyle.PRIMARY,
                                    onClick = {
                                        val error = vm.addCustomDnsServer(dnsDraft)
                                        dnsError = error
                                        if (error == null) dnsDraft = ""
                                    }
                                )
                            }
                            dnsError?.let {
                                Spacer(Modifier.height(6.dp))
                                Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                            }
                        } else {
                            Text(
                                "Pick CUSTOM above to add your own resolvers. Preset resolvers " +
                                    "already use DNS-over-HTTPS and need no extra setup.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                        }
                        }
                        SettingsGroup("Connectivity") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvButton(
                                label = if (dnsTest.busy) "TESTING" else "TEST DNS",
                                glyph = "⌁",
                                style = TvButtonStyle.SECONDARY,
                                enabled = !dnsTest.busy,
                                onClick = { vm.testDns() }
                            )
                            dnsTest.message?.let {
                                InfoPill(it, if (dnsTest.success) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.surfaceContainerHigh)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "DNS applies to TMDB and native playback. " +
                                "Plain entries use UDP port 53 unless you add :port; https:// entries use DNS-over-HTTPS " +
                                "to bypass ISP filtering. Falls back to the system resolver if a server fails.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 15.sp
                        )
                        }
                        }
                        SettingsSection.ADDONS -> {
                        SettingsGroup(
                            "Registered addons",
                            hint = "${settings.addons.count { it.enabled }} ACTIVE"
                        ) {
                        Text(
                            "Addons publish direct streams through /stream/{type}/{id}.json. Enabled " +
                                "addons are queried for every title and their links appear in the player " +
                                "source picker.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        if (settings.addons.isEmpty()) {
                            Text(
                                "No addons registered yet. Paste a manifest URL such as " +
                                    "https://addon.example/manifest.json to start.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            settings.addons.forEachIndexed { index, addon ->
                                key(addon.id) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(CinemaDimens.RowRadius))
                                            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f))
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "${index + 1}",
                                            color = MaterialTheme.colorScheme.primary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                addon.name.ifBlank { "Unnamed addon" },
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                addon.manifestUrl,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        TvButton(
                                            label = "▲",
                                            style = TvButtonStyle.GHOST,
                                            compact = true,
                                            enabled = index > 0,
                                            onClick = { vm.moveAddon(addon.id, -1) }
                                        )
                                        TvButton(
                                            label = "▼",
                                            style = TvButtonStyle.GHOST,
                                            compact = true,
                                            enabled = index < settings.addons.lastIndex,
                                            onClick = { vm.moveAddon(addon.id, 1) }
                                        )
                                        TvButton(
                                            label = if (addon.enabled) "ACTIVE" else "PAUSED",
                                            style = if (addon.enabled) {
                                                TvButtonStyle.SECONDARY
                                            } else {
                                                TvButtonStyle.GHOST
                                            },
                                            compact = true,
                                            onClick = { vm.toggleAddon(addon.id) }
                                        )
                                        TvButton(
                                            label = "REMOVE",
                                            icon = AppIcon.CLOSE,
                                            style = TvButtonStyle.GHOST,
                                            compact = true,
                                            onClick = { vm.deleteAddon(addon.id) }
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Order is search priority: the addon at the top answers first when the player " +
                                "builds its source list. Use ▲ / ▼ to move an addon.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 15.sp
                        )

                        }
                        SettingsGroup("Register an addon", hint = "MANIFEST URL") {
                        FieldLabel("Stremio addon")
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Column(Modifier.weight(0.8f)) {
                                FieldLabel("Display name (optional)")
                                TvTextField(
                                    value = addonName,
                                    onValueChange = { addonName = it },
                                    placeholder = "Community addon"
                                )
                            }
                            Column(Modifier.weight(1.6f)) {
                                FieldLabel("Manifest URL")
                                TvTextField(
                                    value = addonUrl,
                                    onValueChange = { addonUrl = it },
                                    placeholder = "https://addon.example/manifest.json"
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvButton(
                                label = if (addonBusy) "CHECKING…" else "VALIDATE + ADD",
                                                                        icon = AppIcon.PLUS,
                                style = TvButtonStyle.PRIMARY,
                                enabled = !addonBusy,
                                onClick = {
                                    val entered = addonUrl.trim()
                                    addonError = null
                                    addonNotice = null
                                    if (entered.isBlank()) {
                                        addonError = "Enter the addon manifest URL"
                                    } else {
                                        addonBusy = true
                                        scope.launch {
                                            val outcome = runCatching {
                                                withTimeoutOrNull(12_000L) {
                                                    StremioAddons.loadManifest(entered)
                                                } ?: throw IllegalStateException("Addon did not answer in time")
                                            }
                                            addonBusy = false
                                            outcome.onSuccess { manifest ->
                                                if (!manifest.supportsStreams && !manifest.supportsSubtitles && !manifest.supportsCatalogs) {
                                                    addonError =
                                                        "Manifest has no stream, subtitle or catalog resource · nothing to use"
                                                } else {
                                                    val error = vm.addAddon(
                                                        manifest.name.ifBlank { addonName },
                                                        entered,
                                                        manifest.logo.orEmpty()
                                                    )
                                                    if (error == null) {
                                                        addonNotice = "${manifest.name} " +
                                                            "${manifest.version} registered"
                                                        addonName = ""
                                                        addonUrl = ""
                                                    } else {
                                                        addonError = error
                                                    }
                                                }
                                            }.onFailure {
                                                addonError = it.message ?: "Could not reach the addon manifest"
                                            }
                                        }
                                    }
                                }
                            )
                            addonError?.let {
                                Text(it, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                            }
                            addonNotice?.let {
                                Text(it, color = MaterialTheme.colorScheme.tertiary, fontSize = 11.sp)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "The manifest answers with name, version, resources, types and idPrefixes. " +
                                "Addon ids follow Stremio's convention (tmdb:550, tmdb:1399:1:1), so no extra " +
                                "configuration is needed per title.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 15.sp
                        )
                        }

                        SettingsGroup(
                            "Source badges",
                            hint = if (badgeCatalog.isEmpty) "OPTIONAL"
                            else "${badgeCatalog.badges.size} BADGES"
                        ) {
                        Text(
                            "Badges are the wide pill images pinned to each source card (WEB-DL, HDR, " +
                                "Atmos…). Point the app at a JSON document listing a pattern and image " +
                                "per badge; patterns are matched against the stream name and description.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        FieldLabel("Badge document URL")
                        TvTextField(
                            value = badgeDraft,
                            onValueChange = {
                                badgeDraft = it
                                badgeError = null
                            },
                            placeholder = BADGE_SAMPLE,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvButton(
                                label = if (badgeState.busy) "LOADING…" else "LOAD BADGES",
                                glyph = "◈",
                                style = TvButtonStyle.PRIMARY,
                                enabled = !badgeState.busy,
                                onClick = { badgeError = vm.saveBadgeSource(badgeDraft) }
                            )
                            TvButton(
                                label = "EXAMPLE",
                                style = TvButtonStyle.GHOST,
                                compact = true,
                                enabled = !badgeState.busy,
                                onClick = {
                                    badgeDraft = BADGE_SAMPLE
                                    badgeError = vm.saveBadgeSource(BADGE_SAMPLE)
                                }
                            )
                            if (badgeCatalog.badges.isNotEmpty()) {
                                TvButton(
                                    label = "REFRESH",
                                    icon = AppIcon.REFRESH,
                                    style = TvButtonStyle.SECONDARY,
                                    compact = true,
                                    enabled = !badgeState.busy,
                                    onClick = { vm.refreshBadges() }
                                )
                            }
                            if (badgeDraft.isNotBlank() || badgeCatalog.badges.isNotEmpty()) {
                                TvButton(
                                    label = "CLEAR",
                                    icon = AppIcon.CLOSE,
                                    style = TvButtonStyle.DANGER,
                                    compact = true,
                                    enabled = !badgeState.busy,
                                    onClick = {
                                        badgeDraft = ""
                                        badgeError = vm.saveBadgeSource("")
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        val badgeMessage = badgeError ?: badgeState.message
                        if (badgeMessage != null) {
                            Text(
                                badgeMessage,
                                color = if (badgeError != null || badgeState.failed) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.tertiary,
                                fontSize = 11.sp
                            )
                        } else if (badgeDraft.isNotBlank()) {
                            Text(
                                "Press LOAD BADGES to fetch the document and preview its images.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        } else {
                            Text(
                                "No badge source set. Source cards fall back to plain text.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }
                        if (badgeCatalog.badges.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            badgeCatalog.sections().take(3).forEach { (group, entries) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        group.name.uppercase(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 9.sp,
                                        letterSpacing = 1.2.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.width(110.dp)
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        entries.take(8).forEach { badge ->
                                            AsyncImage(
                                                model = badge.imageUrl,
                                                contentDescription = badge.name,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.height(22.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                            }
                            Text(
                                "Matched live against stream text; up to " +
                                    "${StreamBadgeCatalog.BADGES_PER_CARD} badges per card.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }
                        }

                        SettingsGroup("Refresh schedule", hint = "PER SOURCE TYPE") {
                        Text(
                            "Schedules run at launch and every 10 minutes while open.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(14.dp))
                        SyncCadenceRow(
                            title = "Stremio addons",
                            summary = "${settings.addons.count { it.enabled }} enabled addon(s) · " +
                                "manifests and published catalogs",
                            cadence = settings.addonsSync,
                            running = SyncTarget.ADDONS in syncState.running,
                            lastRun = syncState.lastRun[SyncTarget.ADDONS] ?: 0L,
                            error = syncState.errors[SyncTarget.ADDONS],
                            onSelect = { vm.setSyncCadence(SyncTarget.ADDONS, it) },
                            onSyncNow = { vm.syncNow(SyncTarget.ADDONS) }
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "The timestamp is stored per type and survives restarts; an addon that " +
                                "fails keeps the titles it already cached.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 15.sp
                        )
                        }

                    }
                    SettingsSection.ADVANCED -> {
                        // The same resolver the player builds from, so these
                        // rows report what a stream will actually get rather
                        // than re-deriving it beside the player.
                        val lowRamResolved = settings.lowRamOverride ?: lowRamDevice
                        val progressiveProfile = remember(settings, lowRamResolved, totalRamBytes) {
                            playbackProfile(
                                settings,
                                settings.decoderType,
                                adaptive = false,
                                lowRam = lowRamResolved,
                                totalRamBytes = totalRamBytes
                            )
                        }
                        val adaptiveProfile = remember(settings, lowRamResolved, totalRamBytes) {
                            playbackProfile(
                                settings,
                                settings.decoderType,
                                adaptive = true,
                                lowRam = lowRamResolved,
                                totalRamBytes = totalRamBytes
                            )
                        }
                        // Fast start keeps the low-latency gates for live only;
                        // HLS/DASH VOD resolves the file-class window above.
                        val adaptiveLiveProfile = remember(settings, lowRamResolved, totalRamBytes) {
                            playbackProfile(
                                settings,
                                settings.decoderType,
                                adaptive = true,
                                lowRam = lowRamResolved,
                                totalRamBytes = totalRamBytes,
                                live = true
                            )
                        }
                        SettingsGroup(
                            "Playback details",
                            hint = if (settings.lowRamOverride == null) "AUTO" else "MANUAL"
                        ) {
                        SettingsInfoRow(
                            title = "MP4 / MKV load control",
                            value = describeBuffer(progressiveProfile)
                        )
                        SettingsInfoRow(
                            title = "HLS / MPEG-DASH load control",
                            value = describeBuffer(adaptiveProfile)
                        )
                        if (describeBuffer(adaptiveLiveProfile) != describeBuffer(adaptiveProfile)) {
                            SettingsInfoRow(
                                title = "Live channels load control",
                                value = describeBuffer(adaptiveLiveProfile)
                            )
                        }
                        SettingsInfoRow(
                            title = "VLC / MPV cache (MP4 / MKV)",
                            value = describeNativeCache(progressiveProfile)
                        )
                        SettingsInfoRow(
                            title = "VLC / MPV cache (HLS / DASH)",
                            value = describeNativeCache(adaptiveProfile)
                        )
                        if (describeNativeCache(adaptiveLiveProfile) != describeNativeCache(adaptiveProfile)) {
                            SettingsInfoRow(
                                title = "VLC / MPV cache (live)",
                                value = describeNativeCache(adaptiveLiveProfile)
                            )
                        }
                        SettingsInfoRow(
                            title = "Buffer memory budget",
                            value = describeMemoryBudget(progressiveProfile)
                        )
                        SettingsToggleRow(
                            label = "Next up follows furthest watched",
                            checked = settings.nextUpFurthestWatched,
                            onChange = { vm.saveSettings { s -> s.copy(nextUpFurthestWatched = it) } },
                            description = "Suggests the episode after the furthest one watched"
                        )
                        }
                        SettingsGroup(
                            "Hardware & display",
                            hint = when {
                                settings.amlogicFix && settings.frameRateMatching -> "FIX · AFR"
                                settings.amlogicFix -> "AMLOGIC FIX"
                                settings.frameRateMatching -> "AFR"
                                else -> "STOCK"
                            }
                        ) {
                        SettingsToggleRow(
                            label = "Amlogic fix (tunneling)",
                            checked = settings.amlogicFix,
                            onChange = { vm.saveSettings { s -> s.copy(amlogicFix = it) } },
                            description = "Forces the MediaCodec direct path in the built-in, VLC and MPV engines"
                        )
                        SettingsToggleRow(
                            label = "Auto frame rate matching (AFR)",
                            checked = settings.frameRateMatching,
                            onChange = { vm.saveSettings { s -> s.copy(frameRateMatching = it) } },
                            description = "Built-in, VLC and MPV match the display to the source rate (23.976 / 24 / 50 / 60 Hz); Android 12+ switches seamlessly on QMS-capable TVs"
                        )
                        SettingsToggleRow(
                            label = "Unrestricted battery usage",
                            checked = batteryExempt,
                            onChange = { exempt ->
                                batteryNotice = null
                                if (exempt) {
                                    if (!PowerPolicy.requestExemption(context)) {
                                        batteryNotice =
                                            "No battery panel on this device · wake locks still hold"
                                    }
                                } else {
                                    PowerPolicy.openList(context)
                                }
                            },
                            description = batteryNotice ?: if (batteryExempt) {
                                "Doze exemption granted · background limits cannot cut sockets or clear buffers"
                            } else {
                                "Asks Android to exempt the player from Doze and background app limits"
                            }
                        )
                        }
                        SettingsGroup(
                            "Storage",
                            hint = cacheBreakdown?.let { formatCacheSize(it.totalBytes) }
                        ) {
                        SettingsToggleRow(
                            label = "Clear caches on exit",
                            checked = settings.clearCacheOnExit,
                            onChange = { vm.saveSettings { s -> s.copy(clearCacheOnExit = it) } },
                            description = "Drops the poster image cache and the app cache directory when you leave the home screen."
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TvButton(
                                label = "CLEAR CACHE NOW",
                                icon = AppIcon.CLOSE,
                                style = TvButtonStyle.SECONDARY,
                                compact = true,
                                onClick = {
                                    cacheNotice = null
                                    scope.launch {
                                        val freed = withContext(Dispatchers.IO) { CacheCleaner.clear(context) }
                                        cacheBreakdown =
                                            withContext(Dispatchers.IO) { CacheCleaner.breakdown(context) }
                                        cacheNotice = "Freed ${formatCacheSize(freed)}"
                                    }
                                }
                            )
                            Text(
                                cacheBreakdown?.let { "Cache ${formatCacheSize(it.totalBytes)}" }
                                    ?: "Measuring cache…",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                            cacheNotice?.let {
                                Text(it, color = MaterialTheme.colorScheme.tertiary, fontSize = 11.sp)
                            }
                        }
                        cacheBreakdown?.let { breakdown ->
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Scratch ${formatCacheSize(breakdown.scratchBytes)} · " +
                                    "IntroDB ${formatCacheSize(breakdown.introDbBytes)} · " +
                                    "Transport ${formatCacheSize(breakdown.transportMemoryBytes)} · " +
                                    "Health ${formatCacheSize(breakdown.channelHealthBytes)} · " +
                                    "Episodes ${formatCacheSize(breakdown.episodeBytes)} · " +
                                    "Logs ${formatCacheSize(breakdown.logBytes)}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvButton(
                                    label = "ARTWORK ${formatCacheSize(breakdown.imagesBytes)}",
                                    glyph = "▤",
                                    style = TvButtonStyle.GHOST,
                                    compact = true,
                                    enabled = breakdown.imagesBytes > 0,
                                    onClick = {
                                        clearCachePart("Artwork cleared") {
                                            CacheCleaner.clearImages(context)
                                        }
                                    }
                                )
                                TvButton(
                                    label = "CHANNEL LISTS ${formatCacheSize(breakdown.channelBytes)}",
                                    glyph = "≡",
                                    style = TvButtonStyle.GHOST,
                                    compact = true,
                                    enabled = breakdown.channelBytes > 0,
                                    onClick = {
                                        clearCachePart("Channel lists cleared") {
                                            CacheCleaner.clearIptvChannelCaches(context)
                                        }
                                    }
                                )
                                TvButton(
                                    label = "GUIDE INDEX ${formatCacheSize(breakdown.guideIndexBytes)}",
                                    glyph = "◷",
                                    style = TvButtonStyle.GHOST,
                                    compact = true,
                                    enabled = breakdown.guideIndexBytes > 0,
                                    onClick = {
                                        clearCachePart("Guide index cleared") {
                                            CacheCleaner.clearGuideIndex(context)
                                        }
                                    }
                                )
                                TvButton(
                                    label = "EPISODE CACHE ${formatCacheSize(breakdown.episodeBytes)}",
                                    glyph = "☰",
                                    style = TvButtonStyle.GHOST,
                                    compact = true,
                                    enabled = breakdown.episodeBytes > 0,
                                    onClick = {
                                        clearCachePart("Episode cache cleared") {
                                            CacheCleaner.clearEpisodes(context)
                                        }
                                    }
                                )
                                TvButton(
                                    label = "LOGS ${formatCacheSize(breakdown.logBytes)}",
                                    glyph = "L",
                                    style = TvButtonStyle.GHOST,
                                    compact = true,
                                    enabled = breakdown.logBytes > 0,
                                    onClick = {
                                        clearCachePart("Logs cleared") {
                                            CacheCleaner.clearLogs(context)
                                        }
                                    }
                                )
                            }
                        }
                        }
                        SettingsGroup("Subtitle providers", hint = "OPTIONAL") {
                            var subtitleNotice by remember { mutableStateOf<String?>(null) }
                            FieldLabel("OpenSubtitles API key (optional)")
                            TvTextField(
                                value = openSubtitlesDraft,
                                onValueChange = { openSubtitlesDraft = it },
                                placeholder = "REST API v1 key"
                            )
                            Spacer(Modifier.height(8.dp))
                            FieldLabel("SubDL API key (optional)")
                            TvTextField(
                                value = subdlDraft,
                                onValueChange = { subdlDraft = it },
                                placeholder = "SubDL API key"
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                TvButton(
                                    label = "SAVE PROVIDERS",
                                    icon = AppIcon.CHECK,
                                    style = TvButtonStyle.PRIMARY,
                                    compact = true,
                                    onClick = {
                                        scope.launch {
                                            vm.saveSettings { s ->
                                                s.copy(
                                                    openSubtitlesApiKey = openSubtitlesDraft.trim(),
                                                    subdlApiKey = subdlDraft.trim()
                                                )
                                            }
                                            val osResult = if (openSubtitlesDraft.isBlank()) null else testOpenSubtitlesKey(openSubtitlesDraft)
                                            val subdlResult = if (subdlDraft.isBlank()) null else testSubdlKey(subdlDraft)
                                            subtitleNotice = buildString {
                                                append("Saved")
                                                osResult?.let { append(" · OpenSubtitles: ${if (it) "OK" else "FAIL"}") }
                                                subdlResult?.let { append(" · SubDL: ${if (it) "OK" else "FAIL"}") }
                                            }
                                        }
                                    }
                                )
                                subtitleNotice?.let { note ->
                                    Text(note, color = MaterialTheme.colorScheme.tertiary, fontSize = 11.sp)
                                }
                            }
                        }
                        SettingsGroup(
                            "Channel health",
                            hint = if (deadChannels.isEmpty()) "ALL RESPONDING" else "${deadChannels.size} DEAD"
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (deadChannels.isEmpty()) {
                                            "Every cached channel answered its last probe. Failed channels " +
                                                "stay listed until you forget them."
                                        } else {
                                            "${deadChannels.size} channel(s) failed repeated probes and are hidden " +
                                                "from Live. Forgetting them drops their entries and logos."
                                        },
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp
                                    )
                                    if (deadEntries.isNotEmpty()) {
                                        Spacer(Modifier.height(8.dp))
                                        deadEntries.take(12).forEach { (key, entry) ->
                                            Text(
                                                "•  ${entry.label.ifBlank { key }} · " +
                                                    "${entry.failures}/$DEAD_CHANNEL_FAILURES failed tries",
                                                color = MaterialTheme.colorScheme.error,
                                                fontSize = 11.sp,
                                                lineHeight = 15.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (deadEntries.size > 12) {
                                            Text(
                                                "+ ${deadEntries.size - 12} more",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }
                                TvButton(
                                    label = "FORGET DEAD",
                                    glyph = "⌫",
                                    style = TvButtonStyle.GHOST,
                                    compact = true,
                                    enabled = deadChannels.isNotEmpty(),
                                    onClick = { vm.forgetDeadChannels(deadChannels) }
                                )
                            }
                        }
                        SettingsGroup("Full backup & restore", hint = "ALL APP DATA") {
                        Text(
                            "Export profiles, IPTV playlists, add-ons, settings, favorites, " +
                                "watch history and live continue data in one JSON file. " +
                                "Restore replaces all of this data on this TV.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "The backup contains API keys, the parental PIN hash and playlist links. " +
                                "Keep the file private.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 15.sp
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvButton(
                                label = "EXPORT FULL BACKUP .JSON",
                                glyph = "⇩",
                                style = TvButtonStyle.SECONDARY,
                                enabled = !fullBackupBusy,
                                onClick = {
                                    fullBackupBusy = true
                                    scope.launch {
                                        val result = runCatching {
                                            withContext(Dispatchers.IO) {
                                                JsonBackup.writeToDownloads(
                                                    context,
                                                    "cinema-backup-${JsonBackup.timestamp()}.json",
                                                    vm.exportFullBackup()
                                                )
                                            }
                                        }
                                        fullBackupBusy = false
                                        result.onSuccess {
                                            fullBackupFailed = false
                                            fullBackupNotice = "Full backup exported → $it"
                                        }.onFailure {
                                            fullBackupFailed = true
                                            fullBackupNotice = "Export failed: ${it.message ?: "unknown error"}"
                                        }
                                    }
                                }
                            )
                            TvButton(
                                label = "RESTORE FULL BACKUP .JSON",
                                glyph = "⇧",
                                style = TvButtonStyle.PRIMARY,
                                enabled = !fullBackupBusy,
                                onClick = {
                                    fullBackupImport.launch(
                                        arrayOf("application/json", "text/plain", "*/*")
                                    )
                                }
                            )
                        }
                        fullBackupNotice?.let { notice ->
                            Spacer(Modifier.height(10.dp))
                            Text(
                                notice,
                                color = if (fullBackupFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                                fontSize = 11.sp
                            )
                        }
                        }
                        SettingsGroup("Settings transfer", hint = "JSON FILE") {
                        Text(
                            "Export only the app configuration — access, appearance, playback, " +
                                "network, decoder and addons — as a JSON file, or restore a previous " +
                                "settings export.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvButton(
                                label = "EXPORT SETTINGS .JSON",
                                glyph = "⇩",
                                style = TvButtonStyle.SECONDARY,
                                onClick = {
                                    val json = settingsJson(settings)
                                    scope.launch {
                                        val result = runCatching {
                                            withContext(Dispatchers.IO) {
                                                JsonBackup.writeToDownloads(
                                                    context,
                                                    "cinema-settings-${JsonBackup.timestamp()}.json",
                                                    json
                                                )
                                            }
                                        }
                                        result.onSuccess {
                                            backupFailed = false
                                            backupNotice = "Settings exported → $it"
                                        }.onFailure {
                                            backupFailed = true
                                            backupNotice = "Export failed: ${it.message ?: "unknown error"}"
                                        }
                                    }
                                }
                            )
                            TvButton(
                                label = "IMPORT SETTINGS .JSON",
                                glyph = "⇧",
                                style = TvButtonStyle.PRIMARY,
                                onClick = {
                                    settingsImport.launch(
                                        arrayOf("application/json", "text/plain", "*/*")
                                    )
                                }
                            )
                        }
                        backupNotice?.let { notice ->
                            Spacer(Modifier.height(10.dp))
                            Text(
                                notice,
                                color = if (backupFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                                fontSize = 11.sp
                            )
                        }
                        }
                        SettingsGroup("Scope & restore") {
                        Text(
                            "The settings export contains your TMDB key, proxy URL, PIN hash and " +
                                "addon list. Keep the file private.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 15.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Restoring settings replaces only the current settings immediately. " +
                                "Profiles, playlists, favorites and history stay — use Full backup " +
                                "above to move all app data.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            lineHeight = 15.sp
                        )
                        }
                        SettingsGroup(
                            "External players",
                            hint = when {
                                players.isEmpty() -> "NONE DETECTED"
                                else -> "${players.count { it.packageName !in settings.disabledExternalPlayers }} " +
                                    "OF ${players.size} ENABLED"
                            }
                        ) {
                        FieldLabel("External player hand-off")
                        Text(
                            if (players.isEmpty()) {
                                "No external video players detected. Install any video player " +
                                    "(Just Player, VLC, MPV, MX Player, …); the system chooser still opens from " +
                                    "OPEN WITH inside the player."
                            } else {
                                "OPEN WITH inside the player lists the system chooser first, then " +
                                    "the enabled players below. The app player pauses and resumes where " +
                                    "it left off when you come back. Streams carrying headers are relayed " +
                                    "on-device so players that ignore the header list still play them."
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                        if (players.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Turn a player off to hide it from OPEN WITH. The system chooser " +
                                    "and the URL copy stay available.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                lineHeight = 15.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            players.forEach { player ->
                                val enabled = player.packageName !in settings.disabledExternalPlayers
                                SettingsToggleRow(
                                    label = player.label.ifBlank { player.packageName },
                                    checked = enabled,
                                    onChange = { on ->
                                        vm.saveSettings { s ->
                                            s.copy(
                                                disabledExternalPlayers = if (on) {
                                                    s.disabledExternalPlayers - player.packageName
                                                } else {
                                                    (s.disabledExternalPlayers + player.packageName).distinct()
                                                }
                                            )
                                        }
                                    },
                                    description = if (enabled) {
                                        "Shown in OPEN WITH · ${player.packageName}"
                                    } else {
                                        "Hidden from OPEN WITH · ${player.packageName}"
                                    }
                                )
                            }
                            if (players.all { it.packageName in settings.disabledExternalPlayers }) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "All players are hidden. OPEN WITH shows the system chooser " +
                                        "and the URL copy.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.sp,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvButton(
                                label = "PREVIEW HLS",
                                icon = AppIcon.PLAY,
                                style = TvButtonStyle.SECONDARY,
                                onClick = { onPreviewStream(HLS_SAMPLE, "HLS Sample Stream") }
                            )
                            TvButton(
                                label = "PREVIEW DASH",
                                icon = AppIcon.PLAY,
                                style = TvButtonStyle.SECONDARY,
                                onClick = { onPreviewStream(DASH_SAMPLE, "MPEG-DASH Sample Stream") }
                            )
                        }
                        }
                    }
                    SettingsSection.ABOUT -> {
                        val release = update.release
                        SettingsGroup(
                            "Updates",
                            hint = when {
                                update.downloading -> "${(update.progress * 100).toInt()}%"
                                release != null -> "v${release.tag.removePrefix("v")}"
                                update.checking -> "CHECKING"
                                update.upToDate -> "UP TO DATE"
                                update.noRelease -> "NO RELEASE"
                                update.error != null ->
                                    if (InstallFailure.isSignatureMismatch(update.error)) {
                                        "SIGNATURE MISMATCH"
                                    } else {
                                        "OFFLINE"
                                    }
                                else -> "GITHUB"
                            }
                        ) {
                            SettingsToggleRow(
                                label = "Check GitHub releases",
                                checked = settings.autoUpdateCheck,
                                onChange = { vm.saveSettings { s -> s.copy(autoUpdateCheck = it) } },
                                description = "Syncs with github.com/M3UCurator/StreamLine-Cinema at startup"
                            )
                            Text(
                                when {
                                    update.downloading ->
                                        "Downloading v${release?.tag?.removePrefix("v")} · " +
                                            "${(update.progress * 100).toInt()}%"
                                    release != null ->
                                        "v${release.tag.removePrefix("v")} is available · " +
                                            formatCacheSize(release.asset?.size ?: 0)
                                    update.checking -> "Checking the latest published release…"
                                    update.upToDate -> "Up to date · v${BuildConfig.ITERATION}"
                                    update.noRelease ->
                                        "No release published yet · publish one at " +
                                            "github.com/M3UCurator/StreamLine-Cinema/releases"
                                    update.error != null -> update.error.orEmpty()
                                    else -> "Check now to compare with the latest GitHub release."
                                },
                                color = if (update.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                            if (update.installStarted) {
                                Text(
                                    "Installer opened · confirm the update in the system dialog",
                                    color = MaterialTheme.colorScheme.tertiary,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TvButton(
                                    label = "CHECK NOW",
                                    icon = AppIcon.REFRESH,
                                    style = TvButtonStyle.GHOST,
                                    compact = true,
                                    enabled = !update.checking && !update.downloading,
                                    onClick = { vm.checkForUpdates() }
                                )
                                if (release != null && !update.downloading) {
                                    TvButton(
                                        label = "DOWNLOAD & INSTALL",
                                        icon = AppIcon.DOWNLOAD,
                                        style = TvButtonStyle.PRIMARY,
                                        compact = true,
                                        onClick = { vm.downloadAndInstallUpdate() }
                                    )
                                }
                            }
                            if (update.downloading) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(top = 10.dp)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(CinemaDimens.PillRadius))
                                        .background(Color.White.copy(alpha = 0.10f))
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(update.progress.coerceIn(0f, 1f))
                                            .height(3.dp)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                        }
                        SettingsGroup("Application", hint = "v${BuildConfig.VERSION_NAME}") {
                            Text(
                                "StreamLine Cinema · a leanback TV client for TMDB discovery, " +
                                    "Stremio addons and IPTV playlists.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Version ${BuildConfig.VERSION_NAME} · ${Build.SUPPORTED_ABIS.firstOrNull() ?: "android"}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }
                        SettingsGroup("Capabilities") {
                            Text(
                                "ExoPlayer, VLC and MPV handle HLS, MPEG-DASH and progressive files, " +
                                    "with an FFmpeg decoder option and external player hand-off through " +
                                    "the system chooser. Every control is focusable for D-pad remotes; " +
                                    "the left rail switches settings sections.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }

                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    pendingFullBackup?.let { document ->
        Dialog(
            onDismissRequest = { if (!fullBackupBusy) pendingFullBackup = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            val cancelFocus = remember { FocusRequester() }
            LaunchedEffect(document) {
                delay(100)
                runCatching { cancelFocus.requestFocus() }
            }
            Column(
                modifier = Modifier
                    .width(540.dp)
                    .clip(RoundedCornerShape(CinemaDimens.CardRadius)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(24.dp)
            ) {
                Text(
                    "Restore full backup?",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = CinemaType.SectionTitle
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "This replaces all profiles, IPTV playlists, add-ons, settings, favorites, " +
                        "watch history and live continue data on this TV with the contents of " +
                        "“$pendingBackupName”. The file contains API keys, the parental PIN hash " +
                        "and playlist links. Keep it private.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = CinemaType.Body
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "${countLabel(document.summary.profiles, "profile")} · " +
                        "${countLabel(document.summary.favorites, "favorite")} · " +
                        "${countLabel(document.summary.playlists, "playlist")} · " +
                        "${countLabel(document.summary.addons, "add-on")}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvButton(
                        "RESTORE",
                        style = TvButtonStyle.DANGER,
                        enabled = !fullBackupBusy,
                        onClick = {
                            fullBackupBusy = true
                            scope.launch {
                                val result = runCatching { vm.restoreFullBackup(document) }
                                fullBackupBusy = false
                                pendingFullBackup = null
                                result.onSuccess { restored ->
                                    val restoredSettings = vm.settings.value
                                    keyDraft = restoredSettings.tmdbApiKey
                                    keyHidden = restoredSettings.tmdbApiKey.isNotBlank()
                                    proxyDraft = restoredSettings.proxyBaseUrl
                                    badgeDraft = restoredSettings.badgeSourceUrl
                                    confirmClearApproved = false
                                    fullBackupFailed = false
                                    fullBackupNotice = "Restored ${countLabel(restored.profiles, "profile")} · " +
                                        "${countLabel(restored.favorites, "favorite")} · " +
                                        "${countLabel(restored.playlists, "playlist")} · " +
                                        "${countLabel(restored.addons, "add-on")}"
                                }.onFailure { error ->
                                    fullBackupFailed = true
                                    fullBackupNotice = "Restore failed: ${error.message ?: "invalid backup file"}"
                                }
                            }
                        }
                    )
                    TvButton(
                        "CANCEL",
                        style = TvButtonStyle.SECONDARY,
                        enabled = !fullBackupBusy,
                        focusRequester = cancelFocus,
                        onClick = { pendingFullBackup = null }
                    )
                }
            }
        }
    }

    iptvEditSource?.let { source ->
        IptvEditDialog(
            source = source,
            name = iptvEditName,
            location = iptvEditUrl,
            epgUrl = iptvEditEpgUrl,
            busy = iptvEditBusy,
            error = iptvEditError,
            onNameChange = { iptvEditName = it },
            onLocationChange = {
                iptvEditUrl = it
                iptvEditError = null
            },
            onEpgChange = { iptvEditEpgUrl = it },
            onPickFile = { editFilePicker.launch(arrayOf("*/*")) },
            onDismiss = {
                if (!iptvEditBusy) {
                    iptvFocusReturnId = source.id
                    iptvEditSource = null
                    iptvFocusTick++
                }
            },
            onSave = {
                val entered = iptvEditUrl.trim()
                iptvError = null
                iptvNotice = null
                if (entered.isBlank()) {
                    iptvEditError = "Enter a playlist URL or pick a local file"
                } else {
                    iptvEditError = null
                    iptvEditBusy = true
                    scope.launch {
                        val error = vm.updateIptvSource(source.id, entered, iptvEditName, iptvEditEpgUrl)
                        iptvEditBusy = false
                        if (error == null) {
                            val saved = vm.iptvSources.value.firstOrNull { it.id == source.id }
                            val label = saved?.name?.takeIf { it.isNotBlank() } ?: "Playlist"
                            iptvNotice = "$label saved · ${saved?.channelCount ?: source.channelCount} channels"
                            iptvFocusReturnId = source.id
                            iptvEditSource = null
                            iptvFocusTick++
                        } else {
                            iptvEditError = error
                        }
                    }
                }
            }
        )
    }
}

