# REDLINE Chess Assistant

An Android chess-training and analysis app with an offline board and the official Stockfish 19 engine.

## Features
- Local chessboard with legal moves, undo, restart, and move history.
- Stockfish 19 analysis with configurable depth, MultiPV, threads, and hash memory.
- Best-move suggestions and candidate principal variations.
- Sample opening and gambit training lines.
- Engine-vs-player practice using the **Engine move** control.
- Separate ARM64 and ARMv7 APK outputs.

## Build APKs with GitHub Actions
Every push to `main` and manual workflow dispatch triggers **Build REDLINE Chess APK**.
Open the repository's **Actions** tab, select the latest successful run, and download the `REDLINE-Chess-Android-APKs` artifact ZIP. Extract it and install the APK matching the phone's CPU architecture. Most modern Android phones use ARM64.

## Local build
Requires JDK 17 and Gradle 8.9:
```bash
gradle --no-daemon :app:assembleDebug
```

The workflow downloads the chess.js browser library and official Stockfish 19 Android ARM binaries at build time. Stockfish is GPLv3; retain its license and corresponding source availability when redistributing this app. See https://github.com/official-stockfish/Stockfish and https://stockfishchess.org/download/.

## Scope
This app is a standalone chess trainer. It does not read, overlay, automate, or make moves in Chess.com games. Engine moves are made only on the app's own practice board.
