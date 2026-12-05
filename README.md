<div align="center">

# FocusTube

**YouTube for learning, without the rabbit hole.**

[![Download the latest release](https://img.shields.io/github/v/release/Aladin-03/focustube?label=Download%20APK&color=1E6B58)](https://github.com/Aladin-03/focustube/releases/latest)
&nbsp;Android 8.0 or newer

<img src="docs/screenshots/picks.png" alt="FocusTube's For you screen: today's picks for the goal 'Learn fingerstyle guitar. Beginner.', each with a level and a reason" width="300">

</div>

## The problem

You open YouTube to learn one thing. Twenty minutes later you're three videos deep into
something else. The home feed, autoplay, the endless Shorts swipe and the comments are all built
to keep you watching, not to help you learn what you came for.

## What FocusTube does

FocusTube starts from what you want to learn, not from what keeps you scrolling.

- **Personas with goals.** Make one for each interest, for example "Guitar: Learn fingerstyle
  guitar. Beginner." Each persona keeps its own picks, channels, searches, Watch later and History.
- **AI picks with a reason.** Every pick says why it fits your goal and how hard it is
  (Beginner, Intermediate, Advanced). Thumbs up or down to steer the next picks.
- **Learning roadmaps.** Turn a topic into stages, from first steps to harder material, with a few
  good videos for each stage. Tick stages off as you go.
- **A Channels feed of only the channels you follow.** New uploads from them and nothing else,
  sorted by how well they fit your goal.
- **AI search and Classic search.** AI search ranks results for your goal and explains each one.
  Classic search works like a normal search.
- **Watch later and History,** separate for each persona.

What's **not** there: no home feed of recommendations, no autoplay ("That's it. Nothing plays
next."), no comments, and no Shorts swipe feed. A Short only shows up when it fits, marked as
"Short", and plays on its own.

## Who it's for

- **Learners** working through an instrument, a language, coding, cooking or anything else
  YouTube teaches well.
- **Parents** who want a calmer YouTube for their kids: a persona per child, only the channels
  you choose, nothing that plays next.
- **Anyone** who wants intent over algorithm.

## Screenshots

<p align="center">
  <img src="docs/screenshots/roadmap.png" alt="A roadmap stage, Beginner, with videos and a reason for each" width="200">
  <img src="docs/screenshots/aisearch.png" alt="AI search for 'travis picking for beginners' with a level and a reason for each result" width="200">
  <img src="docs/screenshots/channels.png" alt="The Channels feed: new uploads from followed channels, best for your goal first" width="200">
</p>
<p align="center">
  <img src="docs/screenshots/player.png" alt="The player, ending with 'That's it. Nothing plays next.'" width="200">
  <img src="docs/screenshots/keys-welcome.png" alt="The keys welcome screen: 'Two keys, your own'" width="200">
  <img src="docs/screenshots/channels-dark.png" alt="The Channels feed in dark theme" width="200">
</p>

## Privacy and cost

- **No account, no sign-in.** There is no FocusTube server. Your personas, picks, channels,
  Watch later and History are stored only on your phone.
- **Your own keys.** FocusTube talks directly to YouTube and OpenAI with keys you create yourself.
  They're stored encrypted on your phone and only used to make those requests. Your goal and
  searches are sent to OpenAI to choose and explain videos, and videos play in YouTube's own
  player.
- **Cost.** The YouTube key is free (YouTube gives each key a daily allowance, which FocusTube
  keeps track of for you). The OpenAI key is optional: it unlocks AI picks, roadmaps and AI search,
  and costs well under a cent per refresh. Without it, Channels, Classic search and the Library
  still work.

## Install

1. On your Android phone (8.0 or newer), open the
   [latest release](https://github.com/Aladin-03/focustube/releases/latest) and download
   `FocusTube-x.y.z.apk`.
2. Open the file. When Android asks, allow your browser to install apps.
3. On first open, add your keys. Tap **How to get it** next to each key for a step-by-step guide.
4. Create a persona with a goal and tap **Find picks**.

Updates install over the old version and keep all your data.

## For developers

Kotlin, Jetpack Compose, Room, Hilt, the YouTube Data API v3 and the OpenAI API. One Android app,
no backend.

**No key is in the repo or in the app.** Users paste their own keys. For development, an optional
YouTube key in `local.properties` (git-ignored) is used by the debug build only; release builds
are checked for keys before they're published.

```
git config core.hooksPath .githooks   # secret check before every commit
./gradlew assembleDebug               # build (app id dev.aladins.focustube.debug)
./gradlew installDebug                # install on a connected phone
./gradlew testDebugUnitTest lintDebug # unit tests and lint
./gradlew spotlessApply               # format
```

Requirements: Android Studio, or JDK 17+ and the Android SDK with platform 37. Optional dev key in
`local.properties`:

```
YOUTUBE_API_KEY=your-key-here
```

Removing the YouTube key in the debug app's Settings switches the dev key off, so the "no key"
screens can be seen; turn it back on with
`adb shell am broadcast -n dev.aladins.focustube.debug/dev.aladins.focustube.debug.DebugKeysReceiver --es devkey on`.

Releases are signed with a keystore kept outside the repo (`keystore.properties`, git-ignored)
and published as GitHub Releases; see [RELEASING.md](RELEASING.md). More:
[requirements](docs/REQUIREMENTS.md), [design](docs/DESIGN.md),
[architecture](docs/ARCHITECTURE.md), [milestones](docs/MILESTONES.md).

Fonts: Schibsted Grotesk, Inter and JetBrains Mono, under the SIL Open Font License (see
`app/src/main/assets/licenses`).
