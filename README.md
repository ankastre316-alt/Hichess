# REDLINE Chess 1.2.0

An Android chess-training and analysis app with an offline board and the official Stockfish 19 engine.

## Features
- Local chessboard with legal moves, undo, restart, and move history.
- Stockfish 19 analysis with configurable depth, MultiPV, threads, and hash memory.
- Best-move suggestions and candidate principal variations.
- Sample opening and gambit training lines.
- Engine-vs-player practice using the **Engine move** control.
- Best-move arrow on the local training board.
- Physical keyboard shortcuts: A (analyze), N (new game), U (undo), E (engine move), Esc (stop), 1/2/3 (tabs).
- Separate ARM64 and ARMv7 APK outputs.

## Privacy and permissions
- No Accessibility Service.
- No display-over-other-apps permission.
- No app-usage tracking or Chess.com screen reading.
- The engine analyzes only positions entered on REDLINE's own board.
- WebView content access is disabled; local file access is limited to bundled app assets.

## Build APKs with GitHub Actions
Every push to `main` and manual workflow dispatch triggers the Android build. Open the repository's **Actions** tab, select the latest successful run, and download the `REDLINE-Chess-v1.2.0-Android-APKs` artifact ZIP. Extract it and install the APK matching the phone's CPU architecture. Most modern Android phones use ARM64.

The workflow produces **debug APKs** for development/testing. They are not Google Play-certified or Play Protect-whitelisted, and the build does not guarantee that Android will allow installation.

## Local build
Requires JDK 17 and Gradle 8.9:
```bash
gradle --no-daemon :app:assembleDebug
```

The workflow downloads the chess.js browser library and official Stockfish 19 Android ARM binaries at build time. Stockfish is GPLv3; retain its license and corresponding source availability when redistributing this app. See https://github.com/official-stockfish/Stockfish and https://stockfishchess.org/download/.

## Scope
REDLINE is a standalone chess trainer. It does not read, overlay, automate, or make moves in Chess.com games.
