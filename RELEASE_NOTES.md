# StreamLine Cinema v12.238

## New in 12.238 — Full stream URL in info and stronger live anti-burst

- **Full stream URL in Stream info.** The URL row now shows the complete URL instead of a shortened one. A COPY button copies the URL to the clipboard.
- **Earlier live bitrate reduction.** The live anti-burst guard now lowers the video ceiling when the forward buffer drops below 10 s instead of 6 s.
- **Slower recovery.** Recovery waits for 30 s of healthy buffer instead of 20 s.
- **Safer bitrate target.** The reduced ceiling is 60% of the measured rate instead of 70%.
- These changes apply at 720p, 1080p and 4K.

# StreamLine Cinema v12.237

## New in 12.237 — Pipe headers reach every request and quality pill shows track detail

- **Pipe headers now travel on every request.** A derived OkHttp client adds pipe headers through a network interceptor, so the initial request, redirects, segments and chunks all carry them. The shared clients are not mutated. The cache holds at most 16 derived clients.
- **Pipe headers no longer duplicate.** The default request properties keep the other headers, so a pipe header is sent once.
- **Quality pill shows detail.** The top-bar pill now shows the tier plus the active height or bitrate, for example `AUTO 1080p` or `FHD 3.42 Mbps`.
- **Hold OK opens video track picker.** Holding OK on the pill opens the Stream quality panel with an Auto option and one row per supported video track. The panel shows size, bitrate and frame rate.
- **Pinned tracks clear on preset press.** A pinned video track is cleared when a quality preset is chosen, so the preset ceiling applies again.

# StreamLine Cinema v12.236

## New in 12.236 — Settings cleanup and addon-only file size cap

- **The file size cap skips only Stremio addon VOD sources.** Catalog sources, direct URLs and live sources now ignore the File size cap under Stream quality, even when their label carries a size token. A cap falls back to the full addon list only when every addon source is above it and no other source can play, such as a catalog stream that passes the quality limit.
- **Settings text now names the scope.** The File size cap row says it applies to Stremio addon VOD sources only. The Stream quality group hint also shows the active file size cap.
- **Addons and Network are now separate sections.** The Addons section holds registered addons, the addon form, Source badges and the Stremio addon refresh schedule. The Network section holds DNS and connectivity. An old saved Network choice opens the Network section.
- **Groups moved to the right sections.** Player signature now sits in Playback after Playback engine. Low-RAM mode now sits in Playback below Stream quality. Subtitles (Caption size and Caption backdrop) moved from Playback to Appearance, below Interface. Source badges moved from Advanced to Addons, below Register an addon.
- **Refresh schedules are split.** Library keeps the Imported lists and IPTV playlists schedules. The Stremio addons schedule now sits in Addons.
- **External players toggles.** The Advanced group called Diagnostics is now External players. Each detected player has an on/off switch. A player that is off is hidden from OPEN WITH, its hand-off retry chain and the External players hint count. The system chooser and the URL copy stay available. The VOD default player still opens its chosen app.
- **Removed a misplaced info row.** The static Ranking scope note at the bottom of Playback is gone. Ranking rules did not change.

# StreamLine Cinema v12.235

## New in 12.235 — Title fallback for dead addon TMDB ids

- **Dead addon numeric ids fall back to title and year.** When a numeric addon TMDB id returns 404 or 410, the card is matched by its title and year instead. The match uses the same exact-title, year-within-one rule and session cache.
- **The card gets a working id and metadata.** The found match fills the card and gives stream search a verified TMDB id. The dead id is remembered for the session, so a later load skips its failing request.

# StreamLine Cinema v12.234

## New in 12.234 — Title fallback for Playroom addon cards

- **Addon cards find their TMDB record by title and year.** When an addon card id gives no TMDB record, the app now searches TMDB by the card title and year. A title must match the card title exactly, and the year must be within one year. Cards with a known numeric TMDB id keep that id.
- **Bare cards fill and streams verify the id.** A found match fills the card poster and metadata. The match TMDB id also lets stream search verify the IMDb id.
- **Lookups are cached per session.** A match or a clean miss is asked only once, so a Playroom refresh does not repeat the search.

# StreamLine Cinema v12.233

## New in 12.233 — Playroom genre filters and addon metadata

- **Genres match all selected chips.** Playroom genre filters now require every selected genre to match a title. The same rule applies to TMDB discover results.
- **Addon cards fill from TMDB.** Addon catalog cards with a resolved TMDB id now get missing posters, overview, rating, genres and year from TMDB. Addon values that already exist stay in place.

# StreamLine Cinema v12.232

## New in 12.232 — VLC relay for extra headers

- **VLC sends Cookie, Origin and other headers.** When a stream needs headers that libVLC cannot send itself (only User-Agent and Referer), VLC now plays through the local relay. This works for HLS and for progressive http/https streams.
- **Direct play stays direct.** VLC with only User-Agent and Referer still plays direct. DASH and SmoothStreaming with extra headers show a clear relay error instead of dropping the headers.

# StreamLine Cinema v12.231

## New in 12.231 — #EXTVLCOPT playlist fix

- **Options above #EXTINF.** `#EXTVLCOPT` headers placed before `#EXTINF` now apply to the next channel. They end with that channel.
- **Pipe suffix merge.** `#EXTVLCOPT` headers now merge into a URL that already has a pipe suffix. The suffix value wins on a shared name, and only missing names are added.

# StreamLine Cinema v12.230

## New in 12.230 — Quality preset and live guard fixes

- **Preset fits the stream.** A saved preset now applies only when the current stream offers it. On other streams the player uses AUTO and the pill, panel and cycle follow that. The saved choice is kept for streams that offer it.
- **Seeks do not lower live quality.** The live anti-burst guard ignores throughput, rebuffer and buffer checks for 10 seconds after a user seek, a scrub or Jump to live. A real burst after that still lowers the cap.

# StreamLine Cinema v12.229

## New in 12.229 — Saved quality preset

- **Remembered Quality pill.** The OSD Quality pill now saves your choice (AUTO, FHD, HD or SD) and uses it on every stream and live channel.
- **Anti-burst respects your quality.** The live guard keeps the chosen quality's target bitrate: 10 Mbps for FHD, 5 Mbps for HD and 2 Mbps for SD. AUTO still lets the guard lower the bitrate freely.

# StreamLine Cinema v12.228

## New in 12.228 — Live Continue always plays the live edge

- **Always live.** Live Continue Watching in Home and in the Live tab now always opens the latest edge of the channel.
- **No saved live position.** The app no longer stores a playhead for live channels. The card shows a simple "Watch live now" label. Old saved positions and old backups are ignored.

# StreamLine Cinema v12.227

## New in 12.227 — Live memory cap on roomy devices

- **Bounded live memory.** On roomy devices live now has a 192 MiB byte cap, half the app heap at most. The 60 s window still fits at 1080p and at 4K up to about 26 Mbps. Higher bitrates stop at the cap, so a 4K feed cannot use the whole heap.

# StreamLine Cinema v12.226

## New in 12.226 — Live anti-burst

- **Deeper live buffer.** Live streams now buffer up to 60 s to ride out bursty lines.
- **Automatic bitrate guard.** The player watches live delivery and lowers the video bitrate when the line bursts or drops, then raises it again when the buffer is healthy.
- **Low-RAM safe.** The byte budget still caps memory on low-RAM boxes, and the buffer thresholds follow the planned window.

# StreamLine Cinema v12.225

## New in 12.225 — Overflow menu grouping and Audio panel

- **Overflow menu grouping.** Overflow items are grouped into sections with unique icons.
- **Confirmation dialog.** Destructive actions ask for confirmation.
- **Network submenu.** Reset network and Wi-Fi settings combined into one Network panel.
- **Audio panel.** Refined section order and spacing.

# StreamLine Cinema v12.224

## New in 12.224 — Overflow menu migration

- **Overflow menu.** Migrated the OSD overflow menu and its rows to solid Material surfaces.

# StreamLine Cinema v12.223

## New in 12.223 — Accent colour and subtitle provider checks

- **Accent colour validation.** The accent colour field now accepts #RGB, #RRGGBB and #AARRGGBB, with a clear error for other input.
- **Subtitle provider test.** The Save providers button now tests each API key and reports OK or FAIL.

# StreamLine Cinema v12.222

## New in 12.222 — User accent colour

