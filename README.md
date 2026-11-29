# Carter Chess Assist (Android)

A small Android WebView wrapper around a responsive chess study board. Includes legal move validation via chess.js, move list, undo/reset/flip, FEN import/export, PGN export, theme colors, and a small gambit/opening study library.

## Build an APK without a computer (GitHub Actions)

1. On your Android phone, sign in to GitHub and create a new **public or private** repository.
2. Upload the contents of this folder to the repository (not the outer ZIP folder).
3. Open the repository's **Actions** tab and allow workflows if prompted.
4. Open **Build Android APK** and tap **Run workflow** (or push to `main`).
5. When the workflow finishes, open its run, scroll to **Artifacts**, and download `CarterChessAssist-debug-apk`.
6. Extract the downloaded artifact ZIP and install `app-debug.apk`. Android may ask you to allow installation from your browser or file manager.

## Build locally

Requires JDK 17, Android SDK platform 35, Build Tools 35.0.0, and Gradle 8.9:

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Performance and limitations

- The native shell is intentionally minimal; WebView hardware acceleration is enabled and no background service is used.
- The chess.js rules library is loaded from jsDelivr at first launch, so an internet connection is currently required. To make the app fully offline, vendor a reviewed chess.js 1.4.0 distribution into `app/src/main/assets/` and change the script tag to a local file.
- This is a study/analysis board. It does not integrate with Chess.com live games, read screen contents, automate moves, or provide hidden assistance during rated games. It is not a Chess.com plugin.
- The sample Evans Gambit FEN entry is intentionally omitted from one-click loading because the source line is best reached by playing its moves on the legal board; all other listed lines can be studied from the board as described.
