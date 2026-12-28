# Seal for Windows (unofficial)

An unofficial Windows port of [Seal](https://github.com/JunkFood02/Seal) 1.13.1, the Android video and audio downloader by JunkFood02. It is not made or supported by the Seal developers, so please don't report its problems to them.

It is a native Windows app. No Android emulator is needed.

## Features

- Video and audio downloads through yt-dlp, with format selection, playlists, subtitles, thumbnails and SponsorBlock
- Custom yt-dlp command templates with live logs
- A wide desktop layout, and a portrait phone layout based on the Android app's screens
- GUI scale from 80% to 200%, dark theme and color palettes
- Separate download folders for video, audio and custom commands

yt-dlp, Deno and FFmpeg are included.

## Install

1. Download `Seal-Windows-1.13.1-unofficial-x64.zip` from Releases and unzip it.
2. Open `Seal.exe` in the `Seal` folder. Keep the folder together.

It needs 64-bit Windows 10 or 11. The app is not signed, so Windows SmartScreen may show a warning.

## Known limits

- No in-app sign-in and no translations. For videos that need an account, use a `cookies.txt` file.
- YouTube may answer "Sign in to confirm you're not a bot", often when a VPN is on.
- Only tested on one Windows 11 PC so far. Proxy, cookies and SponsorBlock have not been tested.

Please download only what you have the right to download.

## Build

- `gradle portable` with JDK 21 writes the app to `../Seal/Seal.exe`.
- `gradle test` runs the tests. Set `SEAL_LIVE=1` to include real downloads, and `SEAL_WINDOW=1` to include the window test.
- The tools are too large for the source tree. First put `yt-dlp.exe`, `deno.exe`, `ffmpeg.exe` and `ffprobe.exe` in `bundled/windows`. This release uses yt-dlp 2026.12.12, Deno 2.9.10 and the [Gyan FFmpeg essentials build 9.1](https://github.com/GyanD/codexffmpeg/releases/tag/9.1).
- Settings and history are stored in `%APPDATA%\Seal`. Set `SEAL_DATA_DIR` to use another folder.

## License

GPL-3.0, like the original. See `LICENSE`. This port was modified from Seal 1.13.1 in December 2026: the interface was adapted for desktop, and the Android-only parts were rewritten for Windows. It was made with help from an AI assistant (Claude).

The bundled tools keep their own licenses. See `THIRD-PARTY.txt`.
