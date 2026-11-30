# Patch design notes — YouTube Music 9.30.53

Workspace: `C:\Users\funky\AppDev\morphe-music`.
Stock APK: `apks/ytm.apk` (`com.google.android.apps.youtube.music` 9.30.53, build 93053240,
SHA-256 `1FE8D535AE445265C7250ED76A24C340E1DC89F2AB5D265F755800FE23AD334E`).
Decompiled source: `../decoded/sources` (jadx 1.5.7).

## 1. Shuffle on large playlists — implemented

**Patch:** `Full playlist shuffle` (`patches/src/main/kotlin/app/funkyotc/patches/music/shuffle/FullPlaylistShufflePatch.kt`).

**Root cause:** `nyv` (`MusicPlaybackQueue`) has two shuffle paths. `requestServerShuffle(boolean)`
(smali method `C(Z)V`) asks YouTube's `WATCH_NEXT_TYPE_MUSIC_SHUFFLE` endpoint to shuffle the
whole playlist. The other path shuffles only the queue items currently loaded in memory with
`SecureRandom`. The community reports that on 300+ song playlists the loaded window is ~20–50
songs, so shuffle repeats the same small set. Morphe upstream has no fix for this
(issues #1730, #2999 closed as not planned).

**Change:** inject `const/4 p1, 0x0` at method entry, forcing `useClientShuffle = false` so the
server path is used. If no watch endpoint is available the app still falls back to client shuffle.

**Validation:** `.\scripts\patch.ps1 -Apk .\apks\ytm.apk -Validate` succeeds; the fingerprint
matches exactly one method under `--validate`, and the signed APK verifies with apksigner.

**Still to verify on a device:** start a 300+ song playlist with shuffle on and confirm songs
come from the whole playlist; watch for the "server shuffle failed → fall back to client"
log (`nyt.onFailure`). Related known bug: "Remember shuffle state" can re-shuffle on every
new track (Morphe #2857/#4438/#4689); if that still occurs, disable that upstream patch when
testing.

## 2. Cast playback stopping after 1–2 hours — investigation

User's build has essentially all 2.4.0 patches enabled, notably **GmsCore support**, **Spoof
video streams**, **Crossfade**, **Sonos Cast**, **Remember shuffle state**, and
**Remove background playback restrictions**. Symptom: music stops silently while casting to
Google Home; app state afterwards not confirmed.

The user confirmed this also happens on stock YouTube Music, and that only **GmsCore support**
is enabled (Spoof video streams, Crossfade and Sonos Cast are present but switched off). The app
is still running when playback stops. That rules out the patch-related suspects and points to
the stock queue window: `nyv.u(int)` asks the server for more Up Next songs only when fewer than
10 remain. A cast session can therefore run out of loaded songs after roughly 1–2 hours and
simply stop.

**Patch implemented:** `Long cast playback`
(`patches/src/main/kotlin/app/funkyotc/patches/music/cast/LongCastPlaybackPatch.kt`) changes that
threshold from 10 to 60, so continuation is requested while there is still a large buffer.
`nza` still prevents more than one request being in flight at a time.

**Validation:** `--validate` patch run applies all three patches; the new fingerprint matches
only `MusicPlaybackQueue.u(int)` in the same class as the shuffle fingerprint.

**Still to verify on a device:** a full overnight cast. If it still stops, capture logcat with
`scripts/capture-cast-log.ps1` and inspect `PlaybackQueueContReq` errors. A stronger variant
would also force the `Z()` config flag false and hold a partial wake lock / Wi-Fi lock while a
remote route is selected (modeled on upstream `SonosCastManager`), but that is a larger change
and should only be done if the threshold change is insufficient.

Earlier patch-related suspects, kept for reference if the configuration changes:
- **Spoof video streams + Cast** — upstream PR #3899 / issue #3632.
- **Crossfade ↔ Cast session** — upstream issue #1549.
- **microG binder leak** — old microG can get the app killed after ~15–30 min (#4602/#5209).

## 3. Shuffle-play button next to the playlist play button — implemented

**Patch:** `Shuffle play button` (`patches/src/main/kotlin/app/funkyotc/patches/music/shuffleplaybutton/`).

**Implementation:**
- `HeaderConstructorFingerprint` matches the base detail-page header constructor via
  `resourceLiteral(ID, "top_level_menu_buttons_anchor")` and injects a call to
  `ShufflePlayButton.onHeaderCreated(p3)`.
- `BrowseIdFingerprint` matches `EntitiesFragmentPresenter.e(bqlf, Map, jmx)` by its browse
  strings and captures the `VL...` id with `registersUsed`.
- The extension adds a `TouchImageView` (shuffle icon) to the right of the play/menu anchors,
  only when the current browse id is a playlist and the toggle is on. Clicking it opens
  `https://music.youtube.com/watch?list=<id>&shuffle=1`, the same URL the app itself uses.
- The toggle is added to Settings → Playback as a plain `SwitchPreference` with key
  `funky_shuffle_play_button`, and read from the default SharedPreferences file.

**Validation:** `--validate` patch run succeeds; both fingerprints match uniquely; the patched
APK contains the new strings, preference resource and extension dex entry.

**Still to verify on a device:** button placement beside Play, the toggle appearing and
persisting, and that the URL actually starts full-playlist shuffle on the playlist page.

Background: the playlist detail header is `res/layout/detail_page_header.xml` inflated into
`editable_playlist_header.xml`. The play button is *server-driven*: `qnb.f(RecyclerView, bxhr, ...)`
fills `R.id.top_level_menu_buttons_anchor` from `bxhr.d`; `qvo.gU` calls `qnl.m/f` to bind it.
There is no static play button view to clone, so the button is added at runtime.

## Notes

- The template bundle has no settings library, so the toggle is a plain `SwitchPreference`
  stored in the default SharedPreferences file rather than a Morphe shared setting.
- Patches must be built with `.\gradlew.bat buildAndroid` inside `ytmusic-patches`.
- Morphe Desktop CLI must run on JDK 21 (`tools/jdk21`); JDK 24 breaks BouncyCastle signing.
