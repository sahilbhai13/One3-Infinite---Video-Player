# One3 Infinite - Video Player
Developer: **One3 Infinite Studio**

Android video and audio player (Kotlin, Media3/ExoPlayer + FFmpeg decoders) with an AMOLED black + Luxe Gold glass UI (theme inspired by Sahil Studio Player).

## Features
Library (videos, folders, audio), swipe seek, brightness and volume gestures, double-tap seek, pinch zoom, aspect modes, subtitles (SRT/ASS/VTT) and track selection, equalizer, reverb, bass boost, surround widening, picture controls, speed, sleep timer, lock, PiP, resume playback, network stream URL.

## Version
Edit `version.properties` (major/minor). The patch number increases automatically on every push to `main`.

## Build
Push to `main`. Open **Actions > Build APK** and download the APK from Artifacts.

## License
This app uses NextLib (FFmpeg for Media3), licensed GPL-3.0. Therefore this project must be distributed under GPL-3.0 with source code public. Add a `LICENSE` file with the GPL-3.0 text (GitHub: Add file > Create new file > name it LICENSE > Choose a license template).

Dolby Atmos / DTS output depends on device and HDMI/headphone support.

## Crash report
If the app ever crashes, the next launch shows the error text so it can be reported and fixed.

## VLC engine
The optional "VLC engine" playback mode uses LibVLC (LGPL-2.1, org.videolan.android:libvlc-all). Keep its license notice when you distribute the app. The APK is built for arm64-v8a only.
