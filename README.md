# FocusTube

FocusTube is a personal Android app for watching YouTube with focus: no recommendations feed, no
autoplay and no comments. Each persona (for example "Guitar", "Cooking" or "General") has its own
AI picks for a goal, followed channels, searches, Watch later and History. It is shared as an APK
and not published on the Play Store. Built with Kotlin and Jetpack Compose.

## Setup

Requirements: Android Studio (or JDK 17+ and the Android SDK with platform 37).

**No key ships in the app.** Each user pastes their own YouTube Data API v3 key and (optionally)
OpenAI key in the app: on first open, or in Settings > Keys. The app explains how to get each one.

1. Clone the repository.
2. Optional, for development: a developer YouTube key in `local.properties` in the project root
   (git-ignored, never committed). Only the **debug** build reads it, as a fallback when no key is
   saved in the app; staging and release builds never contain a key.

   ```
   YOUTUBE_API_KEY=your-key-here
   ```

   Removing the YouTube key in the debug app's Settings switches the developer key off, so the
   "no key" screens can be seen. Switch it back on with
   `adb shell am broadcast -n dev.aladins.focustube.debug/dev.aladins.focustube.debug.DebugKeysReceiver --es devkey on`.
3. Turn on the secret check that runs before every commit:

   ```
   git config core.hooksPath .githooks
   ```

4. Build and install on a connected phone:

   ```
   ./gradlew assembleDebug       # build the debug APK
   ./gradlew installDebug        # install it on the connected phone
   ./gradlew testDebugUnitTest   # unit tests
   ./gradlew lintDebug           # Android lint
   ./gradlew spotlessApply       # format the code
   ```

### Release builds

A release APK is signed with a keystore kept outside the repo. Create `keystore.properties` in the
project root (git-ignored, never committed) with four entries: `storeFile` (the keystore's absolute
path), `storePassword`, `keyAlias` and `keyPassword`.

Without it, only release packaging fails, with a message saying so. `./gradlew assembleRelease`
then runs `verifyReleaseHasNoKey`, which fails if the APK contains anything that looks like a key.
Publishing a version: see [RELEASING.md](RELEASING.md). APKs are attached to GitHub Releases, never
committed.

## Docs

- [Requirements](docs/REQUIREMENTS.md)
- [Design](docs/DESIGN.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Milestones](docs/MILESTONES.md)

Fonts: Schibsted Grotesk, Inter and JetBrains Mono, bundled under the SIL Open Font License
(see `app/src/main/assets/licenses`).
