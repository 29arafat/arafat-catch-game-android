# Arafat Catch Game

A simple Android game collection built with plain Java and Android Canvas — no game engine and no third-party libraries.

## Version 2.0

- **New app icon** — adaptive icon (golden star, teal paddle, sparkles and a heart on deep purple) with a vector fallback for older Android versions.
- **Game module menu** — the home screen lists game modules. Catch Stars is playable now; Cosmic Snake, Memory Match, Rocket Rush and Block Breaker are listed as coming soon. New games plug in through the `GameModule` interface and `ModuleRegistry`.
- **Settings** with 8 color themes (Midnight, Royal Purple, Ocean, Forest, Sunset, Rose Pink, Crimson Night, Arctic Light) and Easy / Medium / Hard difficulty.
- **Higher paddle** — the paddle now sits higher on the screen, giving more room below it.
- **Falling power-ups and hazards:**
  - ❤ **Life** — catch it for +1 life (maximum 6).
  - ◆ **Bonus** — catch it to make the paddle much bigger for 12 seconds.
  - ◷ **Slow motion** — catch it to slow falling items for 8 seconds.
  - ☄ **Cosmic rock** — if it hits the paddle you lose a life; let it fall past and nothing happens.
- **Auto-update** — the app checks `version.json` in this repository on launch (toggle in Settings, on by default) and offers to download and install a newer APK from the `latest-apk` release, so updates only need one tap on Install. Settings also has a manual "Check for updates" button showing the current version. Note: the update check reads the file over the public raw GitHub URL, so it works once the repository is public (or the file is otherwise reachable); while the repository is private the check fails gracefully with an explanation.

## How to play Catch Stars

- Drag your finger left or right to move the paddle.
- Catch the falling stars to score points. Golden stars are worth 5 points; normal stars 1 point.
- Catch lives, bonuses and slow-motion clocks when they fall; dodge the cosmic rocks.
- You lose a life when a star falls past the paddle, or when a rock hits it.
- Difficulty changes fall speed, spawn rate, starting lives and how often rocks fall: Easy is slower with 5 lives and few rocks; Hard is faster with more spawns and more rocks.
- Stars fall faster as your score grows. Tap to play again after game over; the ← button (or system Back) returns to the module menu.

## Project structure

- `MainActivity.java` — home (module list) and settings screens, navigation.
- `GameModule.java` / `ModuleRegistry.java` — plug-in point for future games.
- `CatchGame.java` — the Catch Stars game (logic and Canvas rendering).
- `GameTheme.java` — the 8 color themes.
- `SettingsStore.java` — saved theme, difficulty, auto-update toggle, best score.
- `UpdateManager.java` — version check, APK download (DownloadManager) and install intent.
- `version.json` — latest version advertised to installed apps; bump it together with `versionCode`/`versionName` in `app/build.gradle` for each release.

## Build

Every push to `main` runs the **Build Android APK** GitHub Actions workflow, which:

1. Builds a debug APK with Gradle.
2. Uploads it as the `ArafatCatchGame-debug-apk` workflow artifact.
3. Publishes it as `ArafatCatchGame.apk` in the `latest-apk` release.

Download `ArafatCatchGame.apk` from the latest release and install it on an Android phone to test.

## Tech

- Java 17, Android SDK 34, minimum Android 7.0 (API 24)
- Android Gradle Plugin 8.5.2, Gradle 8.9 (provided by GitHub Actions)
- No third-party dependencies