- **Accent colour setting.** Settings -> Appearance now has an Accent colour field. Enter any hex colour (e.g. #F4B942) and press APPLY to recolour the app; RESET returns to the default.

# StreamLine Cinema v12.221

## New in 12.221 — Solid Material surfaces and system accent

- **Solid Material surfaces.** Ordinary content surfaces now use solid Material surfaces instead of glass. Focus rings and scaling still work for TV D-pad navigation.
- **System accent colour.** The app now follows the system accent colour on Android 12 and later.

# StreamLine Cinema v12.220

## New in 12.220 — Live failover fix

- **Live channels switch source again.** When the error panel shows on a live channel, the player switches to the next source by itself. Movies and shows keep the TRY NEXT SOURCE button.

# StreamLine Cinema v12.219

## New in 12.219 — Browse by Provider

- **Browse by Provider.** Home now has a Browse by Provider row with service logos. Select a service to open a full page of its US movies and TV shows.
- **More titles as you scroll.** The provider page loads the next page when you scroll near the end of the grid. It keeps your place and your focus while the new titles load.
- **D-pad UP in provider titles.** UP moves to the poster in the row above, and the grid scrolls to it. Only the first row moves to BACK.
- **Back returns to the provider.** Leaving a provider page puts focus back on the same provider tile on Home.
- **Prime Video provider fix.** Prime Video now uses provider id 9.
- **Rail order.** Playing Today, More Like This and provider titles show current-year titles first, then the newest.
- **Settings and Home cleanup.** Settings groups are reordered, and the bottom SETTINGS button is gone from Home.

# StreamLine Cinema v12.202

## New in 12.202 — Sleep timer and cache-at-exit

- **Player sleep timer.** The player overflow menu now has a Sleep timer row with Off, 15, 30, 45, 60, 90 minutes and End of programme for live TV. The app exits when the timer ends.
- **Cache clearing at exit.** Cache is cleared on exit when enabled, including from the player, without clearing on a normal player close.

# StreamLine Cinema v12.201

## New in 12.201 — Backup, D-pad focus and Live continue

- **Full backup and restore.** Settings can export all app data to one backup file and restore it later.
- **D-pad focus pass.** Controls now take focus on pointer press. NumPadEnter and Spacebar also activate focused controls. New focused Compose tests cover buttons, chips, toggle rows, profile tiles, settings and favorites.
- **Continue watching for Live.** The app remembers the last tuned channel and shows it on Home as a Live continue card. The card reloads when Home gets focus, and a continue entry older than 5 minutes tunes fresh.
- **Episode details fix.** Cached episodes with a title or runtime count as complete, so episode thumbnails and details show again.
- **Home library cleanup.** The Hall row is gone from Home. Library filters are merged, and sort order is stored per screen.
- **Tests.** Added unit tests for live continue freshness and full backup, plus focused Compose tests for the main controls and screens.

# StreamLine Cinema v12.184

## New in 12.184 — Cache sizes and channel auto-skip

- **Cache breakdown.** Settings now shows scratch, IntroDB, transport and health cache sizes.
- **Channel auto-skip.** A failed tune now tries the next non-dead channel.

# StreamLine Cinema v12.183

## New in 12.183 — Network retry and Up Next guards

- **Retry now during parked waits.** The network recovery button now retries immediately during a parked 429 wait, with a ticking countdown.
- **Up Next hand-off guards.** Arming and wall-clock hand-off guards are now pure, testable helpers.

# StreamLine Cinema v12.182

## New in 12.182 — IPTV fixes review

- **Refined IPTV fixes.** Live scroll reset now skips the first run, number-entry zapping uses a compact digit check, and overflow recovery rows skip when busy.

# StreamLine Cinema v12.181

## New in 12.181 — IPTV fixes

- **Live list resets on group/source switch.** Switching IPTV group or source now scrolls the channel list back to the top.
- **Number-entry zapping.** Typing digits on a remote tunes to that channel number in the live player; Enter confirms, otherwise it confirms after a short pause.
- **Network recovery in overflow menu.** The player overflow menu now has Reset network and Wi-Fi settings rows.

# StreamLine Cinema v12.180

## New in 12.180 — Full playlist in player sidebar

- **Full playlist reaches the player.** Opening an IPTV channel from any group now hands the whole playlist to the player, so the sidebar renders every group chip instead of only the active group. The Live screen still shows only the selected group.
- **Tests.** Added an instrumented test that loads a multi-group IPTV playlist, selects a non-All group, and asserts all groups are present in the player playlist while the Live list stays filtered. Added a sidebar test that renders every group chip from a full playlist opened on a non-All group.

# StreamLine Cinema v12.179

## New in 12.179 — Sidebar group memory and launcher icon

- **Remembered sidebar group.** The sidebar keeps the last selected provider group across reopens instead of jumping back to the current channel's group, while still showing every group chip. A missing remembered group falls back to "All".
- **Adaptive launcher icon.** The app icon now uses an adaptive icon with the screen, play triangle, and gold bar kept in the safe zone, plus a vector fallback for older devices.

# StreamLine Cinema v12.178

## New in 12.178 — Cache cleaner and Up Next guard

- **Cache cleaner covers new caches.** Clearing the cache now also drops intro skip-segment data, transport verdicts, channel health marks, the live-stream cache, the guide cache and parked stream URLs, so the reported total matches what is freed.
- **Up Next guard.** Playing the next episode no longer re-triggers the Up Next modal, and the hand-off flag clears on a failed tune or after a safety timeout so the modal cannot stay hidden.

# StreamLine Cinema v12.177

## New in 12.177 — Live tune and network reset fixes

- **Shared in-flight prefetch.** A tune that lands while a neighbouring channel prefetch is running reuses that lookup instead of running a second one. If the prefetch is cancelled while the tune is still active, the tune resolves the channel itself.
- **Network reset keeps 429 waits.** Resetting the network no longer clears a parked 429 wait while the stream URL is still parked; it waits for that window before re-preparing. Offline TVs skip the wait and the host backoff clear.
- **Sidebar tuning path.** OK tuning no longer sends duplicate addon lookups, and the sidebar keeps stable focus during tuning.

# StreamLine Cinema v12.176

## New in 12.176 — Sidebar group chips and focus

- **Group chips follow the provider playlist.** The sidebar shows every playlist group as a chip in one scrollable row: All first, then each non-blank category in playlist order. Blank categories fall under All. The active chip scrolls into view.
- **Sidebar opens on the current group.** The sidebar starts on the current channel's category and focuses the current channel row. Rows do not tune on focus; only OK tunes, and playback continues behind the sidebar.
- **Chip preview, OK and D-pad down.** Focus on a chip previews that group from its first channel without tuning. OK confirms the group and focuses its first channel. D-pad down from a chip enters its first channel. D-pad up from the first channel returns to the active chip, scrolling the chip row when needed.
- **Stable channel focus in long groups.** D-pad up and down move one channel at a time. Rows that are not on screen yet are scrolled into view before focus moves, so focus never stops.
- **Focus tests.** Added Compose tests for chip preview, chip OK, D-pad handoff, off-screen chip return, and up/down movement across uncomposed rows.

# StreamLine Cinema v12.172

## New in 12.172 — Sidebar D-pad and scroll fixes

- **Sidebar open focus is stable.** Initial scroll and focus now run once per open, not on every active-channel change.
- **Focus groups are explicit.** The category row and channel list use focus groups so D-pad Up leaves the list cleanly into the category row.
- **Lighter rows.** Channel rows no longer scale during focus, so fast zapping and scrolling back to the first channel do not stall.
- **Playlist reload resets the group.** The sidebar group resets to All on reload so a stale group cannot hide channels.

# StreamLine Cinema v12.171

## New in 12.171 — Sidebar categories and D-pad navigation

- **All playlist categories in the sidebar.** The player receives the full channel list (minus hidden and kids-restricted channels) so the sidebar can jump across every category, not just the filtered view.
- **D-pad navigation between categories and channels.** Down from a category chip opens its first channel; Up from the first channel returns to the category strip; Left and Right move between categories.
- **Large-list scrolling.** Focused channel rows and the active category chip scroll into view, even far down a group.

# StreamLine Cinema v12.170

## New in 12.170 — Channel sidebar performance and focus

- **Sidebar handles large channel lists.** Groups are built in one pass, filtering avoids repeated scans, and the category strip scrolls the active chip into view.
- **Sidebar focus is cleaner.** Removed redundant key handling and dead focus aliases.

# StreamLine Cinema v12.169

## New in 12.169 — Detail back button focus

- **Detail back button releases focus.** Reordered the pinned detail top bar ahead of the scrolling content and routed D-pad Down from BACK to the Play button.

# StreamLine Cinema v12.168

## New in 12.168 — Sidebar focus fix

- **Sidebar focus wiring.** Gated the OSD while the channel sidebar is open, and restored focus to the Channels pill on dismiss so the sidebar cannot deadlock focus.

# StreamLine Cinema v12.167

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists.

## New in 12.167 — In-player channel sidebar

- **Channel sidebar in the live player.** A vertical channel rail now opens over a live stream (bottom-right CHANNELS pill) so channels can be browsed and tuned without stopping playback. The rail scrolls to and focuses the current channel on open, group pills jump between categories, tuning happens only on OK, and Back closes the rail. Added `ChannelSidebar.kt` and an instrumented focus test.

# StreamLine Cinema v12.164

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists.

## New in 12.164 — Network recovery flow and VLC/MPV quality presets

- **Network reset and reconnect.** Network failures now show a recovery card. Reset Network saves the playback checkpoint, aborts active proxy streams, evicts HTTP pools, applies a short per-host guard after 429 throttling, checks validated Wi-Fi/Ethernet connectivity, and re-prepares at the saved position. Live checkpoints ignore the playhead and return to the live edge.
- **Wi-Fi Settings fallback.** Open Wi-Fi Settings saves the checkpoint to disk before leaving the app. Returning with a validated network starts the in-app reconnect from that checkpoint. If the TV is still offline, the card keeps the checkpoint and focuses the settings button again. The fallback tries Wi-Fi Settings, then Wireless Settings, then main Settings.
- **Checkpoint restore.** A checkpoint is scoped to its media and stream, restores VOD position and audio/subtitle picks after an app or player rebuild, and clears only after recovered playback is playing.
- **Quality presets on VLC and MPV.** The top-bar Quality pill now cycles AUTO, FHD, HD and SD on adaptive streams for VLC and MPV too, within the configured quality limit. VLC applies the preset as a resolution ceiling and rebuilds the engine; MPV applies it as an HLS bitrate ceiling. The built-in player keeps its existing track-based quality behavior.

## Assets

The release carries `Cinema<ddMMyy>v12.164.apk` (armeabi-v7a), `Cinema<ddMMyy>v12.164.arm64-v8a.apk` (arm64-v8a) and `Cinema<ddMMyy>v12.164-allabis.apk` (all ABIs). All three use the same Android debug certificate as earlier releases.

# StreamLine Cinema v12.163

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists.

## New in 12.163 — Live IPTV fast-zap profile and quality cycle toggle

- **Live IPTV profile.** Live HLS and TS streams now use a 3–10 s window with a 1.2 s start, a 3 s re-buffer and a 0 s back buffer. LEAN live keeps 2–15 s with 1 s / 2 s, HLS with fast start off keeps 6–30 s with 3.5 s / 6 s, and low-RAM live uses the live profile under its byte budget. The Settings Fast-start text lists these values.
- **Stream quality cycle.** OK on the top-bar Quality pill cycles AUTO, FHD, HD and SD on live and adaptive streams. Each step applies the combined preset, quality-limit, bandwidth-cap and dropped-frame ceiling at once, and ABR stays free to step below a fixed preset. VOD with several sources cycles source quality, and the pill is hidden for VLC and MPV when they cannot change quality.

## Assets

The release carries `Cinema<ddMMyy>v12.163.apk` (armeabi-v7a), `Cinema<ddMMyy>v12.163.arm64-v8a.apk` (arm64-v8a) and `Cinema<ddMMyy>v12.163-allabis.apk` (all ABIs). All three use the same Android debug certificate as earlier releases.

# StreamLine Cinema v12.162

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists.

## New in 12.162 — Live IPTV back buffer removed

- **Live keeps no rewind tail.** Live IPTV windows now use a 0 s back buffer, since live streams do not use rewind. This cuts memory use and keeps channel zaps fast.
- **VOD profile updated.** VOD now uses a 15 s / 50 s window with a 2.5 s start and 5 s re-buffer.

## Assets

The release carries `Cinema<ddMMyy>v12.162.apk` (armeabi-v7a), `Cinema<ddMMyy>v12.162.arm64-v8a.apk` (arm64-v8a) and `Cinema<ddMMyy>v12.162-allabis.apk` (all ABIs). All three use the same Android debug certificate as earlier releases.

# StreamLine Cinema v12.161

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists.

## New in 12.161 — Automated D-pad focus tests

- **Instrumented focus tests.** Added Compose UI tests for PinDialog, Import, Favorites, Library, KidsCuration, ProfileGate and Detail entry focus, plus removal-recovery checks for Favorites and Library. Tests use a shared `ScreenTestSetup` helper and seeded data.

## Assets

The release carries `Cinema<ddMMyy>v12.161.apk` (armeabi-v7a), `Cinema<ddMMyy>v12.161.arm64-v8a.apk` (arm64-v8a) and `Cinema<ddMMyy>v12.161-allabis.apk` (all ABIs). All three use the same Android debug certificate as earlier releases.

# StreamLine Cinema v12.160

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists.

## New in 12.160 — Aspect ratio cycle button in the player top bar

- **Aspect ratio in the top bar.** The player top bar now has an aspect-ratio button between the quality chip and the CC button. OK cycles Fit, Fill, Zoom and 16:9, and the button label shows the current mode. The redundant Aspect ratio row is removed from the overflow menu.

## Assets

The release carries `Cinema<ddMMyy>v12.160.apk` (armeabi-v7a), `Cinema<ddMMyy>v12.160.arm64-v8a.apk` (arm64-v8a) and `Cinema<ddMMyy>v12.160-allabis.apk` (all ABIs). All three use the same Android debug certificate as earlier releases.

# StreamLine Cinema v12.159

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists.

## New in 12.159 — Audio track discovery and consolidated Audio & sound

- **Audio tracks discovered from the player.** The player now reads audio track groups from `player.currentTracks` and exposes `AudioTrackOption` with label, language, channel count, selection state and track group. The audio track picker and saved audio pick restore use these discovered tracks.
- **One Audio & sound panel.** The separate Audio track, Audio preset, Picture & sound and Stereo downmix overflow rows are replaced by one Audio & sound row that opens the Tools panel with audio track chips, stereo downmix toggle, picture settings, equalizer preset and volume.

## Assets

The release carries `Cinema<ddMMyy>v12.159.apk` (armeabi-v7a), `Cinema<ddMMyy>v12.159.arm64-v8a.apk` (arm64-v8a) and `Cinema<ddMMyy>v12.159-allabis.apk` (all ABIs). All three use the same Android debug certificate as earlier releases.

# StreamLine Cinema v12.158

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists.

## New in 12.158 — Player OSD subtitles toggle, overflow reorder and Favorites fixes

- **Subtitles/CC in the top bar.** The player top bar now has a CC button between the quality chip and lock. OK toggles captions on and off (gold when on). Hold OK opens the full Subtitles panel, so track picker, sync, style and files keep an entry point. The redundant Subtitles row is removed from the overflow menu.
- **Overflow menu reordered.** Rows now run Playback source, Playback engine, Open in external player, Picture in picture, Stream route, Aspect ratio, Playback speed (VOD only), Stream quality, Audio track, Audio preset, Picture & sound, Stereo downmix, Jump to live (live only), Reload stream, Stream info, Stats for nerds, Lock controls.
- **Favorites screen fixes.** Removal now asks first with a REMOVE / KEEP dialog and a reserved hint line. Focus moves to a neighbour card after removal, and remove mode turns off when the last card goes. Entry and fallback focus claim the page on first visit and after the grid empties. The REMOVE TITLES / DONE button keeps a fixed width. Filter chips snap in a LazyRow with 8 dp gaps and group semantics. The header stacks at large font. Empty state and grid use stable keys and the design gutter.

## Assets

The release carries `Cinema<ddMMyy>v12.158.apk` (armeabi-v7a), `Cinema<ddMMyy>v12.158.arm64-v8a.apk` (arm64-v8a) and `Cinema<ddMMyy>v12.158-allabis.apk` (all ABIs). All three use the same Android debug certificate as earlier releases.

# StreamLine Cinema v12.157

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists.

## New in 12.157 — Minimal three-zone player OSD

- **The OSD has three zones.** The top bar holds Back, a one-line title, the quality chip, lock and ⋮. The centre holds the transport row: VOD has previous, 10 s back, play/pause, 10 s forward and next; Live has CH−, play/pause and CH+. The bottom bar has elapsed time, the scrub track and total duration on VOD, and a LIVE badge with channel number, name and current EPG title on Live.
- **All secondary controls live in one overflow menu.** Audio track, subtitles, aspect ratio (Fit, Fill, Zoom, 16:9), playback speed (VOD only), audio preset, playback source, stream quality, picture & sound, playback engine, external player, stereo downmix, stream route, jump to live, PiP, stream info, stats, lock and reload. The menu is made only while open, pauses auto-dismiss, keeps D-pad focus inside its list and scrolls the focused row into view. Back closes it and returns focus to ⋮.
- **Less work while hidden and while playing.** The OSD and overflow menu leave composition when hidden. The playhead poll writes only the bottom bar state, so the running clock never recomposes the top bar, transport, menu or video surface. Playback and the PlayerView are never rebuilt by an OSD change.
- **D-pad order and removals.** Up and Down move top, centre and bottom (Live skips the bottom bar). Back closes the menu, then the OSD, then leaves playback. Removed: the right-hand overflow sheet, the old header (meta line, clock, network bitrate) and dock, the full-screen scrim, and the focus flags they used.

## Assets

The release carries `Cinema<ddMMyy>v12.157.apk` (armeabi-v7a), `Cinema<ddMMyy>v12.157.arm64-v8a.apk` (arm64-v8a) and `Cinema<ddMMyy>v12.157-allabis.apk` (all ABIs). All three use the same Android debug certificate as earlier releases.

# StreamLine Cinema v12.156

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists.

## New in 12.156 — Live screen audit fixes

- **Guide overlay owns focus.** The guide replaces the main screen while open, so the header, sidebar and rows behind it cannot take focus or OK presses. Focus starts on the first guide row (or CLOSE when empty), and Back returns focus to GUIDE.
- **Focus returns after a removed control.** CLEAR DEAD, hide channel, hide group, hide list, unhide, search CLEAR and SHOW ALL now move focus to the next or remembered row. The search field, the first sidebar entry or the HIDDEN button takes focus when no row is left.
- **ARRANGE covers the whole rail.** OK no longer plays a channel in ARRANGE, a hint line lists the keys, and groups, lists and extra chips reorder with Left/Right. Each press moves one visible step, even past hidden, starred or searched-out rows.
- **Fit and consistency.** The header status line stops at two lines so actions stay on screen, table and guide column widths grow up to 1.5× font, row shapes use the design radius tokens, the guide status dialog stops at 430 dp and scrolls, and the Hidden panel opens on the first UNHIDE button with two-line labels. Sidebar rows tell screen readers about the long-press menu.

## Assets

The release carries `Cinema<ddMMyy>v12.156.apk` (armeabi-v7a), `Cinema<ddMMyy>v12.156.arm64-v8a.apk` (arm64-v8a) and `Cinema<ddMMyy>v12.156-allabis.apk` (all ABIs). All three use the same Android debug certificate as earlier releases.

# StreamLine Cinema v12.155

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists.

## New in 12.155 — Settings accordion and audit fixes

- **Settings groups fold away.** Each group header is a focus button with focus ring, focus/select sounds, a chevron and an Expanded/Collapsed screen-reader state. Open/closed is saved per group and survives tab switches; on first visit one group per section starts open.
- **Less scrolling, stable layout.** Long option menus scroll inside a 220 dp window so the trigger stays on screen, descriptions and info values wrap, badge previews wrap with FlowRow, pill radii use the design tokens, dynamic lists keep stable keys, quick D-pad input on the rail is no longer pulled back, and returning from Kids Curation opens the Kids mode group before focusing its button.

## Assets

The release carries `Cinema<ddMMyy>v12.155.apk` (armeabi-v7a), `Cinema<ddMMyy>v12.155.arm64-v8a.apk` (arm64-v8a) and `Cinema<ddMMyy>v12.155-allabis.apk` (all ABIs). All three use the same Android debug certificate as earlier releases.

# StreamLine Cinema v12.154

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists.

## New in 12.154 — Library and UI stability work

- **Library screen audit fixes.** The library now asks before removing a title (REMOVE / KEEP, KEEP focused by default), groups addon filter chips with an All chip and group semantics, uses one count wording (title/titles and series/series), uses a neutral hint colour and keys every grid header item.
- **Library focus and layout.** Three focus surfaces (All grid, My Movies rail, Discover/Popular) restore the one the viewer left; the grid column count is measured inside BoxWithConstraints using the same rule as GridCells.Adaptive; the REMOVE TITLES / DONE button keeps a fixed width measured by TvButton itself; sort chips snap in a LazyRow; addon filters wrap with FlowRow.
- **Home and Detail fixes from the earlier pass.** Held backdrops, fixed title/tagline/synopsis slots, capped episode panes, pinned top bar, static skeletons and a 120 ms focus tween. Components gained a firstFocusRequester parameter on PosterRow and a reserved-label width on TvButton.

## Assets

The release carries `Cinema<ddMMyy>v12.154.apk` (armeabi-v7a), `Cinema<ddMMyy>v12.154.arm64-v8a.apk` (arm64-v8a) and `Cinema<ddMMyy>v12.154-allabis.apk` (all ABIs). All three use the same Android debug certificate as earlier releases.

# StreamLine Cinema v12.153

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists.

## New in 12.153 — old installs pick the 32-bit APK again

- **GitHub lists release assets sorted by name.** Because `-arm64-v8a` sorts before `.apk`, the updater shipped in 12.148 (and up to 12.151) picked the arm64 APK on a 32-bit TV and failed with `no matching ABIs`.
- **The arm64 APK now uses a dot suffix.** It is named `Cinema<ddMMyy>v12.153.arm64-v8a.apk`. The plain `Cinema<ddMMyy>v12.153.apk` now sorts before it, so older armeabi-v7a installs pick the 32-bit APK. The updater in 12.152 and newer accepts both the old `-arm64-v8a` and the new `.arm64-v8a` name.
- **No app code changes are needed for the old installs.** Install 12.153 once from the in-app update; later updates use the ABI-aware picker.

## Assets

The release carries `Cinema<ddMMyy>v12.153.apk` (armeabi-v7a), `Cinema<ddMMyy>v12.153.arm64-v8a.apk` (arm64-v8a) and `Cinema<ddMMyy>v12.153-allabis.apk` (all ABIs). All three use the same Android debug certificate as earlier releases.

---

# StreamLine Cinema v12.152

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists.

## New in 12.152 — ABI-correct updates and release builds

- **Update check follows the installed ABI.** The app now records its build ABI flavor and uses the installed native library path when the flavor is unknown. An armeabi-v7a install picks the 32-bit APK, an arm64-v8a install picks the arm64 APK, and an all-ABI install stays on the all-ABI APK. This fixes the `no matching ABIs` install error.
- **Release workflow always builds all three APKs.** The 32-bit job now passes `-Pabi=armeabi-v7a` explicitly. The three build jobs no longer skip when the version tag already exists.

## Assets

The release carries `Cinema<ddMMyy>v12.152.apk` (armeabi-v7a), `Cinema<ddMMyy>v12.152-arm64-v8a.apk` (arm64-v8a) and `Cinema<ddMMyy>v12.152-allabis.apk` (all ABIs). All three use the same Android debug certificate as earlier releases.

---

# StreamLine Cinema v12.150

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.150 — arm64 release builds

- **arm64-v8a APK in every release.** The GitHub release workflow now builds and publishes `Cinema<ddMMyy>v12.150-arm64-v8a.apk` alongside the 32-bit and all-ABI APKs. The release gate and release check accept the new flavor, and the in-app updater skips the arm64 APK on 32-bit installs.

## Assets

The release carries `Cinema241226v12.150.apk` (armeabi-v7a, for TV boxes), `Cinema241226v12.150-arm64-v8a.apk` (arm64-v8a) and `Cinema241226v12.150-allabis.apk` (all ABIs). All three use the same Android debug certificate as earlier releases. Sizes and SHA-256 digests are recorded in the attached `.release-manifest.json`.

Install the 32-bit build on Android TV boxes. Install the arm64-v8a build on 64-bit devices or use the all-ABI build on emulators and mixed-ABI devices. To update, install the newer APK over the existing app, or use **Settings → About → DOWNLOAD & INSTALL**.

---

# StreamLine Cinema v12.149

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.149 — playback hardening, subtitles and UI polish

- **Playback stalls recover instead of freezing.** Stall detection now requires playhead movement while a stream is ready, so a growing buffer cannot hide a frozen picture. Audio underrun recovery fires only when the playhead truly stops. Low-RAM buffer gates clamp to the measured peak bitrate so the byte budget can hold the gate. The stats panel now shows health, recovery and proxy counters.
- **Proxy and retry handling is safer.** A direct 404 retries once through the proxy in AUTO mode. The loopback proxy holds one lease per stream and cancels in-flight upstream calls when the source changes or leaves. Rate-limit memory (429) ignores rotating query tokens, and the Node proxy does the same. Playlist cache clearing is per stream.
- **Subtitles from OpenSubtitles and SubDL.** Settings accepts optional API keys. Subtitle search uses addons plus direct TMDB providers. Subtitle downloads send the configured user agent and headers. ZIP subtitle packs pick the episode file and skip samples. Android 11 and older keep their display rate instead of blanking the screen when frame-rate matching is on.
- **Faster UI and safer profiles.** Kids profiles only see approved addon titles. Poster requests use target sizes and shared brushes, and player UI shape and brush objects are cached to reduce recomposition work.

## Assets

The release carries `Cinema241226v12.149.apk` (armeabi-v7a, for TV boxes) and `Cinema241226v12.149-allabis.apk` (all ABIs). Both use the same Android debug certificate as earlier releases. Sizes and SHA-256 digests are recorded in the attached `.release-manifest.json`. A local `Cinema241226v12.149-arm64-v8a.apk` build is also produced for 64-bit devices.

Install the 32-bit build on Android TV boxes. Install the all-ABI build on emulators and 64-bit devices. To update, install the newer APK over the existing app, or use **Settings → About → DOWNLOAD & INSTALL**.

---

# StreamLine Cinema v12.148

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.148 — addon catalogs and safer episode handling

- **Addon movie and TV show catalogs browse in-app.** Enabled addons that publish movie or TV catalogs now appear in Home, Movies, TV Shows, Playroom, and Search.
- **Addon items map to TMDB IDs.** Numeric addon IDs are used as TMDB IDs. IMDb-style IDs resolve to TMDB IDs. Other IDs use a stable negative ID.
- **Addon series use TMDB seasons.** Series items load TMDB seasons and episodes. Items without a TMDB ID fall back safely.
- **Filter chips for addon catalogs.** Movies and TV Shows show genre and year filters. Unsupported filters are ignored.
- **Pagination and in-flight guards.** Catalog pages load per catalog and stop when exhausted.
- **Stream and subtitle addons are separated.** Stream search uses stream addons only. Subtitle search uses subtitle addons only.

## Assets

The release carries `Cinema231226v12.148.apk` (armeabi-v7a, for TV boxes) and `Cinema231226v12.148-allabis.apk` (all ABIs). Both use the same Android debug certificate as earlier releases. Sizes and SHA-256 digests are recorded in the attached `.release-manifest.json`.

Install the 32-bit build on Android TV boxes. Install the all-ABI build on emulators and 64-bit devices. To update, install the newer APK over the existing app, or use **Settings → About → DOWNLOAD & INSTALL**.

---

# StreamLine Cinema v12.147

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.147 — clipboard paste in text fields

- **Paste button is visible.** Fields show a `PASTE` button when the clipboard has content, including text copied from other apps. Long-press and `Ctrl+V` also work.
- **TMDB key paste works while masked.** Pasting into the masked API key field replaces the stored key and reveals it.
- **No clipboard read on focus.** The clipboard description is checked on focus; full content is read only when paste runs, so Android 13 does not show a clipboard-access toast while moving between fields.

## Assets

The release carries `Cinema231226v12.147.apk` (armeabi-v7a, for TV boxes) and `Cinema231226v12.147-allabis.apk` (all ABIs). Both use the same Android debug certificate as earlier releases. Sizes and SHA-256 digests are recorded in the attached `.release-manifest.json`.

Install the 32-bit build on Android TV boxes. Install the all-ABI build on emulators and 64-bit devices. To update, install the newer APK over the existing app, or use **Settings → About → DOWNLOAD & INSTALL**.

---

# StreamLine Cinema v12.144

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.144 — subtitle reliability and cleaner player controls

Follow-up to 12.141 focused on subtitle handling and the player controls around it.

- **Subtitles auto-select by language.** The first play picks a track from the profile subtitle language, the audio language and the device language. The profile default is **Device language**. **Match audio**, explicit languages and **Off** work as expected.
- **Subtitles restore after Off then On.** The Off/On toggle, the Tools subtitle chip and track changes keep native engine track selection in sync, so captions come back on the right track. Checked in VLC and MPV logs on an emulator: Off disables the text track and On restores the English track.
- **Side-loaded subtitles decode cleanly.** The player detects common subtitle encodings and converts them to UTF-8. Embedded CEA-608/708 captions are marked **CC**, and audio-description tracks are marked **SDH**.
- **Subtitle sync is remembered.** The ±0.5 s sync control (range ±60 s) saves the offset per title, episode or file URL and restores it on the next play. VLC and MPV apply the offset live.
- **Player controls are grouped in one Tools panel.** The panel starts with the **Drop subtitles** toggle, **Lock touch / controls** and **Gestures** chips, then picture and sound controls. Off/On subtitle chips mirror the selected source, and the dock reads **Subtitles · Off** or **Subtitles · On**.

## Assets

The release carries `Cinema<ddMMyy>v12.144.apk` (armeabi-v7a, for TV boxes) and `Cinema<ddMMyy>v12.144-allabis.apk` (all ABIs). Both use the same Android debug certificate as earlier releases. Sizes and SHA-256 digests are recorded in the attached `.release-manifest.json`.

Install the 32-bit build on Android TV boxes. Install the all-ABI build on emulators and 64-bit devices. To update, install the newer APK over the existing app, or use **Settings → About → DOWNLOAD & INSTALL**.

---

# StreamLine Cinema v12.141

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.141 — one-press player exit, full-page detail and deeper buffers

Follow-up to 12.140 focused on navigation, player exit and playback buffers.

- **BACK leaves the player in one press when the OSD is up.** The resume and next-up cards can close first only while they are visible with the OSD hidden. The search overlay and manual source picker still cancel before a source starts. Playback now leaves through one exit request instead of separate exit paths.
- **Detail is a full page.** The tab shell and top bar are not composed under the detail page, so hidden tab controls cannot take focus and returning from playback lands on the detail page only. Related titles open directly in the detail page, and the extra `displayedDetail` holder is gone. The root BACK handlers are disabled while the profile gate is open, so the gate owns BACK.
- **The player exits cleanly.** Leaving closes the source picker, saves progress, waits one frame for the dialog window to detach, then exits. Player error callbacks and the failure panel are ignored after the exit request, so teardown noise cannot paint an error over the return to detail. One `exitRequested` flag replaces the earlier duplicate `exiting` flag.
- **Detail cancellation is handled.** Focus restore and related-title loading in `DetailScreen` now pass cancellation through. A canceled request no longer finishes as an empty result or reports an error while the page is leaving.
- **VOD buffers are deeper by default.** Media3 VOD uses a 30 s / 60 s window with a 2.5 s start, an 8 s re-buffer gate and a 15 s rewind tail kept from keyframes. Progressive files and HLS/DASH VOD share this window. In the Balanced tier, live keeps a smaller 5 s / 30 s window with a 2.5 s start and 5 s re-buffer with fast start, or a 6 s / 30 s window with a 3.5 s start and 6 s re-buffer without it. High-capacity MP4/MKV buffering now fills 30 s, buffers up to 90 s forward, starts at 2.5 s, re-buffers at 8 s and keeps a 30 s tail. Settings and README descriptions show the new values.
- **Native caches follow the same tiers.** Balanced VOD maps to a 30 s MPV cache and an 8 s VLC cache; Lean maps to 12 s / 2.5 s and Generous to 45 s / 12 s. High-capacity buffering maps to 60 s / 12 s. Live keeps its shorter caches. MPV's VOD rewind tail is 15 s, capped at half the forward cache and by the byte budget; live keeps no rewind tail. The playback profile key now includes live/VOD, so a stream-type change rebuilds the matching window.
- **The OSD updates in smaller parts.** The header clock and network estimate, the VOD seek row and the live guide clock each own their timers. The player root no longer recomposes every second for these updates. The seek row reads the player twice a second and shows the scrub position while the viewer drags.
- **Decoder labels and health checks are clearer.** AUTO now reads "Hardware-first when available, with automatic software fallback" and HW reads "Standard MediaCodec hardware decoding, no software fallback". The decoder probe records whether the opened video decoder is hardware or software and checks the MediaCodec list on Android 10 and newer. A new playback-health monitor detects A/V clock drift, segment-boundary jumps and software decoder use. Unit tests cover steady playback, drift, forward and backward jumps, paused playback, frame offsets, one-time software reports and reset.

## Verification

The JVM unit suite includes the new playback-health tests and the updated buffer-window tests in `BufferTuningTest`. The release gate checks package `com.streamline.cinema`, versionCode 120141, versionName 12.141 and the pinned signing certificate on both APKs. CI passed compile and unit tests for the navigation and exit commits. No device or emulator was used; the navigation, exit and OSD changes rest on code review and unit tests.

## Assets

The release carries `Cinema<ddMMyy>v12.141.apk` (armeabi-v7a, for TV boxes) and `Cinema<ddMMyy>v12.141-allabis.apk` (all ABIs). Both are signed with the same Android debug certificate as every earlier release; their sizes and SHA-256 digests are recorded in the attached `.release-manifest.json`.

Install the 32-bit build on Android TV boxes. Install the all-ABI build on emulators and 64-bit devices that cannot take the 32-bit package; the in-app updater picks the matching file automatically.

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL**. Settings, library, profiles, playlists and watch progress are kept.

---

# StreamLine Cinema v12.139

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.139 — playback reliability, native engine parity and UI polish

- **MPV opens HTTPS streams through the relay.** HLS streams use the playlist relay and progressive HTTPS streams use the stream relay. HTTPS DASH and SmoothStreaming fail with a clear message instead of a TLS handshake failure. MPV no longer waits for the tune watchdog on an error `END_FILE`, and cache refills report as buffering.
- **MPV cache and bitrate controls work as selected.** The demuxer byte cap follows `cache-secs` (about 75 MB for the 30 s high-capacity window) and still respects the low-RAM budget. MPV sets `hls-bitrate` from the bandwidth cap or quality limit, using the lower value when both are set.
- **VLC and live caches follow the selection.** VLC file cache now follows the buffer tier and high-capacity setting, and duplicate per-media network/live options are removed. Live channels get their own longer native cache values. The MP4/MKV high-capacity switch no longer changes adaptive or live caches, and Settings shows separate cache rows for MP4/MKV, HLS/DASH and live.
- **Rebuilds and Settings match each engine.** Native rebuild keys now include only settings that engine reads. ABR changes rebuild VLC. Settings states clearly which quality, ABR, fast-start and bandwidth controls apply to built-in, VLC and MPV.
- **Native live recovery is faster.** A native live tune now retries near 30 s, a stalled native live stream reloads, and a proxy-only engine retries the same source through the proxy.
- **Continue Watching updates in the same session.** Progress saves every 5 s and at once on pause, stop, back, background and player close, before the player is released. The Home rail reflects the new playhead without closing and reopening the app.
- **Up Next uses one countdown state.** The card and auto-play share pure playhead and end-of-file wall-clock logic with unit tests.
- **Vector icons and player OSD.** Drawn vector icons replace text glyphs across the app. The player OSD wakes on any key, shows line speed and the buffering rate, and keeps the clock in the top bar.
- **Home and Playroom layout.** The Home hero adapts to short TV screens, and Playroom episode lists keep a six-row window for long-running series.
- **Discovery and library.** Language ranking now breaks ties by origin country (ZA, US, CA, GB, AU, NZ). Titles that answer TMDB 404/410 are removed from search, home and discovery lists after they are opened. Long-running series load larger TMDB payloads.

## Verification

Local JVM unit tests passed all 434 tests, including new tests for proxy routing and recovery, native watchdogs, buffer tuning, MPV HLS bitrate mapping, Up Next, ranking and unavailable-title filtering. The script tests passed 43 tests. No device or emulator was used; playback and UI changes rest on code review and unit tests. The release gate checks package, versionCode 120139, versionName 12.139 and the pinned signing certificate on both APKs.

## Assets

The release carries `Cinema<ddMMyy>v12.139.apk` (armeabi-v7a, for TV boxes) and `Cinema<ddMMyy>v12.139-allabis.apk` (all ABIs). Both are signed with the same Android debug certificate as every earlier release; their sizes and SHA-256 digests are recorded in the attached `.release-manifest.json`.

Install the 32-bit build on Android TV boxes. Install the all-ABI build on emulators and 64-bit devices that cannot take the 32-bit package; the in-app updater picks the matching file automatically.

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL**. Settings, library, profiles, playlists and watch progress are kept.

---

# StreamLine Cinema v12.138

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.138 — premium UI pass and settings cleanup

Follow-up to 12.137 focused on the look and feel of the home, detail and settings screens, plus the continue-watching rail.

- **Settings collapsed into 5 glass-card groups.** The 11 sections are now Playback, Library, Profiles & Parental, Network and About. Each group is a glass card with a heading and a gold accent bar. Existing section content was reused; nothing was removed.
- **Detail episodes are virtualized.** The episode list is now a `LazyColumn` capped at 6 rows with hoisted scroll state. Focus requesters are keyed by (season, episode) so focus survives re-entry. The backdrop is lighter (0.35 opacity) and the poster is a fixed 260 dp.
- **Home hero and rails polished.** The hero is a fixed 440 dp billboard above the grid. Rails keep a 16 dp peek of the next card and gain a trailing See-all tile. Title and subtitle sit in one row; metadata pills use secondary text on a raised panel; gold is reserved for resume and progress state.
- **Top bar shows the current tab.** The brand subtitle now reads the active tab name. The profile avatar on the far right opens the profile gate.
- **Loading and empty states.** Skeleton rails show a dot and a "Loading…" label. The library hint becomes a full-width hero-style block with a single primary button.
- **Focus timings tuned.** Focus growth is 120 ms ease-out (no spring overshoot). Rail snap settle is 80 ms; the hero dash is 160 ms.

## Verification

The gate reads `com.streamline.cinema`, `versionCode 120138` and `versionName 12.138` from each APK and compares its certificate with the pin. The JVM unit suite runs in CI. No device or emulator was available; the UI changes rest on code review and the unit tests.

## Assets

The release carries `Cinema<ddMMyy>v12.138.apk` (armeabi-v7a, for TV boxes) and `Cinema<ddMMyy>v12.138-allabis.apk` (all ABIs). Both are signed with the same Android debug certificate as every earlier release; their sizes and SHA-256 digests are recorded in the attached `.release-manifest.json`.

Install the 32-bit build on Android TV boxes. Install the all-ABI build on emulators and 64-bit devices that cannot take the 32-bit package; the in-app updater picks the matching file automatically.

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL**. Settings, library, profiles, playlists and watch progress are kept.

---

# StreamLine Cinema v12.137

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.137 — continuous streams that stay up

Follow-up to 12.136 focused on live and long-running playback, so a channel stays on instead of stalling or dropping the picture.

- **The loopback proxy no longer starves itself.** Proxy upstream fetches use their own connection pool (8 idle sockets), idle loopback sockets close after 4 s instead of 10, and the worker cap is 24 instead of 12. A zap or a burst of segments can no longer fill the pool with idle sockets.
- **A stuck live channel retries in about 30 s.** The stall watchdog used a 60 s buffering grace for every stream. Live now uses 30 s; a film keeps 60 s.
- **Live DASH keeps its playhead away from the oldest edge.** The 3 s live target offset, previously applied only to HLS, is now applied to live DASH too.
- **A stalled live stream re-prepares in place.** The player keeps its instance and buffer and seeks to the live edge instead of stopping and paying the start gate again. The first live retry now waits 1 s instead of 2 s. VOD still stops and resumes at the saved playhead.
- **The retry rules are pure and tested.** `stallRetryPlan` in [StallRetry.kt](app/src/main/java/com/streamline/cinema/ui/player/StallRetry.kt) returns in-place or stop-and-resume, with the 5 s VOD floor. Four unit tests cover both cases.

## Verification

The gate reads `com.streamline.cinema`, `versionCode 120137` and `versionName 12.137` from each APK and compares its certificate with the pin. The JVM unit suite runs in CI and includes the new stall-retry tests. The proxy pool, worker cap, watchdog grace and in-place recovery have not been run on a device here; they rest on code review and the unit tests.

## Assets

The release carries `Cinema<ddMMyy>v12.137.apk` (armeabi-v7a, for TV boxes) and `Cinema<ddMMyy>v12.137-allabis.apk` (all ABIs). Both are signed with the same Android debug certificate as every earlier release; their sizes and SHA-256 digests are recorded in the attached `.release-manifest.json`.

Install the 32-bit build on Android TV boxes. Install the all-ABI build on emulators and 64-bit devices that cannot take the 32-bit package; the in-app updater picks the matching file automatically.

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL**. Settings, library, profiles, playlists and watch progress are kept.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.136

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.136 — one player at a time, and a hand-off that says so

A failed hand-off to VLC, mpv, Just Player or another app used to show "did not start" even when the player was opening. The retry that follows could then start a second player on top of the first.

- **One player starts at a time.** Each launch gets a number. A timeout only retries while its number is still the current one, so a late timer cannot open a second app after a newer launch.
- **A short grace before any retry.** The app waits 1.5 s after the timeout and looks again. A player window that opens late, a floating window or split screen all count as a start.
- **A window without focus blocks a retry.** If another app holds the focus, the app does not launch a player over it.
- **The rule is a pure function with tests.** `decideHandoff` in [HandoffRetry.kt](app/src/main/java/com/streamline/cinema/ui/player/HandoffRetry.kt) returns Landed, Wait, Retry, GiveUp or None. Thirteen unit tests in [HandoffRetryTest.kt](app/src/test/java/com/streamline/cinema/ui/player/HandoffRetryTest.kt) walk the fallback chain and prove that one launch is made per step and no more.

## Verification

Both flavors are built and signed by the release job. The gate reads `com.streamline.cinema`, `versionCode 120136` and `versionName 12.136` from each APK and compares its certificate with the pin. The JVM unit suite runs in CI and includes the new hand-off tests.

The hand-off itself has not been run on a device here: no device or emulator is available. The tests prove the decision, not the Android lifecycle. Worth checking on a TV box: pick VLC, mpv, Just Player and a player you have removed, and watch that only one player ever opens.

## Assets

The release carries `Cinema<ddMMyy>v12.136.apk` (armeabi-v7a, for TV boxes) and `Cinema<ddMMyy>v12.136-allabis.apk` (all ABIs). Both are signed with the same Android debug certificate as every earlier release; their sizes and SHA-256 digests are recorded in the attached `.release-manifest.json`.

Install the 32-bit build on Android TV boxes. Install the all-ABI build on emulators and 64-bit devices that cannot take the 32-bit package; the in-app updater picks the matching file automatically.

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL**. Settings, library, profiles, playlists and watch progress are kept.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.135 (previous)

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.135 — CANCEL before playback, and a rail that keeps up with the remote

Pressing PLAY is not a commitment: both surfaces shown before a source starts can now be cancelled back to the title, and the scrolling path spends its frames on artwork instead of fades and off-screen work.

- **CANCEL on both pre-play surfaces.** The source-search overlay ends in a CANCEL button that takes focus as soon as the overlay appears, so a stray OK cannot reach the OSD dock behind it. The manual source picker shows CANCEL beside CLOSE only while the picker is the play trigger. Either one latches the cancellation, closes the picker and leaves the player, so nothing is started on the way out.
- **BACK returns to the title before a source plays.** With nothing playing, BACK cancels exactly like the CANCEL button, and the picker's own back dismissal is routed to the same path instead of releasing the held source and playing the best result. Once a source is playing the picker is a source switch again: BACK closes the list and the film keeps playing.
- **Artwork appears on the frame it is ready.** The shared Coil loader no longer cross-fades, and `PosterImage` remembers one request per URL, so a D-pad walk through a rail does not re-dispatch artwork that is already on screen.
- **The hero stops decoding while you scroll.** The Home carousel advances only while the first row is on screen, so a full-screen backdrop swap no longer competes with the rails below it.
- **Surfaces that never scale stop paying for a GPU layer.** `glassSurface` and `glassFrame` skip the `graphicsLayer` entirely when a surface has no scale animation, instead of promoting every chip, button and row to its own layer.
- **Library, favorites and home filters run on `Dispatchers.Default`**, so a catalog change or a progress save cannot cost a scrolled rail a frame.

## Verification

Both flavors are built and signed by the release job on a Linux runner with JDK 17 and build-tools 36.0.0. Before publishing, the gate reads `com.streamline.cinema`, `versionCode 120135` and `versionName 12.135` from each APK and compares its certificate with the pin; the sizes and SHA-256 digests of the attached files are recorded in `.release-manifest.json`. This is the first release the gate checks against a certificate pinned in `release-config.json` rather than only against the previous release's manifest, and the gate's 27-case test suite runs in CI from now on.

The APKs attached to this release are built and signed by the release job with the same certificate as every earlier release, so they install over an existing 12.x install.

None of this has been run on a TV: no device or emulator is available here. Worth checking on one: PLAY → CANCEL on both surfaces returns to the detail screen; BACK on the picker before a pick also returns; BACK mid-playback only closes the picker; rails and the Home hero scroll without artwork trailing the focus ring.

## Assets

The release carries `Cinema<ddMMyy>v12.135.apk` (armeabi-v7a, for TV boxes) and `Cinema<ddMMyy>v12.135-allabis.apk` (all ABIs). Both are signed with the same Android debug certificate as every earlier release; their sizes and SHA-256 digests are recorded in the attached `.release-manifest.json`.

Install the 32-bit build on Android TV boxes. Install the all-ABI build on emulators and 64-bit devices that cannot take the 32-bit package; the in-app updater picks the matching file automatically.

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL**. Settings, library, profiles, playlists and watch progress are kept.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.130 (previous)

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.130 — network bodies owned by the callback thread, and CH+/CH- surfing

Two long-standing rough edges are fixed at the source: the HTTP layer no longer hands an OkHttp response back to the caller, and a TV remote's channel keys now work in the live player.

- **A response never leaves the OkHttp callback thread.** `Http.awaitText` enqueues the call, reads the capped body and closes the response inside `onResponse`, then resumes the coroutine with plain data — status, headers and body (`TextResponse`). Cancelling the caller cancels the call; a reply that lands after cancellation is closed instead of resumed. `IntroDbClient.segments` runs its cache read, HTTP call and cache write inside `Dispatchers.IO`; `TmdbClient.execute`, the badge source fetch and the player's 2.5 s stats HEAD probe take the same path. Nothing on main has a body left to read or close.
- **CH+ / CH- surf live channels.** The channel keys tune the live playlist exactly like LEFT/RIGHT — one channel per press, dismissing the next-up card — and outside live they are consumed so channel keys cannot wake the OSD.
- **The search scan settles once.** The live-channel match no longer runs on the main thread per keystroke: it waits for the 350 ms debounce and runs on `Dispatchers.Default`, and a stale query's result is dropped instead of overwriting the newer one. Local results show immediately, and the offline notice waits for the scan before concluding the search is empty.

## Verified on 12.130

- `:app:testDebugUnitTest` — 338 tests, 336 passing. The two failures are the long-standing live Hyper-addon provider checks (`expected an adaptive manifest`, `expected several options`), which fail whenever the public inventory stops advertising an adaptive entry — the same environmental pair recorded for earlier releases, not a regression.
- With the change installed on emulator-5554: TMDB movie/TV searches through the mock proxy (multi/movie/tv 200s, the 401 banner and the empty state), VOD and series playback, live catalog and EPG parsing with live playback, and a real IntroDB call that wrote and re-read its segment cache. No FATAL entries and an empty crash buffer.
- Both release builds `BUILD SUCCESSFUL`; `aapt dump badging` reports `versionCode 120130` / `versionName 12.130`; the 32-bit file lists `armeabi-v7a` only, the all-ABI file all four ABIs; both verify against the same `CN=Android Debug` certificate. Dex check: `DebugPlayActivity` 0 in both files, `awaitText` present in the shipped dex.
- The all-ABI release installed over the previous build with app data kept; `dumpsys package` reports `versionName 12.130`, `DebugPlayActivity` resolves to no activity, and the crash buffer is empty.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema241126v12.130.apk` | `armeabi-v7a` (TV boxes) | 77,315,399 bytes | `027a01ceb5cdeabafe042f429a9364e4b0622ea1f5373410d7a94dfb6905b715` |
| `Cinema241126v12.130-allabis.apk` | all ABIs (armeabi-v7a, arm64-v8a, x86, x86_64) | 330,514,056 bytes | `a21e01ee18b8f0c007ff99348045c5718a2da84947336b7bb124d0590583a427` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema241126v12.130.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.117 (previous)

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.117 — one focus language, and a top bar that fits

Highlights used to come from each screen's own rule, and the top bar over-subscribed its row until the profile chip was measured into a sliver. Both are fixed at the source.

- **One primitive draws every highlight.** `FocusableSurface` (`ui/FocusSystem.kt`) now owns focus for tab pills, posters, rows, buttons, fields, transport controls and dialog actions: the element grows proportionally (14% icon-only controls, 6% pills and tabs, 5% cards, 4% buttons and fields, 1% full-width rows), its fill lifts by 7% white (4% over artwork) and a 2 dp `#FFDEA0` ring with a 1 px dark seam appears. All three settle over 120 ms with monotonic easing, and the grow is a `graphicsLayer` transform applied outside the clip, so cards scale without re-laying out neighbours and the rounded bounds never crop the growth.
- **The transport dock keeps its glass.** A focused OSD button used to invert to solid gold with a dark glyph, so the whole dock flashed. It now keeps its fill, accent wash and icon colour and signals focus with the same ring as the rest of the app; the active state is still the gold glyph.
- **Button labels are centred on both axes.** `TvButton` places its optional glyph in a leading slot mirrored after the label, so the label itself — not the glyph-plus-label pair — sits on the centre line and a short label no longer pins to the top of the 46 dp minimum height.
- **The top bar fits at every width.** Six tabs, the search pill, the clock and the chip do not fit the generous spacing below ~1000 dp; the row measured its last child into whatever sliver remained, which is why the avatar read as a squash — the box itself was 5 dp wide and `ContentScale.Crop` showed a vertical slice of the artwork. Below 1000 dp (or above 1.15× font scale) the bar now uses 16 dp edge padding, a 12 dp brand gap, 10 dp trailing gaps and 8 dp tab padding. On the emulator the chip's avatar measures 68×68 px with its name beside it, instead of 13×68 px with the name ellipsized away.
- **Avatars cannot be distorted.** `ProfileAvatar` uses `requiredSize`, so no parent row can coerce the artwork into a strip; the gate cards, the chip and the manage-profiles list render the same round image.
- **One pill, one line box.** Every badge, chip, filter and status pill is the same stadium (`PillRadius` 999) and carries an explicit 14 sp line height on `CinemaType.Pill` — the inherited `bodyLarge` box had been doubling a small badge's height until its capsule read as a circle. The last `RoundedCornerShape(50)` literals are gone.
- **Contrast is measured, not guessed.** `Cinema` records WCAG ratios against `Ink`: primary 18.2:1, secondary 13.7:1, muted 7.3:1 (both brightened), a new 3.7:1 `TextFaint` reserved for context beside a brighter sibling, and the focus ring at 15.4:1. No label or action relies on the muted token as its only copy.
- **Less decoding per frame.** Tabs, the detail theater and the hero backdrop swap instantly instead of crossfading, and the loading skeletons are static blocks instead of a 2.2 s shimmer sweep. On a low-RAM box the old fades delayed the frame the viewer asked for and kept two render trees — or two full-screen images — alive; the player OSD's short reveal stays, since it is a control layer over playing video.

## Verified on 12.117

- `./gradlew :app:testDebugUnitTest` — green; every suite reports 0 failures and 0 errors.
- `./gradlew :app:assembleRelease -PallAbis=true` and `./gradlew :app:assembleRelease` — both BUILD SUCCESSFUL. `aapt dump badging` reports `versionCode 120117` / `versionName 12.117`; the 32-bit file lists `armeabi-v7a` only, the all-ABI file all four ABIs.
- Dex check on both APKs: `DebugPlayActivity` 0, `FocusableSurface` 4, `TextFaint` 2.
- The all-ABI build installed over 12.116 on emulator-5554 with app data kept; `dumpsys package` reports `versionName 12.117`, `resolve-activity` for `DebugPlayActivity` answers "No activity found", and the crash buffer is empty after a cold start through the profile gate onto Home.
- On device the bar's avatar measures 68×68 px (26 dp) with the name "You" beside it, and the chip draws the shared ring when focused; the chip is intact on Home, Playroom, Settings and Live.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema201126v12.117.apk` | `armeabi-v7a` (TV boxes) | 77,299,039 bytes | `dd19d94326ff7cf9abb3674fb315cc9f494bac7e11775cf7dc272112e03c1b23` |
| `Cinema201126v12.117-allabis.apk` | all ABIs (armeabi-v7a, arm64-v8a, x86, x86_64) | 330,497,684 bytes | `cb399266c48a0bf3461e33737e886bea3e7098f7b9b44222abfab388c5fdeedc` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema201126v12.117.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.116 (previous)

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.116 — a black start screen, a clean OSD and an EQ that never stops the film

Three viewer-reported defects, fixed at the cause rather than hidden behind styling.

- **Pristine black splash.** The start screen drew a full-screen canvas with a faint gold halo and two 1 px white rules above and below the lockup; at TV viewing distance they read as seams. The canvas is gone, the backdrop is pure `#000000`, and the tile, wordmark and rule settle onto black with nothing behind them. The dead backdrop field left the timeline, so the animation beats are unchanged and still covered by `SplashTimelineTest`.
- **No rectangle behind the OSD panels.** Compose sizes a dialog window to its content, so the scrim behind the Playback options sheet and the Visuals & audio panel only covered the panel and left a dark rectangle floating over the film. The dialog window is now full-screen with a transparent decor and the platform dim cleared, so the app's own scrim is the only dim and it covers the whole frame.
- **Changing the equalizer no longer stops playback.** The OSD used the device `Equalizer` and `LoudnessEnhancer` effects on the player's audio session; on TV-class audio HALs re-enabling that effect tears the output down and stalls the film. Tone and boost now run as Media3 `AudioProcessor`s on float PCM inside the sink — a ten-band peaking-biquad EQ and linear makeup gain — so a preset tap or band nudge lands on the next buffer and never touches the audio session, the track, or the player. Multichannel and downmix keep their existing order, and encoded passthrough stays withdrawn as it already was whenever the normalizer runs. The panel also states that bands and boost shape the built-in player's audio only; VLC and MPV play the track untouched.

## Verified on 12.116

- `./gradlew :app:testDebugUnitTest` — green, including the retuned splash timeline suite.
- On emulator-5554 with the production build: the splash is edge-to-edge black with no lines; the Playback options sheet and the Visuals & audio panel dim the whole frame with no block behind them; switching the preset from Cinema to Flat mid-film kept playback running (playhead 02:37 → 04:33 → 05:24, AudioFlinger active, no player errors) and the sheet then read `100% · Flat`.
- `./gradlew :app:assembleRelease -PallAbis=true -PcinemaIteration=12.116` and `-PcinemaIteration=12.116` — both BUILD SUCCESSFUL; `aapt dump badging` reports `versionCode 120116` / `versionName 12.116`. Dex check: `DebugPlayActivity` 0, `LoudnessEnhancer` and `android/media/audiofx/Equalizer` 0, `EqAudioProcessor` present. The all-ABI build installed over 12.115 on emulator-5554 with app data kept and cold-started clean.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema191126v12.116.apk` | `armeabi-v7a` (TV boxes) | 77,282,647 bytes | `17c33ff60a1c8971339432420945909f4b232b6d13e57fb766bf8f6a8a9f475a` |
| `Cinema191126v12.116-allabis.apk` | all ABIs (armeabi-v7a, arm64-v8a, x86, x86_64) | 330,481,310 bytes | `996050da7c6ff5aab6b845097722c0750492f25c39106a29dcc70d0e580a0462` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema191126v12.116.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.114 (previous)

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.114 — Music charts without an addon

The Musicbox tab opens with a CHARTS band: Apple Music most-played, Deezer's chart and YouTube's Music most-popular. Chart rows are metadata only — ENTER hands the track to the official app instead of streaming it in-app, so playback stays addon-driven.

- **Three sources, honest controls.** APPLE MUSIC and DEEZER need no key. Apple honours every ISO storefront and filters genres client-side (`rss.applemarketingtools.com` most-played). Deezer's chart takes only a genre and follows the caller's IP for country, so its band drops the country pill and says so in the line under it; Deezer also answers failures as HTTP 200 with an `error` body, which is now read as a failure. YouTube's Data API publishes one Music category rather than genres, so YouTube shows no genre pill.
- **Fifty rows per chart.** Apple and Deezer are read as delivered; YouTube `videos.list?chart=mostPopular&videoCategoryId=10&regionCode=<ISO>` asks for the same 50, with ISO 8601 durations parsed (`P0D` live items carry none).
- **Genre matching by words.** Catalogues spell the same genre differently ("Hip-Hop/Rap" vs "Rap/Hip Hop"), so a label matches when its words match regardless of order or punctuation. Deezer's genre ids are resolved against its own `/genre` list at runtime instead of a hard-coded table, and a genre Deezer does not publish answers with a named note ("Deezer has no "K-Pop" chart in its genre list.") instead of an empty-looking chart.
- **The key stays local.** YouTube needs a Data API v3 key entered in Settings → Playback → Music charts (masked field, **SAVE + VALIDATE** runs a 1-unit `videoCategories.list` probe and reports accepted, rejected, missing, quota used up or API not enabled). Without a key YouTube is not offered as a source, and a stored YouTube choice runs as Apple. A chart call costs 1 unit; a search costs 100, so hand-off searches are capped at 20 per session (2 000 of a default key's 10 000 daily units).
- **Hand-off, not playback.** ENTER tries `vnd.youtube:<id>`, then the watch page, then an artist + title search; Apple and Deezer rows open the source's own link. If the device has nothing to open it with, the row reports that instead of failing silently.
- **One six-hour cache.** Every source shares an LRU cache (12 entries, six-hour TTL) keyed by source, country, genre and limit, so re-selecting pills does not hit the network; REFRESH clears every source. A failed fetch clears the rows and shows the reason instead of leaving stale ones.
- **A MUSIC tab even without addons.** Charts are on by default and put MUSIC in the top bar when no music addon is registered. Kids profiles never see the tab.
- **One picker for band and Settings.** The country and genre dialogs are shared, mark the current value with a check, and open scrolled to it — a tap leaves the window in touch mode, where requesting focus cannot scroll, so the list scrolls explicitly.

## Verified on 12.114

- `./gradlew :app:testDebugUnitTest` — the five chart suites (`AppleChartsTest`, `DeezerChartsTest`, `MusicChartSettingsTest`, `MusicChartsTest`, `YouTubeChartsTest`) run 43/43 with 0 failures; the rest of the suite stays green.
- End to end on emulator-5554 with the production build: the band read `APPLE MUSIC · United States · All · 50 rows`; switching the country to Australia refetched (`APPLE MUSIC · Australia · All · 50 rows`, Apple AU #1 *Choosin' Texas* — Ella Langley); the Country genre filtered to 6 rows; DEEZER reported 50 rows with its IP-based-country caveat and no country pill.
- Settings → Playback → Music charts mirrored the band's source, country and genre; YouTube stayed out of the source list while the key was empty, and **SAVE + VALIDATE** with an empty key answered `Add a key first`. Turning the toggle off removed the dependent rows and the band, and turning it back on restored both.
- Kids profile: no MUSIC entry in the top bar. Adult profile: MUSIC present, charts band loaded.
- The country picker opened on the highlighted **United States (US)** row instead of the top of the list.
- `./gradlew :app:assembleRelease -PcinemaIteration=12.114` and `-PallAbis=true` — both BUILD SUCCESSFUL; `aapt dump badging` reports `versionCode 120114` / `versionName 12.114` for both. The 32-bit package contains only `lib/armeabi-v7a`; the all-ABI package contains `armeabi-v7a`, `arm64-v8a`, `x86` and `x86_64`. The all-ABI build installed over 12.113 on emulator-5554 with app data kept.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema181126v12.114.apk` | `armeabi-v7a` (TV boxes) | 76,865,631 bytes | `aaf77d16c9ce5fbdef8c24830f0654e86f319f67c26a3d508de9bb293300e2ed` |
| `Cinema181126v12.114-allabis.apk` | all ABIs (armeabi-v7a, arm64-v8a, x86, x86_64) | 330,064,312 bytes | `bbca27f58e583bdb72e256dd916c72a7375bd6eca2f28c359d064328d71d0fb2` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema181126v12.114.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists, music recents and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.113 (previous)

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.113 — Musicbox recognises music-first manifests

Some music addons never type a catalog `music`: they mark the manifest itself with `contentType: "music"` and publish their tracks under `artist`, `playlist`, `movie` or `series`. Those addons were invisible to Musicbox. The tab now follows the manifest as well as the catalog.

- **Manifest-level detection.** An addon whose manifest declares `contentType: "music"` offers every music-shaped catalog — types `music`, `track`, `album`, `artist` and `playlist`, or any catalog that declares a `search` extra. A manifest without the flag behaves as before (only `type: "music"` catalogs), so a live addon's "Music" channel still stays a live catalog.
- **A second row shape.** Catalog bodies are read from `metas` (the standard field) or from `items` (the field PencariMusic publishes). Row metadata honours `durationMs` (already milliseconds), `duration` (`1:12:30` or a bare number of seconds) and `runtime` (a bare number of minutes, Stremio convention), plus `artworkURL` for artwork.
- **Streams in the video namespace.** A row in a non-`music` catalog is requested as `movie` with the manifest's declared id prefix, because that is where these addons serve audio — PencariMusic's `nIU2gC` resolves at `/stream/movie/pm_nIU2gC.json`. If that yields no playable URL, the row's own type is tried once. An id that already carries the prefix is not prefixed twice, and a catalog typed `music` still streams from `/stream/music/{id}`.
- **Empty catalogs are dropped quietly.** Catalogs that are neither search-enabled nor music-typed are fetched once at load; an empty answer hides the chip instead of leaving a dead one. A failed request keeps the catalog and names the addon in the load error line.
- **Live stays clean.** Catalogs that feed Musicbox no longer appear as Live channels on the Live tab.
- **What still cannot work.** LastWave publishes no catalogs at all. Its `/search` answers with real Tidal metadata, but `/stream` returns an unrelated audio file from a prank CDN, so there is nothing to list and nothing to play — no MUSIC tab. An addon has to publish catalog rows and serve the audio for those rows.

## Verified on 12.113

- `./gradlew :app:testDebugUnitTest --tests com.streamline.cinema.data.MusicCatalogTest --tests com.streamline.cinema.data.MusicHistoryTest` — 24/24 with 0 failures; `MusicCatalogTest` 15/15 including six new cases (a `contentType: "music"` manifest contributes its own catalog types, a manifest without the flag is not widened, `items` rows resolve through `movie` + declared prefix, an already-prefixed id is not prefixed twice, a `music` catalog keeps its own id, stream coordinates survive JSON).
- `./gradlew assembleRelease -PcinemaIteration=12.113` and `./gradlew assembleRelease -PcinemaIteration=12.113 -PallAbis=true` — both BUILD SUCCESSFUL; `aapt dump badging` reports `versionCode 120113` / `versionName 12.113` for both. The 32-bit package contains only `lib/armeabi-v7a`; the all-ABI package contains `armeabi-v7a`, `arm64-v8a`, `x86` and `x86_64`. The all-ABI build installed over 12.112 on emulator-5554 with app data kept (profile gate, per-profile music recents and the IPTV playlist were still there).
- The PencariMusic manifest was registered through **Settings → Addons → VALIDATE + ADD**; the pane answered `PencariMusic (PencariMovie.Com) 3.2.0 registered` and the top bar gained **MUSIC**. The tab reads `2 catalogs · PencariMusic (PencariMovie.Com) · 99 tracks` and offers the `Artists` and `PencariMusic · Search` chips; the manifest's empty playlist and its series/movie sponsor catalogs did not become chips.
- The first track played end to end through `/stream/movie/pm_nIU2gC.json`: the media session reported `PLAYING` with description *Trancemaster Vol. 02 (The Goa Gap), Various Artists*, the notification carried the same title and artist, and the position advanced to 0:30 while the music pane was still open.
- Searching `weeknd` in the pane reported `100 results`, with `The Weeknd - The Weeknd Timeless` as the first row.
- The Live tab listed only the registered IPTV playlist (*Zap Test*, 2 channels) — the PencariMusic catalogs did not leak in as live channels.
- LastWave contributes nothing to the tab: its manifest carries no `catalogs` (only `search` and `stream` resources), and `/stream/movie/1440830.json` answers `{"error":"Not found."}`, so there is no row to list or play.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema181126v12.113.apk` | `armeabi-v7a` (TV boxes) | 76,800,093 bytes | `385caee6ab4517818231908cf49b084b529240a0d669335443913780df977ab3` |
| `Cinema181126v12.113-allabis.apk` | all ABIs (armeabi-v7a, arm64-v8a, x86, x86_64) | 329,998,767 bytes | `d074b1ce077459cf7d5a00888a3d5cc0c872121d1a37bcde057f005a0c60e29d` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema181126v12.113.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists, music recents and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.112 (previous)

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.112 — Addon sources that name another title are rejected

Searching *The Beast (2026)* could play *Heart of the Beast (2026)*: the addon answered the correct TMDB/IMDb id, but its indexer had matched a same-year neighbour, and the app trusted every stream returned for that id. Movie sources are now checked against the title the addon printed.

- **A label must claim a title to be judged.** Only a release line that carries a release year and at least two title words counts as a claim. The line is cut at the year or the first quality/source/codec/audio/channel token, so `Fight.Club.1999.1080p.WEB-DL` reads as *Fight Club*; alternate titles split by `/`, `|`, a newline or ` - ` are honoured; a name matches when the requested words appear as a contiguous run with only articles, indexer/group words or domain words around them, so `YTS MX The Beast 2026` clears while `Heart of the Beast 2026` does not. A title that carries its own year (`Blade Runner 2049`) matches before and with the year.
- **Silence passes.** Quality-only (`1080p`), group-only, unlabelled and foreign-script labels make no claim and are never dropped, so an addon that publishes no title keeps working. `behaviorHints.filename` is checked when `name` and `title` carry only tags.
- **Series are unchanged.** The guard is movies-only: episode labels already carry their own `SxxEyy` rules, and series labels often name only the episode.
- **The search says what it dropped.** The source row reads `2 playable · 1 other title` (beside the existing `· 4 wrong episode`), so a filtered source is visible instead of silently missing.

## Verified on 12.112

- `./gradlew testDebugUnitTest` — `StreamIdentityTest` 22/22 with 7 new title-guard cases (same-year neighbour rejected, year-less label passes, alternate titles and filename/indexer noise match, a title carrying its own year matches, filename-only check, group-only passes, foreign script not judged), `StremioAddonTest` 13/13, full suite green.
- End to end on emulator-5554 against a local fixture addon answering `tmdb:29256561` with three sources in order — `Heart of the Beast (2026) 1080p WEB-DL`, `The Beast (2026) 1080p WEB-DL` and a quality-only `Generic label`: the source picker showed 2 sources, the named *The Beast (2026) 1080p WEB-DL* and the generic row, and the uiautomator dump contains no `Heart` text.
- `./gradlew assembleDebug -PallAbis=true`, `./gradlew assembleRelease -PallAbis=true` and `./gradlew assembleRelease` — both release builds BUILD SUCCESSFUL; `aapt dump badging` reports `versionCode 120112` / `versionName 12.112` for both. The 32-bit package contains only `lib/armeabi-v7a`; the all-ABI package contains `armeabi-v7a`, `arm64-v8a`, `x86` and `x86_64`. The all-ABI build installed over 12.111 on emulator-5554 with app data kept.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema181126v12.112.apk` | `armeabi-v7a` (TV boxes) | 76,800,077 bytes | `8a32b7a139633f76ddcaf9d4ed37a378cde6fb2ceaf32184e62045b005ec613f` |
| `Cinema181126v12.112-allabis.apk` | all ABIs (armeabi-v7a, arm64-v8a, x86, x86_64) | 329,998,764 bytes | `17d86864502f19ffe26fe3ce992a7fcef7ed63d7b22499c990c7e794dd15ce62` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema181126v12.112.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists, music recents and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.111

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.111 — Musicbox

Any enabled Stremio addon that publishes a catalog whose `type` is `music` now feeds a **MUSIC** tab: catalogs, selection groups, search and tracks come from the addon, and audio plays through a Media3 media session with a notification, media keys and background playback.

- **The tab follows the catalog** — Musicbox is recognized from the declared catalog type, never from a name, so a live addon's "Music" channel stays a live catalog. With no music catalog registered there is no **MUSIC** entry in the top bar at all. Catalogs and their `extra` groups render as chips (a fixture addon's `genre` group shows *All / Synthwave / Ambient*); a catalog answers the search box only when it declares a `search` extra, and hits from every such catalog merge, de-duplicate by addon URL + id and cap at 200.
- **Playback** — a `MediaSessionService` owns one ExoPlayer playlist: system notification with track title and artist, media keys and Bluetooth, audio-only (video tracks are disabled), and next/previous over the queue. Music keeps playing with the screen off and keeps its place when the app UI is left.
- **Skip non-music sections** (default on) uses SponsorBlock's `music_offtopic` category through the privacy-prefix API — only the first 16 bits of a hashed video id leave the device — and seeks past community-marked talking intros, interludes and outros when the track id is a YouTube video id. The song itself is never cut.
- **Per-profile state** — recently played (50), the last queue and the playhead belong to the profile that started the session; switching profile ends it, and clearing caches does not lose the resume point.
- **Kids profiles never get the tab** — music catalogs carry no rating metadata to filter on, so **MUSIC** (and **SEARCH**) is removed rather than filtered, and leaving Kids still requires the parental PIN.
- **Audio cache** (OFF / 256 MB / 512 MB / 1 GB, default 512 MB) keeps recently played bytes on disk keyed by addon URL + id, not by the resolved URL, so a track survives its link expiring. It is a replay cache, not a download: the least recently played entry is evicted first and a budget change applies the next time Musicbox starts. **Settings → Playback → Storage** shows `MUSICBOX <size>` and clears it separately from artwork, channel lists and the guide index.
- The addon contract, stream resolution rules and a self-hosted reference resolver are documented in [`docs/music-addons.md`](docs/music-addons.md).

