# StreamLine Cinema

StreamLine Cinema is an Android TV app for discovering and playing movies and TV through TMDB, imported catalogs, Stremio addons, IPTV playlists, and live channels. It uses a D-pad-first Compose interface and Media3 playback.

## Requirements

- Android 6.0+; the default APK targets 32-bit ARM TV boxes (`armeabi-v7a`)
- JDK 17+
- Android SDK platform 37
- A TMDB v3 API key, TMDB v4 bearer token, or the optional Express proxy

## Build

```bash
./gradlew assembleDebug
./gradlew assembleRelease
```

Output:

- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`

`assembleRelease` also creates a dated, versioned APK in the repository root and signs it with the committed debug key. For emulator builds, use:

```bash
./gradlew assembleRelease -PallAbis=true
```

Install with:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.streamline.cinema/.MainActivity
```

## First Run

1. Open **Settings → Access**.
2. Enter a TMDB API key, bearer token, or proxy URL.
3. Test the connection.
4. Import a catalog or register Stremio addons.
5. Search for content in Playroom or add direct-media sources to an imported catalog.

The app only plays URLs supplied by the user through imports or addons. It does not provide built-in streaming sources.

## Features

- Home, Movies, TV Shows, Live, Favorites, Settings, and a search-first Playroom
- TMDB discovery and enrichment with direct or proxied API access
- M3U/M3U8/XSPF IPTV playlists and XMLTV EPG
- Stremio addon catalogs, streams, subtitles, and live channels
- Media3 playback plus optional VLC, MPV, and external-player handoff
- HLS, DASH, SmoothStreaming, MP4/MKV, subtitles, resume, next episode, and source failover
- Profile-specific libraries and watch history
- PIN-protected adult access and a separate Kids library
- App-sync schedules and settings backup/restore
- In-app updates from GitHub Releases

## Express Proxy

The Express server is optional and keeps a TMDB key off the TV device:

```bash
cd server
npm install
TMDB_API_KEY=your_key_here npm start
```

Configure `http://<server-ip>:8787` in **Settings → Access → Express proxy base URL**.

Key server routes include:

- `/api/health` — proxy status
- `/api/tmdb` — generic TMDB requests
- `/api/tmdb-search` — normalized search results
- `/api/tmdb-presets` — discovery presets
- `/api/mdblist/parse` — MDBList parsing
- `/api/proxy` — generic JSON/HTML retrieval

`api/p.js` is an independent serverless stream proxy for HLS/DASH HTTP-on-HTTPS and header-gated media. Deploy it under `api/` on a Node 18+ platform.

## Project Layout

```text
app/src/main/java/com/streamline/cinema/  Android app, Compose UI, player, data stores
server/                                  Optional Express catalog proxy
api/p.js                                 Optional serverless stream proxy
docs/                                    Integration and feature documentation
store/                                   Store graphics and release assets
signing/                                 Release/debug signing assets
```

## Troubleshooting

- **No streams:** import a catalog with direct media URLs or register a source-enabled Stremio addon.
- **No subtitles:** register an addon that provides `/subtitles` and ensure the title has resolvable IDs.
- **Live tab is empty:** enable a live Stremio addon in Settings, then refresh.
- **IPTV does not load:** verify the M3U/M3U8/XSPF playlist and separate XMLTV guide URLs.
- **Kids profile is empty:** parent-approved titles and channels are the Kids library. The default PIN is `1234` until changed.
- **Update cannot install:** the existing app and APK must use the same certificate. Use a release from this repository.
- **HTTP media blocked:** HTTPS is preferred; this app permits cleartext traffic for compatible sources.

## Toolchain

- Android Gradle Plugin 9.4.1
- Kotlin 2.2.10
- Gradle 9.6.0
- Compose/Material3
- Media3 1.11.1
- OkHttp 4.12.0
- Coil 2.7.0
- Express 4 / Node.js 18+

Use only content and services that you are authorized to access. The project owner is not responsible for third-party sources or streams.