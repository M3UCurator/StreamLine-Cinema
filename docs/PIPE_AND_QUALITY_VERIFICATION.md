# Pipe headers and stream quality cycler verification

## Automated coverage

Run these tests:

- `com.streamline.cinema.data.PipedMediaSpecSmokeCheck`
- `com.streamline.cinema.data.PipedHeaderClientsTest`
- `com.streamline.cinema.ui.player.QualityFilterTest`

Command:

```bash
./gradlew :app:testDebugUnitTest --tests 'com.streamline.cinema.data.PipedMediaSpecSmokeCheck' --tests 'com.streamline.cinema.data.PipedHeaderClientsTest' --tests 'com.streamline.cinema.ui.player.QualityFilterTest'
```

`PipedHeaderClientsTest` uses a loopback server. It checks that a derived client adds pipe headers to the first request and to the redirected request.

## Manual verification

### Pipe headers

1. Start a local HTTP server that logs request headers.
2. Make the server answer `/start` with a 302 redirect to `/final`.
3. Make `/final` return a short media body.
4. Play a stream URL in this form: `http://127.0.0.1:<port>/start|X-Test=value&Referer=https://site/`
5. Check the server log for `/start` and `/final`. Both requests must contain `X-Test: value` and `Referer: https://site/`.
6. Test a malformed pipe URL such as `http://127.0.0.1:<port>/start|junk&Host=evil`. Playback must not crash. The bad headers must not reach the server.
7. Test a pipe URL that returns 401 or 403. The app must still run its normal retry and engine fallback paths.

### Stream quality cycler

1. Play an adaptive stream with more than one resolution.
2. Check the top bar. The pill should show the tier and a detail, for example `AUTO 1080p`.
3. Press OK on the pill. The preset should move to the next tier.
4. Hold OK on the pill. The Stream quality panel should open.
5. In the panel, check the Video track list. It should list `Auto (adaptive)` and one row per track.
6. Select one track. The pill should show that track's tier and bitrate.
7. Press OK on the pill again. The pinned track should clear and adaptive playback should return.
8. Repeat with VLC or MPV when available. The pill should show the preset and reload the stream at the new limit.

### Live stability and anti-burst

Automated tests:

- `com.streamline.cinema.ui.player.LiveAntiBurstTest`
- `com.streamline.cinema.ui.player.LiveAntiBurstProbeTest`

Manual checks:

1. Play a live 1080p stream on a weak or bursty line.
2. Open the Stream info or Stats panel and watch the forward buffer.
3. Confirm the video ceiling drops when the buffer falls below 10 s at 720p, 1080p and 4K.
4. Confirm recovery waits for 30 s of healthy buffer before it raises the ceiling again.
5. Confirm the ceiling never drops below 400 kbps.
6. Change the buffer tier and repeat. The same anti-burst behavior should apply on every tier.

### Fallbacks

1. Play a stream with no pipe headers. Behavior must match the build before these changes.
2. Play a stream with subtitles. Captions must still load and seek checkpoints must still work.
3. Switch engines and confirm the pipe headers still reach the origin.