## Verified on 12.111

- `./gradlew assembleRelease -PallAbis=true -PcinemaIteration=12.111` and `./gradlew assembleRelease -PcinemaIteration=12.111` — both BUILD SUCCESSFUL. `aapt dump badging` reports `versionCode 120111` / `versionName 12.111` for both APKs; the 32-bit package contains only `lib/armeabi-v7a`, the all-ABI package contains `armeabi-v7a`, `arm64-v8a`, `x86` and `x86_64`. The all-ABI build installed over 12.110 on emulator-5554 with app data kept; 12.110 stayed installed until the new build passed the checks below.
- With no music source the top bar has no **MUSIC** tab. After registering a local fixture addon (`org.fixture.music`, 2 catalogs, 4 tracks) the tab reads `2 catalogs · Fixture Music · 4 tracks`, lists both catalogs as chips, shows the GENRE chips *All / Synthwave / Ambient*, and `genre=Synthwave` and `search=orbit` issue the encoded extra request and return only the matching tracks.
- Playing *Midnight Intro Test* raised the media notification (`id=1001`, foreground service, `android.title` *Midnight Intro Test*, `android.text` *SoundHelix*); with the screen off the AudioTrack position kept advancing and playback resumed at the same playhead on return. SponsorBlock skipped the fixture's `music_offtopic` segment at 12.4 s.
- Recents, queue and playhead stayed per profile, and Kids profiles showed neither **MUSIC** nor **SEARCH**; leaving Kids asked for the parental PIN.
- **Cache budget:** Storage reported `MUSICBOX 5.0 MB` after a cached run and the **MUSICBOX** button cleared it to `0 B`; with the budget OFF, a 35 s playback left `MUSICBOX 0 B`; with 256 MB, playback past the 5 MiB cache-fragment boundary wrote `MUSICBOX 8.5 MB`. The setting was returned to the 512 MB default before finishing.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema181126v12.111.apk` | `armeabi-v7a` (TV boxes) | 76,800,086 bytes | `760b958ea52d3c6a0dfc234b5f99cad45e5a0836723e46734dbbadcaed3599c4` |
| `Cinema181126v12.111-allabis.apk` | all ABIs (armeabi-v7a, arm64-v8a, x86, x86_64) | 329,998,770 bytes | `1cb171dee74a0d1e97ac97e8ab80b052c0310c94b846d311e7dd9a5043c3638c` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema181126v12.111.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists, music recents and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.89 (previous)

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.89 — No black backdrop, calmer motion

The **OPEN WITH** window no longer paints a full-screen black scrim over the video, and the app's motion vocabulary is shorter and quieter so navigation settles instantly instead of animating through it.

- **No black block** — the picker is a glass card floating directly over the paused frame; the video behind it stays visible around the card at all times. Nothing is drawn across the rest of the screen, so the window reads as an overlay rather than a blacked-out page.
- **Tabs fade, they do not slide** — tab changes are a 150 ms fade-in over a 120 ms fade-out with no horizontal slide, and the detail theater enters and leaves on the same short fade with no scale. The incoming screen settles in a fraction of a second, which also shortens the window where two full screens are composed at once on a low-RAM box.
- **Focus lands sooner** — Home, detail and Playroom reclaim D-pad focus 150–160 ms after they appear (previously 220–260 ms), so the first key press after a navigation step is not swallowed.
- **Smaller focus lift** — cards scale to 1.03× and buttons to 1.02× (previously 1.04–1.06×) over 110–120 ms, so focus still reads without the grid visibly bouncing.
- **Quieter background motion** — the hero backdrop crossfades in 320 ms (was 700 ms) and no longer pans; loading shimmer sweeps on a 2.2 s cycle (was 1.5 s); the player OSD fades in 140 ms and out in 160 ms.

## Verified on 12.89

- `./gradlew assembleRelease -PallAbis=true -PcinemaIteration=12.89` and `./gradlew assembleRelease -PcinemaIteration=12.89` — both BUILD SUCCESSFUL; the all-ABI release installs as `versionCode 120089` / `versionName 12.89` over 12.88 with app data kept.
- On emulator-5554, **⋮ → Play in external player** now paints only the card: the glass picker sits over the visibly paused frame, sky and trees visible around every edge, with the system chooser row, Just Player, the raw URL field and **DONE (BACK TO PLAYER)** all on screen. No full-screen black backdrop remains.
- **DONE** returns to the same player instance and resumes from the same playhead (00:12, playing); BACK from the player exits to the app. One player task throughout.
- Tab switches (Home → Movies → Settings) settle on the 150 ms fade with no slide or scale, and Home, detail and Playroom show the focused card within ~150 ms of appearing.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema131126v12.89.apk` | `armeabi-v7a` (TV boxes) | 76,302,851 bytes | `630a12d2bf70e6ce80a063da03be5726ced0e4674c9acbc534c48ccf3782fdc0` |
| `Cinema131126v12.89-allabis.apk` | all ABIs (arm64-v8a, x86, x86_64) | 329,501,493 bytes | `1367d68716fd3bfc5cbcd2ae70c4e3cddc6dd30dbd5becf6decfa38da0cc0d25` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema131126v12.89.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.88 (previous)

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.88 — One OPEN WITH window, one player at a time

