# Arafat Catch Game

A simple Android game built with plain Java and Android Canvas — no game engine and no third-party libraries.

## How to play

- Drag your finger left or right to move the paddle.
- Catch the falling stars to score points.
- Golden stars are worth 5 points; normal stars are worth 1 point.
- You lose a life when a star falls past the paddle.
- The game ends after 3 misses. Tap the screen to play again.
- Stars fall faster as your score grows.

## Build

Every push to `main` runs the **Build Android APK** GitHub Actions workflow, which:

1. Builds a debug APK with Gradle.
2. Uploads it as the `ArafatCatchGame-debug-apk` workflow artifact.
3. Publishes it as `ArafatCatchGame.apk` in the `latest-apk` release.

Download `ArafatCatchGame.apk` from the latest release and install it on an Android phone to test.

## Tech

- Java 17, Android SDK 34, minimum Android 7.0 (API 24)
- Android Gradle Plugin 8.5.2, Gradle 8.9 (provided by GitHub Actions)
