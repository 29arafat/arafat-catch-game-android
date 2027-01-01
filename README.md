# Arafat Game Center

A collection of four Android games built with plain Java and Android Canvas — no game engine and no third-party libraries. (The repository and APK keep their original names, `arafat-catch-game-android` / `ArafatCatchGame.apk`, so auto-update keeps working.)

## Version 3.0

- **New name and logo** — the app is now **Arafat Game Center**, with a professional gaming logo: a neon hexagon shield emblem with a gamepad, crown star and lightning wings on a deep-space background (adaptive icon plus vector fallback for older Android versions).
- **Four complete games** on the home screen, all playable, each respecting the selected theme and difficulty, with its own best score:
  - ★ **Catch Stars** — drag the paddle, catch stars and power-ups, dodge cosmic rocks and aliens.
  - 🐍 **Cosmic Snake** — swipe (or tap a side) to steer, eat stars, grow longer; walls and self-collision cost a life.
  - 🚀 **Rocket Rush** — drag the rocket, dodge asteroids, collect stars; speed rises over time.
  - 🧱 **Block Breaker** — drag the paddle, bounce the ball, smash the brick grid; clearing it advances a level.
  - (The card game from the earlier menu has been removed.)
- **Catch Stars power-ups and hazards:**
  - ❤ **Life** — catch it for +1 life (maximum 6).
  - ◆ **Bonus** — paddle much bigger for 12 seconds.
  - ◷ **Slow motion** — falling items slow for 8 seconds, and the time scale now eases smoothly in and out, so speed never jumps when it ends.
  - 🧲 **Magnet** — for 10 seconds stars and facilities curve automatically into the paddle (rocks and aliens are not attracted).
  - ✦ **Pulsar** — catching its pulse explodes every star on screen at once and awards their points.
  - 🛡 **Shield** — collect shield charges in-game; when a cosmic rock or alien gets very close to the paddle, the shield auto-activates for 5 seconds and enemies that touch it explode harmlessly (+points).
  - ☄ **Cosmic rock / 👽 Alien** — much rarer than before (about 1–2% spawn chance plus a long cooldown between them; aliens weave side to side). Hitting the paddle costs a life unless shielded; letting them fall past costs nothing.
- **Settings** with 8 color themes (Midnight, Royal Purple, Ocean, Forest, Sunset, Rose Pink, Crimson Night, Arctic Light) and Easy / Medium / Hard difficulty, applied across every game.
- **Auto-update** — the app checks `version.json` in this repository on launch (toggle in Settings, on by default) and offers to download and install a newer APK from the `latest-apk` release, so updates only need one tap on Install. Settings also has a manual "Check for updates" button showing the current version.

## How to play

- **Catch Stars:** drag left/right. Normal stars 1 point, golden stars 5. Missing a star, or an unshielded rock/alien hit, costs a life.
- **Cosmic Snake:** swipe to steer (tap a side of the board also works). Golden stars are worth 5 and grow you extra.
- **Rocket Rush:** drag the rocket anywhere in the lower screen. Stars 1 point, golden 5, plus a survival point every 2 seconds.
- **Block Breaker:** drag the paddle; tap/release to launch the ball. Bricks are 10 points; tougher top rows appear on later levels.
- Tap to start / play again; the ← button (or system Back) returns to the game menu.

## Project structure

- `MainActivity.java` — home (game list) and settings screens, navigation.
- `GameModule.java` / `ModuleRegistry.java` — plug-in point for games.
- `CatchGame.java` — Catch Stars (logic and Canvas rendering).
- `BaseGameView.java` — shared shell for the other games (loop, HUD, lives, particles, overlays, per-module best score).
- `SnakeGame.java`, `RocketGame.java`, `BlockBreakerGame.java` — the three other games.
- `GameTheme.java` — the 8 color themes.
- `SettingsStore.java` — saved theme, difficulty, auto-update toggle, best scores.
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