Handing a stream to an external player no longer closes the app player before the transfer happens. **OPEN WITH** now opens a focused window that lists the ways out of the app, and the app player stays alive — paused at the same position — until a chosen player is actually on screen.

- **The window** — titled *OPEN WITH ANDROID PLAYER* with the stream name in the subtitle, it opens on the system program chooser (`ACTION_VIEW` badge, the default row) followed by every detected player on the device: JustPlayer (*Pure ExoPlayer v2 / Media3*), VLC (*LibVLC hardware decoder*), MX Player (*HW+ codec engine*), mpv (*GPU-accelerated libmpv*) and any other package the system reports, each with its package id and a monogram tile. A read-only **Raw stream URL** field with **COPY** serves players that take a pasted link, and **DONE (BACK TO PLAYER)** leaves the window without launching anything.
- **The player is not torn down** — opening the window pauses playback and keeps the same `Player` instance; no second instance is created, so the decoder, buffered queue and playhead all survive. **DONE**, BACK and ✕ resume exactly where the film was if it was playing before.
- **Only one player persists after the transfer** — picking a named player launches it with `ACTION_VIEW` (package-targeted, stream URL, `headers` extra) and keeps the app player alive until that app has actually covered the screen (`ON_STOP`); the app player then finishes, leaving the external player as the only instance running. The system chooser is not a player: choosing it never finishes the app player.
- **Switching back is a first-class option** — if the hand-off does not stick (the chosen app declines, or you come straight back), returning to the app resumes the same paused instance and the player shows *Back in the app player*. Before launching, **DONE (BACK TO PLAYER)** is the same escape. A launch that no app accepts reports *Nothing on this device accepted the stream. Install a video player or copy the URL.* inside the window, and a hand-off that never reaches the foreground reports *Hand-off to … did not start · still in the app player* after six seconds.
- **Headers and UA are unchanged** — the hand-off still carries the browser UA preset, addon proxy headers and pipe-syntax headers as an alternating key/value `headers` String[] extra.

