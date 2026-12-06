# FlyTunes

A music player for Android with:

- **Upload your own music** (MP3, M4A, FLAC, WAV, etc.) from your phone's storage
- **Floating window**: a draggable mini-player that stays on top of other apps
- **Background playback** with a notification (play/pause, next, previous)
- **Content filter**: NSFW and 18+ tracks are blocked on upload and never play

## Get the APK without Android Studio

Push this folder to a GitHub repo. The workflow in `.github/workflows/build-apk.yml` builds the APK on GitHub's servers:
Actions tab > **Build APK** > latest run > download **FlyTunes-debug-apk**, unzip it, and copy `app-debug.apk` to your phone.
On the phone, allow installs from your file manager/browser when Android asks, then tap the file to install.

## Build and run

1. Install **Android Studio** (Ladybug or newer).
2. Open the `FlyTunes` folder (File > Open). Let Gradle sync; Android Studio creates the Gradle wrapper automatically.
3. Plug in an Android phone (Android 8.0+ / API 26+) with USB debugging on, or use an emulator, then press **Run**.
4. To make an installable APK: **Build > Build Bundle(s) / APK(s) > Build APK(s)**. The file appears in `app/build/outputs/apk/debug/`.

## Using the floating window

1. Tap **Float window**.
2. Android will open the "Display over other apps" screen for FlyTunes. Turn it on, then go back and tap **Float window** again.
3. Drag the window by the `⠿` handle. Use `⏮ ▶ ⏭` to control playback, `✕` to close it.

## Content filter: what it does and does not do

- It blocks tracks whose **title, artist or file name** contain words such as `nsfw`, `18+`, `xxx`, `porn`, `nude`, `hentai`, `onlyfans`, or `adults only`.
- Audio files do not carry a reliable "explicit" flag, so the filter **cannot listen to the music**. A track with a clean name but adult content inside will still pass. Add or edit words in `app/src/main/java/com/flytunes/app/data/ContentFilter.kt` to tune it.

## Notes

- Uploaded files are referenced by Android's file picker permission. If you delete a file from your phone, it is removed from the list when it fails to play.
- The floating window needs the "Display over other apps" permission. Some phone makers (Xiaomi, Oppo, Samsung battery settings) may stop background services; disable battery optimization for FlyTunes if the window disappears.
- Long-press a track in the list to remove it from FlyTunes (the file itself is not deleted).