## Verified on 12.88

- `./gradlew assembleRelease -PallAbis=true -PcinemaIteration=12.88` and `./gradlew assembleRelease -PcinemaIteration=12.88` — both BUILD SUCCESSFUL; the all-ABI release installs as `versionCode 120088` / `versionName 12.88` over 12.87 with app data kept.
- On emulator-5554, **⋮ → Play in external player** opens the *OPEN WITH ANDROID PLAYER* window over the paused app player: the system chooser row is highlighted with its `ACTION_VIEW` badge, Just Player and Photos are listed with package ids, the raw URL field copies to the clipboard via **COPY** (label flips to *COPIED*), and **DONE (BACK TO PLAYER)** is fully on screen at 411 dp tall — only the row list scrolls.
- **DONE** returns to the same paused player and resumes where it was. Choosing Just Player launches `act=VIEW … pkg=com.brouken.player` from `launchedFromPackage=com.streamline.cinema`, the app player finishes only after Just Player covers the screen, and only the Just Player task remains — BACK then lands on the app's Settings pane, never a second player.
- Choosing the default system chooser opens `com.android.intentresolver/.ChooserActivityLauncher` over the still-paused app player; BACK returns to the same `PlayerActivity` and the film keeps playing — one player instance throughout.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema131126v12.88.apk` | `armeabi-v7a` (TV boxes) | 76,302,852 bytes | `a41b7d49b205768ec85f5fc30fc5c3af7112d4761f6368ecd918b00ab2a1c64a` |
| `Cinema131126v12.88-allabis.apk` | all ABIs (arm64-v8a, x86, x86_64) | 329,501,496 bytes | `44e1b2882820fb856f08129e7d89aa9ecc2d4eef585ba4201ac904f3b26cc6f8` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema131126v12.88.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.87 (previous)

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.87 — Kids and adult libraries are separate catalogs

A title approved for Kids no longer exists in the adult library, its favorites, Continue Watching or its discovery rails. Approval is the split.

- **Approval means ownership** — `CatalogItem.visibleTo(profile, approved)` decides every list: a Kids profile sees exactly the parent-approved keys, and every other profile sees the rest of the hall (still filtered by its maturity rank). Approving a title — from **Settings → Parental → MANAGE KIDS LIBRARY** or **ADD TO KIDS** on a detail page — moves it out of the adult Movies / TV Shows libraries, Favorites and Continue Watching and into the kids library in the same moment. Revoking it moves it back.
- **Discovery is split too** — Home's hero, Top 10, Because-you-watched, New Releases and genre rails, the local Playroom fallback, the trending mix, `loadRelated` and the remote "because" results all run through the same predicate. An approved kids title can never appear in, or fuel, an adult recommendation, so letting a child watch something no longer skews the grown-ups' home page.
- **Kids have no acquisition surface** — the top-bar **SEARCH** was already hidden for Kids; the Movies / TV Shows toolbars now stop rendering **IMPORT** for them as well. An empty kids library explains *A parent can add approved movies and series to this profile.* with no action button. Playroom and Import stay hidden routes, PIN-gated behind the adult side.
- **Approval only where it can work** — **ADD TO LIBRARY** is hidden for a title that is already approved for Kids (approval already owns it), and **ADD TO KIDS** appears only for adults and only for hall titles; approving a TMDB result imports it first, as before. The curated title disappearing from the adult page is the immediate feedback.
- **Curation still sees everything** — **MANAGE KIDS LIBRARY** lists the unfiltered hall, so a parent can revoke an approval; the header now reads *N approved · these titles and channels live only in Kids profiles*, and **CLEAR APPROVED** explains that it moves every approved title back to the adult library.
- **No migration** — the split is derived from the persisted approved set, so titles approved before this build leave the adult surfaces on first launch with no library rewrite.

## Verified on 12.87

- `./gradlew testDebugUnitTest assembleRelease -PallAbis=true` — BUILD SUCCESSFUL. New `LibrarySplitTest` (5 tests): an approved movie is visible to Kids and hidden from adult and teen profiles; an unapproved movie stays out of the Kids library but remains in the adult one; un-approving returns a title to the adult library; a Teen profile still filters an R rating; catalog keys stay stable through a metadata refresh so approval survives re-enrichment.
- On emulator-5554 the all-ABI release installs as `versionCode 120087` / `versionName 12.87` over 12.86 with app data kept. A Kids profile created from the gate shows **Kids Mode** with *No approved titles yet…*, the top bar has no **SEARCH**, and the Movies tab shows *A parent can add approved movies and series to this profile.* with no **IMPORT** button; the adult Movies toolbar still shows **IMPORT**, and the profile gate reports `PROFILES LOCKED · rating lock uses your parental PIN` while Kids is active.
- The emulator had no seeded catalog at verification time, so the adult-side exclusion was exercised through the unit suite rather than a live poster grid.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema131126v12.87.apk` | `armeabi-v7a` (TV boxes) | 76,286,467 bytes | `0c45f0a6d1e31d474d0800de29b7d9217045b16526dcf4fe3172422563a6dcab` |
| `Cinema131126v12.87-allabis.apk` | all ABIs (arm64-v8a, x86, x86_64) | 329,468,724 bytes | `506ea9e3d7669e1b33514fb34a03bb7799b75e775270883d58c17618746ab2f9` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema131126v12.87.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.86 (previous)

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.86 — Pipe headers that never fail, deep buffers on demand

Header injection now survives the malformed suffixes real playlists contain, and a film or episode can be told to buffer 50 s ahead instead of the tuned default.

- **Fail-free pipe parser** — `https://cdn/stream.m3u8|User-Agent=…&Referer=…` is parsed without throwing and without ever failing the request. `&` and `|` both separate fields (whitespace allowed around separators and `=`), values may be quoted, `%XX` runs are decoded while a literal `+` is preserved, and names are matched case-insensitively so `User-Agent`/`user-agent` collapse to one header. Invalid names, non-printable values and HTTP framing headers (`Host`, `Connection`, `Keep-Alive`, `Content-Length`, `Transfer-Encoding`, `Trailer`, `TE`, …) are dropped instead of reaching OkHttp, where one bad name fails the whole load. A pipe that yields no valid header stays part of the URL, so a URL that legitimately contains `|` still works.
- **One parser for every surface** — live channel tuning, film and episode playback, IPTV playlist and guide downloads, Stremio addon sources, the native HLS proxy, the source probe and the external `ACTION_VIEW` hand-off all go through the same `parse`/`mergeHeaders`, so a header that works on one path works on all of them. `withHeaders` rebuilds the syntax for persisted sources and round-trips through `parse`.
- **High-capacity buffering (MP4 / MKV)** — Settings → Playback → **Bandwidth & buffering** gains a toggle that pins the progressive video window to **15 s fill · 50 s forward · 2.5 s start · 5 s re-buffer**, the deep profile meant to absorb a line that dips mid-film. It wins over the video buffer tier for MP4/MKV only: adaptive HLS/DASH keeps its segment-sized window (ABR gains nothing from a 50 s queue), and low-RAM boxes keep enforcing their byte budget, so the wider window can never grow past the RAM the device reports. Turning it on also deepens the VLC/MPV caches to 5 s / 30 s.
- **Visible state, persisted choice** — the group hint reads `HIGH CAPACITY`, the **MP4 / MKV load control** row prints the resolved `min 15 s · max 50 s · start 2.5 s · re-buffer 5 s`, the flag rides along in the settings backup (`highCapacityBuffer`), and the player logs the active profile on every tune.

## Verified on 12.86

- A loopback fixture (port 8099) logged the headers it actually received. A progressive MP4 played from `http://10.0.2.2:8099/oceans.mp4|User-Agent=PipeTest/9.9&Referer=https://pipe.test/` arrived as `ua=PipeTest/9.9 referer=https://pipe.test/`, and an HLS master at `…/live.m3u8|User-Agent=LivePipe/1.0&Referer=https://live.test/` arrived as `ua=LivePipe/1.0 referer=https://live.test/`, with playback continuing through the remote variant.
- The tolerant syntax `…oceans.mp4| User-Agent = %22Quoted%20UA/3.0%22 & Host = evil.test & Referer=https://pct.test/a+b` reached the server as `ua=Quoted UA/3.0 referer=https://pct.test/a+b`: quoting and `%XX` decoded, `+` kept literal, the reserved `Host` header dropped, and the request succeeded.
- With the toggle on, an MP4 tuned with `Load control · progressive · 15000/50000 ms · start 2500 ms · re-buffer 5000 ms · back 120000 ms · high capacity`, and Settings showed **MP4 / MKV load control: min 15 s · max 50 s · start 2.5 s · re-buffer 5 s** with **VLC / MPV cache: 30 s MPV · 5 s VLC**. Turning it off returned the progressive row to the device's tier window, and an HLS tune stayed `Load control · adaptive · 8000/8000 ms …` with no high-capacity suffix.
- `StreamSourceTest` (16 tests, seven new: separators, quoted and percent-encoded values, invalid/reserved names, case-insensitive names, headerless suffixes, merge sanitising, round-trip) and `BufferTuningTest` (8 tests, including the pinned window on every tier and low-RAM, plus the deepened native caches) pass with the rest of the unit suite.
- The all-ABI release installs as `versionCode 120086` / `versionName 12.86` and boots to the profile picker.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema131126v12.86.apk` | `armeabi-v7a` (TV boxes) | 76,270,101 bytes | `f580d5aec02ed63640c4956b9555edb7b5784a8aa3c2a664537a50715e84225e` |
| `Cinema131126v12.86-allabis.apk` | all ABIs (arm64-v8a, x86, x86_64) | 329,468,743 bytes | `7d1c37f116054b287bf66efbdd44d2c5e41c89d6de7a1d9edd6439f848439ae8` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema131126v12.86.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.85 (previous)

## New in 12.85 — See the buffer, start with captions off

The player's timeline now shows what has actually been downloaded, and captions no longer switch themselves on for a profile that asked for a subtitle language.

- **Buffer band on the seek bar** — the track now carries three layers: the dim rail, a solid grey band for the span the player has already loaded, and the gold playhead on top. `Player.bufferedPosition` is read on the same 1 s tick as the playhead, so the band grows and shrinks with the real download and shows how much headroom is left before a slow source stalls; it is clamped to start no earlier than the playhead, so it can never paint behind the gold. On a fully loaded file the band reaches the right edge while the gold stays with the viewer.
- **Native engines draw no band** — VLC and MPV publish only a playhead (buffered = position), so the band simply has no width there and the bar looks exactly as before. Live is untouched: it keeps the guide-based programme timeline, where a download buffer has no meaning.
- **Captions start off everywhere** — the text track type is disabled (`setTrackTypeDisabled(TRACK_TYPE_TEXT, true)`) from the first frame for every title, whatever the profile, so Media3 no longer auto-selects the first embedded track and burns it over the opening shot. The dock control reads `Subtitles · Off` until a track is chosen, and enabling captions later still works from the same panel.
- **The profile still decides the language** — a profile's subtitle language is applied as `setPreferredTextLanguage` with `setSelectUndeterminedTextLanguage(false)`, so the first manual caption switch lands on the chosen language (or the audio language for "auto") instead of the first track in the file. "Off" in the profile no longer has to fight the player's own default.
- **One less race in track setup** — the per-track callback now only re-applies the audio override; it no longer flips the text track on when a profile names a language, which is what used to re-enable captions after the player was built.

## Verified on 12.85

- On the installed build, a 10:34 HLS title paused at 00:59 showed a solid grey band running from the gold playhead to the loaded edge, with the dim rail continuing past it to the right; the band tracked `bufferedPosition` across the 1 s tick and disappeared when the playhead reached the end of the loaded span.
- The same session's dock showed the captions button focused with the hint `Subtitles · Off` and no burned-in text over the opening frames, while the rest of the OSD (transport, display `Fit`, sources, `AUTO` decoder, `2.0`, more) stayed unchanged.
- No band is drawn without a duration (live), and the seek bar's scrub, ±10 s and focus behaviour are untouched.
- `compileDebugKotlin` and `assembleDebug -PallAbis=true` pass, and the release build installs as `versionCode 120085` / `versionName 12.85` (`x86_64` on the emulator).

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema131126v12.85.apk` | `armeabi-v7a` (TV boxes) | 76,270,090 bytes | `649ec829720d48e082b388ef3fae796f10c2fb5935b172dd328467e46e8644a2` |
| `Cinema131126v12.85-allabis.apk` | all ABIs (arm64-v8a, x86, x86_64) | 329,468,723 bytes | `e77155fe43dd7a0928db561c0975560c41d46132b5d5fe9e0d83bb70552a17d1` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema131126v12.85.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.84 (previous)

## New in 12.84 — Every source reaches the right extractor

Three ways an addon stream used to die before its first frame are fixed in one pass: headers that never reached the player, short links handed over unresolved, and manifests with no file extension left to progressive extraction.

- **One header merge for every path** — pipe headers (`url|Referer=…&User-Agent=…`), `behaviorHints.proxyHeaders.request` and the settings UA merge through a case-insensitive map, so the same set is used by Media3 (`OkHttpDataSource`), the native HLS proxy and the external `ACTION_VIEW` `headers` extra. A source can no longer put both `User-Agent` and `user-agent` on the wire — the duplicate pair is what makes CDNs answer 400 — and an addon-supplied UA wins over the app default.
- **Short links unwrapped before playback** — an addon URL without a media extension walks its 301/302/303/307/308 chain while the source list is built (four sources per addon, so a slow redirect cannot stall the search) and the player gets the final absolute manifest URL. That is what lets a playlist's relative `segment.ts` resolve at the CDN instead of at the shortener, and credentials are still stripped when a hop changes host or drops HTTPS.
- **Explicit stream kind, not a guess** — `StreamUrls.kindOf` classifies each source from its extension, then the response `Content-Type`, then the first 4 KB of the body (`#EXTM3U`, `<MPD`, `<SmoothStreamingMedia`), and the result becomes `MediaItem.setMimeType(APPLICATION_M3U8 / APPLICATION_MPD / APPLICATION_SS)`. A token endpoint with no `.m3u8` suffix now gets the HLS extractor instead of `UnrecognizedInputFormatException`, and the same kind picks the HLS proxy and the external intent's MIME.
- **Live and bare links too** — live channels and direct URLs that skipped the source search run the same resolution at load time, so the fix is not limited to addon VOD results.

## Verified on 12.84

- On the installed build, a fixture addon short link (`/short/hls` → 302 → `/api/token/abc123`) whose token endpoint answers 403 unless the Referer, UA and hint header all arrive loaded through the HLS extractor with no 403. The fixture logged one resolver hit on `/short/hls`, then only `/api/token/abc123` requests, and logcat showed `HlsMediaPeriod` / `HlsSampleStreamWrapper` — the explicit `application/x-mpegURL` and not progressive extraction.
- **OPEN WITH** on the same source opened the chooser with `dat=http://10.0.2.2:8099/api/token/abc123 typ=application/x-mpegURL headers=Referer,https://fixture.test/,User-Agent,FixturePlayer/1.0,X-Fixture-Token,abc` — one UA, pipe and behaviour-hint headers merged, and the resolved URL rather than the short link.
- A pipe-only source (`…|Referer=https://pipe.test/&User-Agent=PipePlayer/2.0`, no behaviour hints) cleared its own header gate on Media3 and handed off with `headers=Referer,https://pipe.test/,User-Agent,PipePlayer/2.0`.
- The fixture serves placeholder TS bytes, so preparation ends with `Stream data is malformed`; that error itself confirms the HLS extractor was selected and the playlist was read with the forwarded headers.
- `StreamSourceTest` (9 tests: kind precedence, prefix sniffing, `needsKindDiscovery`, redirect resolution over a loopback server, pipe-header precedence, unique header pairs, `mimeFor`) and the full unit suite pass.
- The all-ABI release installs as `versionCode 120084` / `versionName 12.84`.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema131126v12.84.apk` | `armeabi-v7a` (TV boxes) | 76,270,082 bytes | `6f80d6547bd9a44044b4e016fb1c9f96ade61b2acfb090e9c232b91a743d9a13` |
| `Cinema131126v12.84-allabis.apk` | all ABIs (arm64-v8a, x86, x86_64) | 329,468,726 bytes | `78b60416868e726f9ee4da498389147bd2d93b64104c04c588a232c9061df1b1` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema131126v12.84.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.83 (previous)

## New in 12.83 — Type the PIN

The parental PIN can now be typed on a physical or remote keyboard, not only tapped on the keypad. Digits land as dots, so the PIN is never shown.

- **Direct digits** — 0–9 on the number row or the numpad fill the active PIN field; DEL/Backspace removes the last digit.
- **No IME** — the key events are captured as PIN input, so no soft keyboard or text field opens and nothing is echoed on screen.
- **Every PIN surface** — the shared PIN dialog (Kids Mode lockout, leaving a Kids profile, 18+ gate) and Settings → Parental (current / new / confirm PIN and the adult gate) all take typed digits.
- **Auto-advance** — in Settings the target moves current → new → confirm as each field fills, so changing the PIN is three groups of four digits and SAVE PIN.
- **Focus-proof** — the Parental pane drains typed digits from the activity's key dispatch, so they land even while focus sits on the top bar, and the on-screen keypad keeps working for pointer-only boxes.
- **Scoped** — capture only exists while a PIN surface is showing, so the TMDB key, playlist URL and other text fields keep their normal typing.

## Verified on 12.83

- On the installed all-ABI release, hardware digit key events filled Settings → Parental with dots, no soft keyboard appeared, DEL removed a digit, typing advanced current → new → confirm on its own, and SAVE PIN stored the change (`CUSTOM PIN`); the same digits landed with focus on the top bar.
- The shared Kids lockout dialog (`Settings are locked`) took four typed digits, enabled UNLOCK and accepted the saved PIN; the typed current PIN also removed it afterwards (`Parental PIN removed · 18+ hidden`).
- The all-ABI release installs as `versionCode 120083` / `versionName 12.83`.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema121126v12.83.apk` | `armeabi-v7a` (TV boxes) | 76,270,088 bytes | `69431491c691567475b0133229222ab5ba73d97f9e710925fdea79039deb5d23` |
| `Cinema121126v12.83-allabis.apk` | all ABIs (arm64-v8a, x86, x86_64) | 329,468,730 bytes | `dc60a4fec81463c3df4f9d79f8169f6ccf3a1ef40dd5ea98b091bb9f991aa07e` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema121126v12.83.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.82 (previous)

## New in 12.82 — Accordion playlist rows

Settings → IPTV & EPG used to give every playlist a fully expanded card, so a second playlist pushed the rest (and its own EDIT button) below the pane. Each playlist is now a compact row that expands on demand.

- **One row per playlist** — the header shows the name, `M3U / M3U8 · N channels · EPG linked / no EPG`, an ACTIVE or PAUSED pill and a ▾/▴ chevron. Every saved playlist stays visible and reachable no matter how many are loaded.
- **Accordion, not a wall** — opening one row closes the other, so the pane never grows past a single open panel.
- **Details on expand** — the panel holds the playlist address, the `Parsed · N channels · N malformed` report, the EPG SHIFT chips (`AUTO -1H`, `-1H`, `-30M`, `+30M`, `+1H`, plus `AUTO` when a manual shift is active) or `No EPG guide linked · add one with EDIT`, and the EDIT · RELOAD · PAUSE/RESUME · REMOVE actions.
- **EDIT unchanged** — the same edit dialog (name, playlist URL, guide override) opens from the expanded row, and closing it returns focus to that row's EDIT button.

## Verified on 12.82

- On the installed all-ABI release, two host fixtures (`10.0.2.2:8099/playlist.m3u` and `/playlist2.m3u`) render as two compact rows: `SecondList · M3U / M3U8 · 3 channels · no EPG` and `Test Provider · M3U / M3U8 · 6 channels · EPG linked`, each with its ACTIVE pill and a ▾ chevron.
- Expanding `SecondList` shows its URL, `Parsed · 3 channels`, `No EPG guide linked · add one with EDIT` and EDIT · RELOAD · PAUSE · REMOVE, while `Test Provider` collapses to its header.
- Expanding `Test Provider` shows `Parsed · 6 channels · 1 malformed` and `EPG SHIFT AUTO -1H` with the stepper chips; EDIT opens the edit dialog with the name, URL and guide populated, and CANCEL restores focus to that row.
- The all-ABI release installs as `versionCode 120082` / `versionName 12.82`.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema121126v12.82.apk` | `armeabi-v7a` (TV boxes) | 76,270,077 bytes | `6fdc74a8cbcfdac56a0306a4329c2554a4c1e029200ca40d11e5bb9c612c5a3e` |
| `Cinema121126v12.82-allabis.apk` | all ABIs (arm64-v8a, x86, x86_64) | 329,468,725 bytes | `d8163c1fa4bf7ef55856f25547424042d74a0044eaea8b56899728381fa50048` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema121126v12.82.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.81 (previous)

## New in 12.81 — Quieter Live header

The Live tab keeps its diagnostics but stops putting them in the way of the channels.

- **ADD ONS removed** — the button duplicated Settings → Addons and made the action row long for no gain, so it is gone from the Live header.
- **DETAILS moved up** — the details button now sits in that top-right slot beside REFRESH and opens the same **Guide status** dialog. It stays disabled until a guide or playlist report exists, so it never opens an empty sheet.
- **Inline status removed** — the `Guide adjusted · Playlist · 1 malformed` sentence that ran under the action row is no longer drawn. The catalog chips now occupy that row alone.
- **Nothing lost** — every line the sentence summarised (the guide report, the `-1h` shift notice and the playlist parse report) is still listed in the DETAILS dialog.

## Verified on 12.81

- On the installed all-ABI release the Live header reads LIST · ARRANGE · GUIDE · REFRESH · DETAILS, with no ADD ONS button and no status text under the cards' header.
- Opening DETAILS shows `GUIDE · 6 channels`, `◷ Test Provider: guide is -1h off — adjusted` and `PLAYLIST · Test Provider · 6 channels · 1 malformed`.
- The all-ABI release installs as `versionCode 120081` / `versionName 12.81`.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema121126v12.81.apk` | `armeabi-v7a` (TV boxes) | 76,270,086 bytes | `e032e223778f9f733d461831f3d501654370c71b95e6d2097fda7f9ec295314a` |
| `Cinema121126v12.81-allabis.apk` | all ABIs (arm64-v8a, x86, x86_64) | 329,468,739 bytes | `cf38d590c9a581ddaf31208859a62fd8eaf8439d6bdcb4fba1ea250260c2d915` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema121126v12.81.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.80 (previous)

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.80 — Edge-to-edge channel artwork

The Live cards now treat the logo as their fill instead of a picture inside a frame, so the glass treatment carries the card rather than a visible inset.

- **No more frame** — the 14 dp horizontal / 10 dp vertical artwork inset is gone. It exposed the card's panel fill as a band around every logo, which read as a border and cheapened the cards.
- **Artwork as fill** — the 16:9 logo paints edge to edge inside the 12 dp glass clip, with `ContentScale.Fit` still keeping the whole logo visible (no zoom or crop). Letterboxing only appears for artwork whose aspect ratio differs from the card, and it sits directly under the image.
- **Glass-only edge** — the card keeps just the glass vocabulary: a 1 px edge light and the gold focus underline; there is no solid frame, halo or inset.
- **Consistent list rows** — the 76 dp list thumbnails drop their 4 dp inset and fill their rounded clip the same way.

## Verified on 12.80

- On the installed all-ABI release the Live grid renders every logo to the card edge in both the grid and the LIST rows; no 14 dp band or panel frame is visible, only the glass edge light and focus underline.
- The all-ABI release installs as `versionCode 120080` / `versionName 12.80`.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema121126v12.80.apk` | `armeabi-v7a` (TV boxes) | 76,270,092 bytes | `f871a7da38482dc62e09b4476033c7ba0bf0d307e92aa5c4f36dde02d3a942fe` |
| `Cinema121126v12.80-allabis.apk` | all ABIs (arm64-v8a, x86, x86_64) | 329,468,731 bytes | `047310adca78043d8f9905091e85933a2d16becd0e067d5d3b358d37184c4465` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema121126v12.80.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.79 (previous)

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.79 — Live artwork, a list view and a quieter header

The Live tab keeps its premium cards, but the artwork now fits, a compact list joins the grid, and guide/playlist diagnostics no longer push the channel rows down.

- **Fitted channel logos** — card artwork renders with `ContentScale.Fit` and a slim 14 dp / 10 dp inset over a panel background, so 16:9 channel logos sit whole inside the card instead of being zoomed and cropped. The bottom scrim was deepened so the NOW title and time span stay legible over bright artwork.
- **LIST / GRID toggle** — a new toggle next to ARRANGE switches between the artwork grid and 76 dp compact rows: fitted logo thumb, channel name with category and release info, the current programme with `start – stop` and its progress bar, and tiny LIVE / TUNING / DEAD badges. Long-press OK stars a channel and, while arranging, Up/Down reorders channels in the list exactly as in the grid. The choice is persisted as `listView` in `live_prefs.json`, and the row list keeps its own focus/scroll memory when toggling.
- **One-row status line** — catalog chips and the guide/playlist status share a single row: the chips scroll on the left, while a muted dot, one ellipsized sentence (`Guide adjusted · …`, `Playlist · N malformed`, `Guide update failed`) and a right-aligned **DETAILS** button sit on the right. **DETAILS** opens a wide (620 dp) **Guide status** dialog listing the EPG source, the guide line, the shift notice and the playlist report, with the platform width cap opted out so the text is no longer cramped.
- **Aligned header** — the meta line reads `N channels · 1 catalog` / `N catalogs` (no more "1 catalogs"), and tighter top padding and spacers leave room for the full card captions at 1080p.

## Verified on 12.79

- On the installed all-ABI release, the Live grid shows every channel logo whole inside its card with the NOW overlay and caption visible on the first two rows.
- The LIST toggle switches to compact rows (logo thumb, name/category, NOW title with `10:00 – 11:00` and a gold progress bar, LIVE badge) and back to the grid; `files/live_prefs.json` holds `"listView":true` while list mode is selected.
- The catalog/status row and its **DETAILS** dialog render at the widened 620 dp width.
- The all-ABI release installs as `versionCode 120079` / `versionName 12.79`; `testDebugUnitTest` passes with no failures.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema121126v12.79.apk` | `armeabi-v7a` (TV boxes) | 76,270,098 bytes | `1534300c8761b899e55afe554afdd3cb24ecc0cc724a830c4dd9e18f5ec65e18` |
| `Cinema121126v12.79-allabis.apk` | all ABIs (arm64-v8a, x86, x86_64) | 329,468,743 bytes | `a947699a30650beb13ae01207a3acb029c835a7f9e058850e99e96a85149b88b` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema121126v12.79.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.78 (previous)

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.78 — Stream resilience when the provider goes quiet

The recovery paths added earlier are now complete: a provider that drops a socket, starves a segment or sends junk is retried in place when that can work, and failed fast when it cannot.

- **Fast-fail load policy** — a definitive 4xx (except 408 and 429), an unsupported manifest or container, and malformed manifest/container data no longer grind through the 0.5 / 1 / 2 / 4 / 8 s transport budget. Malformed data gets exactly one retry (usually a truncated transfer); everything else in that list fails on the spot, so failover or the error panel is not delayed by up to six pointless retries.
- **Trickle-safe stall detection** — the 15 s watchdog now compares anchors for both the playhead and the buffered position and counts the stream as frozen only when neither has moved 250 ms across the whole window, while the player is not paused, scrubbing or audio-suppressed. A provider that trickles in a few dozen milliseconds per second keeps playing instead of being misread as dead; a seek in either direction re-baselines the anchors.
- **Automatic on-demand resume** — a film that fails with a transient transport code reconnects the same source twice, after 3 s and 6 s, and re-seeks to the snapshotted playhead, so the retry costs no viewing position. Live keeps its three reconnects at 5 s, 10 s and 15 s.
- **Stall recovery before the panel** — a stall first re-prepares the same source after 2 s (twice as long on each further attempt, capped at 8 s): three attempts on live, two on a film, on the budget shared with error reconnects. Only when that budget is spent does the panel read **Playback stalled** / **Channel stalled** and hand over to source failover. The reconnect notice shows `Playback stalled · reconnecting in Ns` / `Connection lost · reconnecting in Ns`.
- **Re-armed after every reload** — the watchdog starts a fresh 15 s window on every re-prepare, so a reload is never mistaken for an immediate second stall.
- **Observable decisions** — each automatic retry logs the reason, attempt and delay on `StreamLine:player` (`stall · re-preparing the same source in 2000 ms (attempt 1/2)`, `transient · ERROR_CODE_IO_NETWORK_CONNECTION_FAILED · re-preparing …`).

## Verified on 12.78

- The full unit suite passes: 211 tests, 0 failures. `StreamLoadPolicyTest` drives the load policy with real `ParserException` / `InvalidResponseCodeException` instances (definitive 4xx final, 408/429 retried, unsupported final, malformed one retry then final), and `PlaybackWatchdogTest` adds the trickle, backward-seek and shared-budget cases to the existing live/on-demand watchdog matrix.
- **Stall path, end to end on the API 37 emulator:** a local HLS fixture that trickles a 188-byte TS packet every second without ever completing the segment produced `stall · re-preparing the same source in 2000 ms (attempt 1/2)` on logcat and the gold pill `Playback stalled · reconnecting in 2s` over the frozen frame; the player re-prepared the same URL automatically, the fixture served the next request in full, playback continued, and neither the `Playback failed` nor a second stall line appeared — recovery finished before the panel.
- **On-demand transient path, end to end:** a fixture that cut the first six requests of the second segment produced `transient · ERROR_CODE_IO_NETWORK_CONNECTION_FAILED · re-preparing the same source in 3000 ms (attempt 1/2)`, the pill `Connection lost · reconnecting in 3s`, and the seventh request served the real segment; the saved playhead was restored and playback continued without the error panel.
- `adb emu network delay` reported success but had no measurable effect on the guest (an HTTPS fetch still returned in 0.07 s), so both paths were exercised with a loopback fixture on `10.0.2.2:8099` instead of shaped networking.
- The all-ABI release installs as `versionCode 120078` / `versionName 12.78`; **Settings → About** reads `v12.78` and the updater shows `NO RELEASE` while the repository has no published release, as on 12.77.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema111126v12.78.apk` | `armeabi-v7a` (TV boxes) | 76,253,699 bytes | `b0961cd2ab28e123611684e12ad0c836fe2f2c37cd75f0cf6a484ddc676c0fc3` |
| `Cinema111126v12.78-allabis.apk` | all ABIs (arm64-v8a, x86, x86_64) | 329,452,330 bytes | `8c87cfec4bc56e43d0fa1866f18ec366080fe735c25c16c1be330065220cc6d7` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema111126v12.78.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.77 (previous)

Leanback Android TV client for TMDB discovery, Stremio addons and IPTV playlists, built for 32-bit TV boxes.

## New in 12.77 — Update sync with GitHub releases

The app now reads this repository's GitHub Releases and can install a newer build without leaving the couch.

- **Startup sync** — four seconds after launch, when **Settings → About → Check GitHub releases** is on (the default), the app calls `/repos/M3UCurator/StreamLine-Cinema/releases/latest`. A newer tag opens an **Update available** prompt with **INSTALL UPDATE** / **LATER**; the prompt stays dismissed per tag.
- **Manual check** — **Settings → About → Updates** shows the sync toggle, the current state chip and a status line, with **CHECK NOW**. The same group carries **DOWNLOAD & INSTALL** when a release is available.
- **Numeric version comparison** — `v12.100` counts as newer than `v12.99`, and `12.7` equals `12.70`. The installed version is `BuildConfig.ITERATION`.
- **Monotonic versionCode** — `versionCode` is now derived from the iteration (`major * 10000 + minor`, so 12.77 → 120077) and `versionName` is the iteration, so the system installer accepts the update over the previous build.
- **Flavor-aware asset pick** — an all-ABI install downloads the `-allabis` APK; a 32-bit TV install downloads the smaller `armeabi-v7a` APK. If only one APK is attached, that one is used.
- **Streamed download** — the APK is fetched with a 64 KB buffer into `cacheDir/updates` with live percentage, a free-space pre-flight and a byte-count check; partial files are deleted on failure or cancellation.
- **System installer hand-off** — `PackageInstaller` opens a full-install session for this package and the system shows its own confirmation. `UpdateInstallReceiver` forwards `STATUS_PENDING_USER_ACTION`, logs success and toasts failures. `REQUEST_INSTALL_PACKAGES` is declared; nothing installs silently.
- **Honest states** — `UP TO DATE · v12.77`, `NO RELEASE` (repository reachable, nothing published yet), `OFFLINE` (network/API failure), and `DOWNLOADING %`.

The updater reads only the latest non-draft, non-prerelease entry, so the release must be published and marked **Latest** with both APKs attached.

> **First update:** builds before 12.77 have no updater. Install 12.77 once by hand (`adb install -r Cinema111126v12.77.apk` or the all-ABI build); later releases can then sync from inside the app.

## Verified on 12.77

- `UpdaterTest` passes: tag parsing (`v` prefix, suffixes), numeric comparison (`12.100 > 12.99`, `12.7 == 12.70`), all-ABI/ARM asset selection and single-asset fallback.
- The all-ABI release installs over v12.76 on the API 37 landscape emulator as `versionCode 120077`, `versionName 12.77`, and launches.
- The startup check runs on schedule; logcat records `StreamLine:update: check failed: No published release on GitHub yet` while the repository has no published release, without disturbing the UI.
- **Settings → About** renders the **Updates** group with the toggle on, the status line `No release published yet · publish one at github.com/M3UCurator/StreamLine-Cinema/releases`, and **CHECK NOW**; tapping it issues a second request (two `check failed` entries in logcat). The **Application** group reads `v12.77`.
- A repository with no release previously produced an `OFFLINE` chip; the state is now split so a missing release is informational, while real network failures keep the offline styling.

## Assets

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema111126v12.77.apk` | `armeabi-v7a` (TV boxes) | 76,253,712 bytes | `c1c62832b1cd9b13d6e195466863876b7672a9947edbf89d281b3eff4df05b22` |
| `Cinema111126v12.77-allabis.apk` | all ABIs (arm64-v8a, x86, x86_64) | 329,452,353 bytes | `aa33ef5c7048d8419694d7cc55c1b26b965dd4ca7fa334813738d1f5cb41ba92` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. The in-app updater picks the matching file automatically.

## Install and update

```bash
adb connect <tv-box-ip>:5555
adb install -r Cinema111126v12.77.apk
```

To update, install the newer APK from Releases over the existing app, or use **Settings → About → DOWNLOAD & INSTALL** on 12.77 and later. Settings, library, profiles, playlists and watch progress are kept. Builds are signed with the Android debug key, so always update from this repository's releases; a build signed with a different key cannot install over this one.

## Requirements

- Android 6.0 (API 23) or newer, landscape TV or touchscreen device
- D-pad remote supported everywhere; no touchscreen required
- A TMDB key/bearer token or proxy, or your own catalogs/addons/playlists — the app ships no content sources

---

# StreamLine Cinema v12.76 (previous)

## New in 12.76 — Hardware & display

Settings → **Playback** → **Hardware & display** adds three switches for boxes and panels that need help with frame parsing, refresh-rate matching and background limits:

| Switch | What it does |
| --- | --- |
| **Amlogic fix (tunneling)** | Forces the direct MediaCodec path for streams that do not follow the standard MediaCodec specs. |
| **Auto frame rate matching (AFR)** | Switches the display to the stream's rate (23.976 / 24 / 50 / 60 Hz) and restores the previous mode when playback ends. |
| **Unrestricted battery usage** | Opens the system Doze/battery exemption for the player so background limits cannot cut sockets or clear buffers. |

The fixes reach every engine, not only the built-in player:

| Engine | Amlogic fix | AFR |
| --- | --- | --- |
| Built-in (Media3 / ExoPlayer) | `forceEnableMediaCodecAsynchronousQueueing()` + `setTunnelingEnabled(true)` | `preferredDisplayModeId` from `ExoPlayer.videoFormat.frameRate` |
| VLC (libVLC 3.7.7) | `--avcodec-hw=mediacodec --mediacodec-dr` | display mode matched from the published video track |
| MPV (libmpv) | `hwdec=mediacodec` | display mode matched from the published video track |

AFR only considers display modes of the same resolution as the current one and tolerates ±0.75 Hz, so a 60.00 Hz panel is not switched to 59.94 Hz for a 23.976 Hz file. The previous mode is restored when playback ends.

The battery row is live: it reads `PowerManager.isIgnoringBatteryOptimizations` on resume, flips the system dialog on and off, and reports `No battery panel on this device · wake locks still hold` where no panel exists.

## Verified on 12.76

- VLC with the Amlogic fix logged `StreamLine:engine: vlc caching=1500ms amlogic=true hw=mediacodec+mediacodec-dr`.
- MPV with the Amlogic fix logged `mpv cache-secs=10 amlogic=true hwdec=mediacodec` and, during playback, `StreamLine:afr: 60.00 Hz source · 60.00 Hz display kept (1 modes)`.
- The battery switch followed the system exemption state across a force-stop, and all three switches kept their values.
- On the test emulator the panel exposes a single 60 Hz mode, so an actual refresh-rate change could not be shown; with the Amlogic fix on, VLC's forced `mediacodec` path produced no video on the emulator's graphics stack, so AFR was verified on MPV. Both behaviours are expected on that hardware and were exercised on real decoder paths where possible.

## Application highlights

- **Three playback engines** — Media3, VLC and MPV, selectable per device, with external-player hand-off through the system chooser.
- **IPTV** — M3U/M3U8 and XSPF playlists, XMLTV EPG, a TV guide overlay, channel health memory, group filters and per-channel favourites.
- **Stremio addons** — catalogs, stream resolution, a source picker with provider grouping and quality/stream badges, and online subtitles.
- **TMDB discovery** — Playroom search, genre browsing, recommendations, locale and origin-country preferences, plus MDBList and JSON imports.
- **Profiles and Kids Mode** — per-profile libraries and progress, parent-approved whitelists, PIN-gated restricted actions.
- **Playback hardening** — HLS loopback proxy, redirect-chain resolution, DRM (ClearKey/Widevine through Media3), buffering tiers, weak-network preset, stall watchdog and automatic mirror failover.

## Assets (12.76)

| File | ABI | Size | SHA-256 |
| --- | --- | --- | --- |
| `Cinema111126v12.76.apk` | `armeabi-v7a` (TV boxes) | 76,237,257 bytes | `3d5c119ed00797002acdef562e99c40275b801b352e09c3019a5f18f0a11bc07` |
| `Cinema111126v12.76-allabis.apk` | all ABIs (arm64-v8a, x86, x86_64) | 329,435,905 bytes | `4029bb3d9e7bcf7fc5b4cd0c63c6e7f3d3c24c9d34372cef004d741b22b57d65` |

Install the `armeabi-v7a` build on Android TV boxes. The all-ABI build is for emulators and 64-bit devices that cannot install the 32-bit package. 12.76 has no in-app updater; updating from it is a manual download.
