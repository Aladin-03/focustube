# FocusTube architecture

## Principles

1. **One place for everything.** Every kind of code has exactly one home (table below). Before
   writing anything, check whether it already exists there.
2. **Layers only call downward:** UI -> ViewModel -> Repository -> Data source.
   A screen never touches Retrofit, Room or DataStore.
3. **Cache first.** Repositories return what is saved on the phone. They call YouTube or OpenAI
   only when nothing is saved or the user taps Refresh.
4. **Features don't import each other.** Shared things move down into `core`, `domain` or `data`.
   Features talk only through navigation routes.
5. **Pure logic is testable.** Rules like "watched", the picks filter, the new-voice quota per page, the
   Pacific-day quota reset live in plain Kotlin classes in `domain`, with unit tests.

## Folder structure

Single Gradle app module for v1, with strict packages. Base package `dev.aladins.focustube`.

This is the target structure. A package is created when the first file that belongs in it is
written; there are no empty or placeholder packages.

```
app/src/main/java/dev/aladins/focustube/
├── FocusTubeApp.kt              # @HiltAndroidApp Application; WorkManager setup
├── MainActivity.kt              # Single activity: splash until AppViewModel knows the start, then AppScaffold
│
├── navigation/                  # How screens connect
│   ├── AppScaffold.kt           # App shell: top bar, bottom bar / rail, centred content, NavHost
│   ├── AppNavHost.kt            # NavHost with every route; navigateToTab(), resetToTab()
│   ├── AppViewModel.kt          # Loading / NeedsWelcome / Ready(current persona)
│   ├── Route.kt                 # Type-safe routes: sealed interface Route { Picks, Settings... }
│   └── TopLevelDestination.kt   # The 4 tabs (icon, label, route); Persona.startTab()
│
├── core/                        # Shared, feature-agnostic building blocks
│   ├── designsystem/
│   │   ├── theme/               # Color.kt, Type.kt, Shape.kt, FocusTubeSpacing.kt, Theme.kt,
│   │   │                        #   FocusTubeColors.kt, FocusTubeTypography.kt
│   │   ├── components/          # FtTopBar, FtBottomBar, PickCard, VideoRow, LevelMeter, Tag, ConfirmDialog...
│   │   └── icons/               # FocusTubeIcons (one object listing every icon)
│   ├── common/
│   │   ├── result/              # AppResult / AppError (QuotaExceeded, NoOpenAiKey, NoYouTubeKey, Network...)
│   │   ├── time/                # PacificDay helper, "3 h ago" formatter (the clock is kotlin.time.Clock)
│   │   ├── format/              # Duration, view count ("84K"), subscriber formatters
│   │   ├── dispatchers/         # Injected coroutine dispatchers
│   │   └── network/             # NetworkMonitor: Flow<Boolean> of "online now" (7.1; clears network errors)
│   └── ui/                      # UI shared by 2+ features that isn't a design-system component:
│                                #   PersonaFormFields (Welcome + Create/edit), UiState helpers,
│                                #   LanguageSheet (v1.1: For you + AI search)
│
├── domain/                      # Business rules: plain Kotlin, no Android imports
│   ├── model/                   # Persona, Channel, Video, Pick, PickBatch, Level, Region...
│   ├── repository/              # Repository INTERFACES (PersonaRepository, VideoRepository...)
│   └── usecase/                 # One job each: RefreshPicksUseCase, MarkWatchedUseCase,
│                                #   FilterCandidatesUseCase, ApplyNewVoiceQuotaUseCase...
│
├── data/                        # Where data comes from
│   ├── repository/              # Repository IMPLEMENTATIONS (cache-first logic lives here)
│   ├── local/
│   │   ├── database/            # FocusTubeDatabase, migrations/ (written Migration objects)
│   │   ├── dao/                 # One DAO per table group
│   │   └── entity/              # Room entities
│   ├── remote/
│   │   ├── youtube/             # YouTubeApi (Retrofit), dto/, YouTubeDataSource, YouTubeKeyInterceptor
│   │   ├── openai/              # OpenAiApi (Retrofit), dto/, OpenAiDataSource, prompts/
│   │   ├── captions/            # CaptionReader, CaptionClient, dto/ (v1.1: reads caption tracks, no key, no units)
│   │   └── quota/               # QuotaTracker + QuotaInterceptor (counts YouTube units)
│   ├── settings/                # AppPreferences (plain DataStore: current persona, default
│   │                            #   regions, collapsed feed sections); SettingsStore /
│   │                            #   TinkSettingsStore (encrypted DataStore): OpenAI key
│   └── mapper/                  # Entity <-> domain, DTO <-> domain. Each mapping written once.
│
├── di/                          # Hilt modules only, each added with the first thing it provides
│   ├── DatabaseModule.kt
│   ├── NetworkModule.kt
│   ├── PersonaWorkModule.kt     # Binds each per-persona job as PersonaWork (@IntoSet, Milestone 8)
│   ├── ConnectivityModule.kt    # Binds NetworkMonitor (7.1); separate so on-device tests can replace NetworkModule
│   ├── RepositoryModule.kt      # Binds interfaces to implementations
│   ├── SettingsModule.kt        # DataStore(s)
│   ├── SecureSettingsModule.kt  # The encrypted DataStore and SettingsStore
│   ├── OpenAiModule.kt          # OpenAI's own OkHttp client (60 s read timeout) and OpenAiApi
│   ├── CaptionsModule.kt        # The caption reader's own OkHttp client (no key, no quota; v1.1)
│   ├── TimeModule.kt            # kotlin.time.Clock and ZoneId (tests use fixed ones)
│   ├── CoroutinesModule.kt      # @ApplicationScope: writes that must finish after a screen closes
│   └── DispatchersModule.kt
│
├── work/                        # Background jobs
│   └── DailyUploadsWorker.kt    # Once a day: new uploads of active personas' channels, refresh kept
│                                #   videos, then score new uploads for personas with a goal
│
└── feature/                     # One package per area of the app
    ├── onboarding/              # 01 Welcome, 22 Keys welcome, 23 Key guides (M9)
    ├── personas/                # 02 Personas, 03 Edit, 04 Archived
    ├── picks/                   # 05, 06, 07 (For you), 19; roadmap/ sub-package: 20, 21 (6.1)
    ├── channels/                # 08 Channels (Feed / Channels tabs), 09 Add channel, 10 Channel page
    ├── search/                  # 11 AI search, 12 Classic search, 13 Region sheet
    ├── player/                  # 14, 15; summary/ sub-package: 25 Summary sheet (v1.1)
    ├── library/                 # 16
    └── settings/                # 17
```

Route naming: navigation destinations are `Route.X` objects in `navigation/Route.kt`
(`Route.Picks`, `Route.Player(videoId)`). The `XRoute` composables below are the per-screen entry
points. The two never share a name.

Layout tokens: `FocusTubeSpacing.screenHorizontal` (16 dp) is every screen's side padding, and
`FocusTubeSpacing.contentMaxWidth` (600 dp) caps content width on tablets, where it is centred
next to the navigation rail. The rail replaces the bottom bar from medium width (600 dp) up.

Inside each feature package:

```
feature/picks/
├── PicksScreen.kt          # Stateless composable: takes UiState + callbacks
├── PicksRoute.kt           # Gets the ViewModel, collects state, calls PicksScreen
├── PicksViewModel.kt       # Holds state, calls use cases / repositories (added once the screen has state)
├── PicksUiState.kt         # Data class (or sealed interface) for everything the screen shows
└── components/             # Composables used ONLY by this feature.
                            # Used by a second feature? Move it to core/designsystem/components.
```

Tests mirror the same packages under `app/src/test/` (unit) and `app/src/androidTest/` (UI, Room).
Unit-test fakes live in `app/src/test/.../testing/`. Fakes needed by both unit and on-device
tests (e.g. `FakeYouTubeApi`) live once in `app/src/sharedTest/java/.../testing/`. Instrumented
tests run with `HiltTestRunner`; `androidTest/.../di/` swaps in an in-memory database, a fresh
DataStore and the fake YouTube API, so UI tests never spend real units. Composables that need Hilt
ViewModels are tested inside `HiltTestActivity` (debug build only). `KeepInFrontListener` opens the
blank `KeepInFrontActivity` (debug build only) before every test unless it is open: Aladin's phone
(Transsion's Usf_Hiber) freezes an app a few seconds after its last screen closes, which froze the
database and key-store tests part-way.

Debug-only code lives in `app/src/debug/`: the key-redacting HTTP logger, `HiltTestActivity`, and
`DebugQuotaReceiver`, which simulates the daily limit from adb (only callers with the DUMP
permission, i.e. the adb shell):
`adb shell am broadcast -n dev.aladins.focustube.debug/dev.aladins.focustube.debug.DebugQuotaReceiver --es state exhausted`
(or `--es state reset [--el units N]`). `DebugWorkReceiver` runs the daily uploads check now:
`adb shell am broadcast -n dev.aladins.focustube.debug/dev.aladins.focustube.debug.DebugWorkReceiver --es work uploads [--ez force true]`.
The real scheduled job shows in `adb shell dumpsys jobscheduler | grep focustube` (namespace
`androidx.work.systemjobscheduler`, with its NET and BATNOTLOW constraints and next run time).
Forcing it (`adb shell cmd jobscheduler run -f -n androidx.work.systemjobscheduler
dev.aladins.focustube <jobId>`) starts the job, but WorkManager won't run a periodic worker before
its period is due, so use `DebugWorkReceiver` to run the check now.

### Navigation and the current persona

- On first open (no persona exists and `keys_intro_seen` not set) the NavHost starts on
  `Route.KeysWelcome` (22); closing it sets the flag. An install that already has personas never
  sees 22 (the flag is set). Then it starts on `Route.Welcome` when there is no active persona, otherwise on the current
  persona's start tab (`Persona.startTab()`: Picks with a goal, Channels without).
- The current persona's start tab is the root of the back stack. Back from another tab returns
  there, then leaves the app.
- Screens never navigate on a persona change. They only change data (create, switch, archive);
  `AppScaffold` sees the current persona's id change and clears the back stack to the new
  persona's start tab.
- Full-screen routes (KeysWelcome, KeyGuide(key), Welcome, Personas, CreatePersona,
  EditPersona(personaId), ArchivedPersonas, Settings) hide the tabs and draw their own top bar.

### Where does it go?

| I'm writing... | It goes in |
| --- | --- |
| A colour, font, size, shape, spacing | `core/designsystem/theme` |
| A composable used by 2+ features | `core/designsystem/components` |
| A composable used by one feature | `feature/<name>/components` |
| A formatter ("84K views", "11:04", "3 h ago") | `core/common/format` or `core/common/time` |
| A business rule (watched, filter, new voice) | `domain/usecase` |
| A data class the app reasons about | `domain/model` |
| Saving or loading from the phone | `data/local` (entity + dao) behind a repository |
| A YouTube or OpenAI call | `data/remote/<service>` behind a repository |
| Cache-or-fetch decisions | `data/repository` |
| Converting between layers | `data/mapper` |
| Wiring with Hilt | `di` |
| A background job | `work` |

### Coming from Flutter

| Flutter habit | FocusTube equivalent |
| --- | --- |
| `widgets/` or `components/` | `core/designsystem/components` |
| Provider / Riverpod notifier | ViewModel exposing `StateFlow` |
| Service (API client) | `data/remote/.../DataSource` |
| Repository | `domain/repository` (interface) + `data/repository` (implementation) |
| get_it / provider DI | Hilt modules in `di/` |
| Models | `domain/model` (app), `entity` (database), `dto` (network) |

## Libraries

Versions in `gradle/libs.versions.toml` (version catalog). Use current stable versions.

| Need | Library |
| --- | --- |
| UI | Jetpack Compose (BOM), Material 3, Material 3 adaptive (window size class for bottom bar / rail), Navigation Compose with type-safe routes |
| Lifecycle | lifecycle-viewmodel-compose, lifecycle-runtime-compose |
| DI | Hilt (+ hilt-navigation-compose, hilt-work) |
| Database | Room with KSP |
| Network | Retrofit, OkHttp (+ logging in debug only, with keys redacted), kotlinx.serialization |
| Images | Coil 3 |
| Player | `com.pierfrancescosoffritti.androidyoutubeplayer:core` (wraps the official IFrame player) |
| Background | WorkManager |
| Settings | DataStore, encrypted with Android Keystore (Tink) |
| Formatting | Spotless + ktlint |
| Tests | JUnit, kotlinx-coroutines-test, Turbine, MockWebServer, Room testing, Compose UI test |

Min SDK 26. Target SDK 37, compile SDK 37.2 (Compose 1.13 needs 37.1 or later).
Add each library to the version catalog in the milestone that first uses it.

## Data model (Room)

| Table | Holds | Key fields |
| --- | --- | --- |
| persona | Each persona (since v1) | id, name, goal?, regions ("US,GB,DE"), created_at, archived_at? |
| video | Every video shown anywhere (since v2) | youtube_id, title, channel_id, channel_title, duration_sec, published_at, view_count?, is_short, description, thumbnail_url?, fetched_at, audio_language? (v9) |
| search_cache | A saved search (since v2) | id, persona_id, query, query_normalized, mode (CLASSIC/AI), regions (sorted), region_order, pages_loaded, page_tokens (JSON per region), created_at, last_used_at, goal_hash? (v8, AI only: the goal it was ranked for), languages (v1.1, default "en"). Unique: persona + query_normalized + mode + regions + languages |
| search_result | A video in a saved search (since v2) | cache_id (deleted with its search), video_id, rank, reason?, level? (AI), is_new_voice (v8, default false; small creator when ranked). lang? and content_checked? (v1.1; null = saved before v1.1). "Your channel" is not stored: it is worked out live from the persona's channel list |
| quota_log | YouTube units this phone spent (since v2) | pacific_date, units_used |
| channel | Every channel the app has seen (since v4) | youtube_id, title, handle?, avatar_url?, subscriber_count?, video_count?, uploads_playlist_id, uploads_next_token?, last_checked_at?, fetched_at, back_catalog_at? (v5) |
| persona_channel | Persona follows channel (since v4) | persona_id + channel_id (key), added_at. Each persona has its own list; a channel in two lists is two rows |
| video_relevance | How well a video fits a persona's goal (since v5) | persona_id + video_id (key), goal_hash, score (0-100), level? (BEGINNER/INTERMEDIATE/ADVANCED), scored_at |
| channel_upload | A channel's uploads (since v4) | channel_id + video_id (key), published_at. Details are in `video` |
| channel_search | A saved channel name search (since v4) | query_normalized (key), channel_ids, created_at. Reused 30 days |
| pick_batch | One Refresh of For you (v6) | id, persona_id, created_at, regions, goal_hash, phrases (JSON), languages (v1.1, default "en"). The last 3 per persona are kept |
| pick | A video in a batch (v6) | batch_id + video_id (key, deleted with its batch), rank, page (0, 1, 2), reason, level, is_new_voice, lang? and content_checked? (v1.1; null = saved before v1.1) |
| feedback | Thumbs (v6) | persona_id + video_id (key), channel_id, type (UP/DOWN), at. A new thumb replaces the old one; undo deletes the row |
| hidden_channel | Never show this channel (v6) | persona_id + channel_id (key), at |
| roadmap | A saved roadmap (v7, 6.1) | id, persona_id, topic, topic_normalized, regions, created_at, built_at, languages (v1.1, default "en"). Unique: persona + topic_normalized |
| roadmap_stage | A stage (v7) | roadmap_id + position (key, deleted with its roadmap), name (INTRO/BEGINNER/INTERMEDIATE/ADVANCED/PRO), learn_line, done_at? |
| roadmap_video | A video choice in a stage (v7) | roadmap_id + video_id (key), stage_position, rank, reason, is_new_voice (small creator when built), lang? and content_checked? (v1.1; null = saved before v1.1) |
| video_caption | Trimmed captions of a video (v1.1) | video_id (key), source (MANUAL/AUTO/DESCRIPTION/NONE), language?, text, fetched_at. Never the whole transcript |
| content_score | How a video's content fits a goal or search (v1.1) | persona_id + video_id + context_hash (key), fit, delivers, level?, reason, languages ("hi,en"), scored_at |
| video_summary | A Summarize result (v1.1) | video_id (key), prompt_version, source, points (JSON), level?, created_at |
| watch_later | Watch later (since v3) | persona_id + video_id (key), added_at. Saving again keeps the date |
| history | History (since v3) | persona_id + video_id (key, one row per video), last_watched_at, position_sec, duration_sec, is_watched (never goes back), watched_at?, completed_at? (v5) |

Tables are created in the milestone that first uses them (v1 has only `persona`); the table above
is the plan. Times are stored as epoch milliseconds; mappers convert to `kotlin.time.Instant`.
Region codes are ISO 3166-1 alpha-2 (the UK is `GB`).

Shared cache vs per persona (v5): `channel`, `channel_upload` and `video` are one shared cache of
YouTube data, saved once however many personas use it. What a persona *does* with it is per
persona: `persona_channel` (its own channel list), `history.completed_at` (Mark complete) and
`video_relevance` (scores for its goal). Removing a channel from one persona never touches another.

Persona-owned rows always carry `personaId`. Archive sets `archived_at`; nothing is deleted.

**Delete for good (Milestone 8, archived personas only).** `DeletePersonaUseCase` (domain/usecase,
via `PersonaRepository.delete`) refuses a persona that is missing or not archived. Steps:
1. **Wait for running work.** Every per-persona background job implements `PersonaWork`
   (domain/usecase; bound `@IntoSet` in `di/PersonaWorkModule.kt`): "wait until this persona's
   running job ends, then run this with new runs held back" and "forget this persona's in-memory
   state". The use case nests them in one fixed order (picks, roadmap, search, feed sync,
   relevance), the same order the jobs nest their own locks, so it can't deadlock. Jobs queued
   behind it re-read the persona, find none and stop. A new per-persona job must implement
   `PersonaWork`.
2. **One Room transaction** (`TransactionRunner`): read the persona's roadmap ids, then delete
   `search_cache` (`search_result` cascades), `pick_batch` (`pick` cascades), `roadmap`
   (`roadmap_stage`, `roadmap_video` cascade), `persona_channel`, `video_relevance`, `feedback`,
   `hidden_channel`, `watch_later`, `history`, and the `persona` row last. Each DAO owns one
   delete-by-persona query (`HistoryDao` reuses Clear history's). The 9 persona tables have a foreign
   key to `persona` with no delete rule, so a missed table makes the persona delete fail and the
   whole transaction roll back, and no row can be written for a persona that no longer exists.
   A unit test reads the newest schema JSON and checks that every table with a `persona_id` column
   is in the repository's named list, so a table added later fails until the delete handles it.
3. **After the commit:** `AppPreferences.clearPersona(personaId, roadmapIds)` removes the 6 persona
   keys (`collapsed_sections_`, `picks_pages_`, `picks_region_start_`, `picks_view_`, `search_mode_`,
   `search_region_start_`) and, through `clearRoadmap`, the 2 keys of each of its roadmaps
   (`roadmap_collapsed_`, `roadmap_region_start_`). Then every `PersonaWork.forget(id)`: the state
   maps, locks and retry caches of `RefreshPicksUseCase`, `BuildRoadmapUseCase`, `SearchAiUseCase`
   (`CandidateCache` entries), `SyncChannelFeedUseCase` (plus its auto-scoring paused set),
   `DefaultRelevanceRepository`'s lock and `DeleteRoadmapUseCase`'s pending roadmap ids.
   A new per-persona preference key must be added to `clearPersona`.
   v1.1 (Room v9): `content_score` is a 10th persona table (foreign key to `persona`, in the named
   list), and `picks_langs_` / `roadmap_langs_` / `search_langs_` join the persona keys. `video_caption` and
   `video_summary` are shared caches, not touched here.
Shared caches (`video`, `channel`, `channel_upload`, `channel_search`, `quota_log`) are not touched
here; `removeStale` drops what nobody uses any more on a later start. No schema change: Room stays
on v8.
The current persona is not a table: it is `current_persona_id` in `AppPreferences`.

### Schema changes and migrations

An app update must never wipe a persona, Watch later or History.

- Never call `fallbackToDestructiveMigration`. A missing migration crashes on open instead,
  which tests catch before release.
- Every schema change bumps `version` in `FocusTubeDatabase`. Room exports each version's
  schema to `app/schemas/<database class>/<version>.json` (Room Gradle plugin). These files are
  committed and never edited; CI fails if a build changes or adds a schema file that isn't
  committed.
- Adding tables, or columns with a default: `AutoMigration(from = N - 1, to = N)`. Renames and
  deletions: an `AutoMigrationSpec` (`@RenameColumn`, `@DeleteColumn`...). Anything that reshapes
  data: a written `Migration` in `data/local/database/migrations/`.
- `androidTest/.../MigrationTest` creates each old version from its schema file, inserts rows,
  opens the database with the current code and checks the rows survived. Add a case per version.
- Updates keep data only when signed with the same key, so the release keystore must be kept
  forever (Milestone 9).

## YouTube Data API and quota

Daily limit: 10,000 units, resets at midnight Pacific. Costs (approximate, from YouTube's docs):
`search.list` = 100, `videos.list` / `channels.list` / `playlistItems.list` = 1 per call (up to 50 ids).

- Every YouTube request goes through `QuotaInterceptor`: it refuses a request that would pass
  today's limit (never sent), otherwise `QuotaTracker` adds the call's cost to today's `quota_log`
  row (Pacific date, `America/Los_Angeles`) once a response arrives. A request YouTube turns away
  because of the key (400/403 with a key reason such as `keyInvalid` or `accessNotConfigured`, or a
  400 about the API key; `YouTubeErrorReasons`) costs nothing, so it isn't counted. The count is this phone's only;
  phones that share one user's key share its limit, so YouTube's 403 is the final word.
- `YouTubeKeyInterceptor` adds the user's key (from `SettingsStore`) only to `www.googleapis.com` requests. Thumbnails use a
  separate OkHttp client with no key. Errors never include URLs; the debug HTTP log redacts `key`.
- Classic search: `search.list` (`part=id`, `type=video`, `videoEmbeddable=true`,
  `safeSearch=moderate`, `maxResults=50`, one `regionCode`) then one `videos.list` for details:
  101 units per page of 50. Page 1 uses the persona's first region; "More results" takes the other
  regions in turn (their page 1), then their next pages. The Videos / Shorts filter works on saved
  results (0 units). A saved search is reused until Refresh or until it is 30 days old.
- A 403 `quotaExceeded` response, or the tracked total reaching the limit, returns
  `AppError.QuotaExceeded`. Screens then show `LimitBanner`, disable Refresh and new searches,
  and keep showing saved data.
- Batch video detail calls (50 ids per `videos.list`).
- New uploads: use each channel's uploads playlist (`playlistItems.list`, 1 unit), not search.
  A check reads page 1 and keeps only uploads not saved yet; details of new videos come from
  `videos.list` batched 50 at a time across channels. Cost: 1 unit per channel + 1 per 50 new videos.
- Add channel: a link or `@handle` is looked up with `channels.list` (`forHandle`, `id`, or
  `forUsername` for /user/ links), 1 unit. Plain words (and /c/ links, which the API can't
  resolve) use `search.list type=channel` + `channels.list` (101 units), saved in `channel_search`
  for 30 days. Following a channel the first time saves its first page of uploads (2 units).
- Channel page: "More uploads" = next playlist page + details (2 units per 50). Popular sorts the
  loaded uploads by views (0 units). Opening a channel nobody follows costs 3 units.
- Daily check (`DailyUploadsWorker`, WorkManager): every 24 h, needs a network and a battery that
  isn't low; channels followed by active personas only, skipping any checked in the last 20 h.
  Stops at the daily limit (next run continues); retries after a network error. "Check now"
  checks the current persona's channels regardless of the 20 h gap.
- Back catalog: the first time a persona's feed is synced after a channel is followed (or after
  the v5 upgrade), each followed channel's uploads are read up to 300 (6 playlist pages + details,
  2 units per 50, at most 12 units a channel) and `channel.back_catalog_at` is set. A per-channel
  lock checks `back_catalog_at` inside the lock, so two personas following the same channel load it
  once. It stops quietly at the daily limit; the next feed open continues.
- Channels feed (screen 08, Feed tab) is built by `BuildChannelFeedUseCase` from saved data only
  (0 units, 0 OpenAI calls). Hidden: videos the persona watched or marked complete.
  - No goal: date sections by calendar days in the phone's zone: This week (0-7 days), This month
    (8-30), Last 6 months (31-182), newest first. Older uploads are not shown.
  - Goal but no OpenAI key: the same date sections, with a note and "Open Settings". Date
    sections never carry scores, so no level meters show without a key (the channel page offers
    the goal sort, the only place it shows levels, only with a key).
  - Goal and key: **Best for your goal** first = score >= 50, any age, not in New, highest score
    first (ties newest first), 20 at a time ("Show more" adds 20; leaving the screen resets it);
    then **New** = last 30 days with score >= 60, newest first.
  - Each section can be collapsed; collapsed sections are remembered per persona in
    `AppPreferences` (`collapsed_sections_<personaId>`).
  - No dots or counters: channel rows show "Latest upload 2 h ago".
- Feed sync (`SyncChannelFeedUseCase`, runs in `@ApplicationScope`): back catalogs first, then
  scoring. The status line shows "Loading older uploads…" or "Sorting by your goal…". Opening the
  feed runs it only if something is missing; after an OpenAI error (not a network error) opening
  the feed doesn't retry until an explicit run (Check now, adding a channel, a goal change).
- Shorts detection: 3 minutes or less **and** vertical. `videos.list` is called with
  `maxHeight`, so YouTube reports the embed size; taller than wide = vertical. Live or upcoming
  videos (duration 0) are never Shorts.
- Data older than 30 days is refetched or dropped: on app start, saved searches older than 30 days
  and video rows no saved search uses are deleted (`SearchRepository.removeStale`). Videos in any
  persona's Watch later, History, saved picks batch or roadmap, each persona's last 20 thumbs up
  and 20 thumbs down, or uploads of any followed channel (archived personas included), are never
  deleted; instead their details are refreshed when older than 30 days, at
  most once a day, when the Library opens or the daily job runs
  (`VideoRepository.refreshStaleSavedVideos`, 1 unit per 50 videos). Only Watch later, History,
  the last 20 thumbs of each kind and followed channels' uploads from the last 30 days are
  refreshed (picked videos are not: picks batches older than 30 days are deleted on app start, and
  the screen then offers "Find picks"); older thumbs keep only their ids, enough to keep a video
  hidden; older uploads keep the view
  counts they were saved with, so Popular on a channel page can use counts that are months old. Channels nobody follows and
  saved channel searches are deleted after 30 days (`ChannelRepository.removeStale`); followed
  channels' details refresh on the daily check.

## OpenAI

- Called from `OpenAiDataSource` only, with the key from `SettingsStore`. No key ->
  `AppError.NoOpenAiKey` (the Channels feed shows its no-key note; picks show screen 19, which
  since M9 is the shared missing-key screen for both keys).
- The key: typed in Settings > OpenAI key, encrypted with Tink (AES-256-GCM, keyset wrapped by an
  Android Keystore master key) and saved in its own DataStore (`secure_settings`). It is sent only
  in the `Authorization` header to `api.openai.com`. "Test key" calls `GET /v1/models` (no tokens).
- Errors are mapped from the HTTP status only (401/403 -> `OpenAiKeyRejected`, 429 ->
  `OpenAiBusy`, others -> `Server`); error bodies are never read or shown, so a key echoed back in
  one can't leak. The debug HTTP log is BASIC level and redacts `Authorization`.
- Model: `OpenAiModels.DEFAULT = "gpt-6-luna"` with `reasoning_effort: "none"` and temperature 0,
  all in `OpenAiModels` (since Milestone 9; gpt-4.1-mini is deprecated). gpt-6-luna refuses
  temperature 0 at any other effort. The model is part of the scores' goal hash, so a model change
  makes saved scores get redone once.
- Chat Completions with `response_format: json_object`, parsed with kotlinx.serialization.
  Invalid JSON -> one retry, then `OpenAiBadResponse`.
- Prompts live in `data/remote/openai/prompts/` as functions that build the request text.
- Debug builds log each call's token use under tag `FocusTubeOpenAi` (Debug level; on phones whose
  default log level is Info, enable it with `adb shell setprop log.tag.FocusTubeOpenAi D`).

## Goal relevance scoring (RelevanceRepository)

- Scores every saved upload of the persona's channels that has no score for the current goal:
  `ScoreVideosPrompt` sends up to 50 videos per call as numbered lines (title, channel, length,
  "Short", first 150 characters of the description) and gets back `{n, score 0-100, level}`.
  Each batch is saved as it arrives, so an interruption loses at most one batch.
- Items the model leaves out are asked for once more; still missing -> saved with score 0.
- `goal_hash` = first 8 bytes (hex) of SHA-256 over the normalised goal + prompt `VERSION` + model.
  A goal, prompt or model change makes every score stale. Stale scores stay visible (and keep the
  feed sorted) while the new ones arrive; the status line says "Sorting by your goal…". Each new
  score replaces the old row.
- Saved scores are never asked for again for the same goal: reopening the feed costs nothing.
  New uploads (Check now, the daily job, More uploads on a channel page) are scored on the next sync.
- One run per persona at a time (a per-persona lock). Scores of videos no longer saved are deleted
  on app start (`RelevanceRepository.removeStale`).
- Channel page sort "Best for your goal" uses the same scores (only shown when the persona has a
  goal, follows the channel and a key is saved).
- Cost: about 3,000 prompt and 500 completion tokens per call of 50; a persona with 4 channels of
  300 uploads is about 25 calls, roughly $0.015 at gpt-6-luna prices ($0.10 / $0.50 per million
  input / output tokens, Dec 2026).

## Picks: For you (RefreshPicksUseCase, Milestone 6)

Reshaped 29 Nov 2026. One Refresh builds a batch of up to 36 ranked picks, shown 12 at a time.

1. **Search phrases:** OpenAI (`PickPhrasesPrompt`) turns the goal, the feedback summary (last 20
   thumbs up and 20 thumbs down: titles and channels) and the previous batch's phrases into 4 new
   search phrases, so each Refresh looks somewhere slightly different. Saved on the batch.
2. **Gather:** one `search.list` per phrase (`type=video`, `videoEmbeddable=true`,
   `safeSearch=moderate`, `maxResults=50`), `regionCode` rotated across the persona's regions:
   regions the previous batch didn't have go first, the rest take turns from where the last Refresh
   stopped (saved per persona), so with more regions than searches every region gets used.
   Add the persona's own channels' saved uploads with a current relevance score >= 60, at most the
   top 20 by score (free; their channels' country is not checked).
3. **Filter on numbers (`FilterCandidatesUseCase`, plain Kotlin, no AI):** remove duplicates, live
   or upcoming videos, and everything in the persona's hidden set (below). Fetch details
   (`videos.list`, `channels.list`, 50 ids per call). Region first: drop a video whose channel has
   a `snippet.country` outside the chosen regions (channels with no country are kept; YouTube's
   `regionCode` alone only biases results). Mark small creators (500-100,000 subscribers). Videos
   shown in the last 3 batches go to the back. Keep the best 60 by views per day, but at least 15
   small-creator candidates when there are that many.
4. **Rank:** OpenAI (`RankPicksPrompt`) gets the goal, the feedback summary and the 60 candidates as
   numbered lines (title, channel, length, "Short", subscribers, first 200 characters of the
   description) and returns up to 36 in order: `{n, reason, level}`. The system prompt also says
   "Subscriber count is not a measure of quality; don't favour big channels." and "Include at least
   9 videos from channels under 100K subscribers when they fit the goal." (`RankPicksPrompt`
   VERSION 2). Unknown or repeated numbers are dropped; invalid JSON, or fewer than 12 usable picks,
   -> one retry, then `OpenAiBadResponse`. Fewer than 24 picks: OpenAI is asked once more about
   the candidates it didn't choose and its picks are added after the first ones (0 YouTube units;
   if that call fails, the first answer stands). Both prompts carry a `VERSION`.
5. **New voice per page (`ApplyNewVoiceQuotaUseCase`):** the ranked list is cut into pages of 12.
   If a page has fewer than 3 small creators, the lowest-ranked others on that page swap with the
   best-ranked small creators from later pages. At most 2 Shorts per page: extra Shorts swap with
   later non-Shorts, and are dropped when none are left. Mark `is_new_voice`. The quota can only use
   the small creators OpenAI ranked.
6. **Save** as a new `pick_batch` (keep the last 3 per persona). The For you screen shows pages up to
   the one the user reached with "Show more"; leaving the screen keeps the page count until the
   next Refresh.

**Hidden set** (`ObserveHiddenForPersonaUseCase`, one combined flow, reused by For you, Roadmap and
AI search): watched or completed (`HistoryRepository.observeHiddenIds`), thumbs down
(`FeedbackRepository`) and videos of hidden channels (`HiddenChannelRepository`). For you drops
everything in it at once. Roadmap drops only thumbs down and hidden channels (watched and completed
stay, with tags).

- Pages are fixed: a pick that drops out leaves a gap (the status counts what is visible, "11
  PICKS"), later picks don't move up, and Undo puts it back in place. The page count is saved per
  persona and batch in `AppPreferences`.
- Before anything is spent a Refresh needs a key, a goal and at least 420 units left today
  (otherwise `NotEnoughQuota`: "Not enough of today's YouTube limit left. It resets at midnight
  Pacific." The same general text everywhere: For you, roadmaps, AI search, region changes). Nothing is saved unless every step works, so a failed run keeps the old batch.
  When ranking fails after the searches, the filtered candidates stay in memory per persona, goal
  and regions while the app runs, so Try again only ranks (0 units); a different goal or regions
  means a full Refresh. A Refresh runs in `@ApplicationScope`, one at a time per persona.
- `goal_hash` on a batch is `GoalHash.forGoal` (the goal alone); relevance scores use
  `GoalHash.forScores` (goal + scoring prompt version + model, unchanged since 5.1).
- Changing the goal makes the saved batch out of date (its `goal_hash` no longer matches): the
  screen shows a note and keeps the picks until Refresh. Nothing runs automatically.
- Applying a different region choice on the Picks tab saves it on the persona and starts a Refresh.
- Cost per Refresh: 4 searches (400 units) + about 8 detail calls = **about 408 units** (measured on
  the phone: 405-406), and 2 OpenAI calls (3 when the ranking is topped up) (measured: about 5,000 prompt and 450-900 completion
  tokens, about $0.001 at gpt-6-luna prices).
  "Show more" and reopening cost nothing.

## Picks: Roadmap (BuildRoadmapUseCase, Milestone 6.1)

1. **Plan stages:** OpenAI (`PlanRoadmapPrompt`) gets the topic, the persona's goal and the feedback
   summary and returns 2 to 5 stages in order (aim for 3 or more; `MIN_STAGES` = 2, Milestone 9),
   each `{name, learn_line, search_phrase}`, with names from Intro, Beginner, Intermediate,
   Advanced, Pro. A level named in the topic or goal is the first stage, then the levels after it
   (`PlanRoadmapPrompt` VERSION 2). A readable answer with fewer than 2 known stages, after the
   retry, is `AppError.TooFewStages` ("Couldn't split this into stages"); broken JSON stays
   `OpenAiBadResponse`.
   Done before any YouTube unit is spent. Needs a key, a goal and enough units left (about 520,
   `NotEnoughQuota` otherwise).
2. **Gather:** `CandidateRepository.search` with one phrase per stage (`maxResults=50`), `regionCode`
   rotated across the roadmap's regions with the same rotation as For you (`orderRegions` /
   `nextStart`, pure functions in `domain/usecase/RegionRotation.kt`): regions the roadmap wasn't
   built with go first, the rest take turns from the roadmap's own turn start, kept in
   `AppPreferences` per roadmap (`roadmap_region_start_<id>`), so successive Refreshes cover all
   its regions. A video found by two stage searches belongs to the earlier stage's pool.
   Add the persona's own channels' saved uploads with a current goal score >= 60, at most the top
   20 (free, country not checked), as a shared pool any stage may use.
3. **Filter:** `FilterCandidatesUseCase` (`byId`, then details via `CandidateRepository.details`,
   then `invoke`) with `HideRule.Roadmap` (keep watched and completed; drop thumbs down and hidden
   channels; same region and number rules), per stage pool: keep 16, small-creator floor 4.
4. **Assign:** OpenAI (`AssignRoadmapPrompt`) gets the stages and the candidates and returns 3 to 5
   per stage, `{n, reason}`, best first. Code makes sure a video is in only one stage (first stage
   wins). A stage left with fewer than 3 keeps what it has; with none it shows "No good videos found
   for this stage. Refresh to try again."
5. **Save** `roadmap`, `roadmap_stage`, `roadmap_video` (with `is_new_voice` set like
   `pick.is_new_voice`) in one transaction, only when every step
   worked (a failed build or Refresh keeps the saved roadmap as it was). One roadmap per persona and
   topic: building a topic that already has one (normalised) opens it, spending nothing. Refresh,
   or applying different regions on a roadmap, rebuilds it in place and keeps `done_at` for stages
   with the same name. Collapsed stages are remembered in `AppPreferences` per roadmap; the last
   open Picks view (For you / Roadmap) per persona.
- Runs in `@ApplicationScope`, one build at a time per persona, with the same "keep the filtered
  candidates for Try again" rule as For you (an assign failure retries with 0 units).
- Cost per build: 2 to 5 searches plus details (about 305 to 510 units) and 2 OpenAI calls.
- Videos in a saved roadmap are kept like Watch later videos (never deleted by `removeStale`, details
  refreshed when older than 30 days).
- Delete with Undo (`DeleteRoadmapUseCase`): Delete on the roadmap marks it pending and goes back;
  the list hides it and shows Undo; it is deleted for real when the snackbar goes (with its
  remembered collapsed stages and turn start). If the app stops first, nothing is deleted.
- The roadmap screen (`Route.Roadmap`) keeps the tabs (Picks) and draws its own top bar; tapping
  Picks there returns to the list. The screen 20 region chip changes only the next build's regions.

**Shared by For you and roadmaps** (one place each, no copies): `orderRegions` / `nextStart`
(region turns), `CheckBuildQuotaUseCase` (pre-check: 420 for For you, 520 for a roadmap),
`OwnChannelCandidatesUseCase` (top 20 own uploads by current goal score), `CandidateCache` (what a
build gathered before its last OpenAI step failed, per persona and key, for a 0-unit Try again),
and `normalizeText` in `core/common/format` (the one rule for "the same" search, goal or topic).

## AI search (SearchAiUseCase, Milestone 7)

A flat list of the 15 best videos for a typed query. Same building blocks as For you and roadmaps,
no new copies of them.

1. **Pre-check** (nothing spent yet): a key (else `NoOpenAiKey`), the query not empty, and at least
   **220 units** left today (`CheckBuildQuotaUseCase`; `QuotaExceeded` / `NotEnoughQuota`
   otherwise, with the general text). The goal is optional. A failed search never moves the region
   turn on (7.1): `search_region_start_<personaId>` advances only when results are saved. A network
   error shown on the screen clears once the phone is back online or the next search starts (7.1).
2. **Gather:** the query **exactly as typed** (no phrase-writing call) through
   `CandidateRepository.search`, once per region for the first **2 regions** in turn order
   (`orderRegions` / `nextStart`, turn start kept per persona in `AppPreferences`
   `search_region_start_<personaId>`), so 1 search with one region, 2 with more. Ids are interleaved
   by region (first of each region, then the second...), keeping YouTube's relevance order.
   Plus **own-channel matches** (free, country not checked): saved uploads of the persona's channels
   whose title or description contains every word of the normalised query, newest first, at most 10
   (`OwnChannelMatchesUseCase`, beside `OwnChannelCandidatesUseCase`; works without a goal or scores).
3. **Filter:** `FilterCandidatesUseCase` (`byId`, `CandidateRepository.details`, `invoke`) with the
   `HideRule.HideAll` rule, the For you one (watched, completed, thumbs down, hidden channels all go), the search's regions,
   **keep 40**, small-creator floor **8**, and a new `Rules.order = AsGathered` (YouTube's relevance
   order; For you and roadmaps keep views per day, the default). Own-channel matches are not cut by
   the 40.
4. **Rank:** OpenAI (`RankSearchPrompt`, with a `VERSION`) gets the query, the goal (or "none"),
   the feedback summary (personas with a goal) and the candidates as numbered lines (title,
   channel, length, "Short", subscribers, "your channel", first 200 characters of the
   description) and returns **up to 15** `{n, reason, level}`, most relevant first, leaving out
   videos that don't match the query. System prompt: the query decides relevance, the goal only
   level and angle; "Subscriber count is not a measure of quality; don't favour big channels.";
   "Include at least 3 videos from channels under 100K subscribers when they fit." Unknown or
   repeated numbers are dropped; invalid JSON -> one retry, then `OpenAiBadResponse`. Fewer than 15
   is fine (a narrow query); zero usable results -> "No good matches. Try other words." (nothing saved; the previous results for that key stay)
   Shares the candidate-line formatting with `RankPicksPrompt` (one helper in `PromptText`).
   No New voice swapping and no Shorts cap: relevance comes first.
5. **Save** a `search_cache` row (mode AI, `goal_hash` = `GoalHash.forGoal`, `pages_loaded` 1, no
   page tokens) with its `search_result` rows (rank, reason, level, `is_new_voice`) in one
   transaction, only when every step worked. Refresh replaces the results in place.

- Runs in `@ApplicationScope`, one AI search at a time per persona (a second submit while one runs
  is ignored with the status line still showing). Leaving the tab doesn't lose a running search.
  An OpenAI failure after gathering keeps the filtered candidates in `CandidateCache` (key: query,
  regions, goal) so Try again only ranks (0 units).
- The screen observes the saved results and `ObserveHiddenForPersonaUseCase`: hidden videos leave
  the list at once (no reflow of ranks needed; gaps are fine), Undo puts them back. "Your channel"
  = the video's channel is in the persona's channel list now.
- Same key as Classic (`SearchKey` with `SearchMode.AI`); the same search reopens for free.
  Saved AI searches follow the same 30-day `removeStale` rule as Classic ones.
- Goal changed (`goal_hash` differs) -> InfoBox "Your goal changed. Refresh for new results." Results
  ranked without a goal (goal-less persona that later gets one) count as out of date too.
- The toggle and region chip re-submit the current query cache-first (switching to a mode or regions
  that already has a saved copy costs nothing).
- Cost per AI search: 1 to 2 searches + about 2 to 4 detail calls (**about 105 to 210 units**) and
  **1 OpenAI call** (about 4,000 prompt and 600 completion tokens, about $0.002).

## Captions and content judging (v1.1, Milestone 10)

Agreed 14 Dec 2026. For you, roadmaps and AI search read the captions of the videos they are
about to show and let OpenAI judge the content (roadmaps added at Aladin's request: it matters
most there).

### Caption reader (`data/remote/captions/`)
- Own small Kotlin reader, the same route as the Python library youtube-transcript-api (MIT,
  read for the approach only; no code copied, no new dependency). **Not NewPipe Extractor**
  (GPL-3 would force the repo's licence).
- Route (stop 1 checks the library's current source first, since YouTube changes it): read the
  watch page for the Innertube API key, `POST /youtubei/v1/player` with an Android client context,
  take `captions.playerCaptionsTracklistRenderer.captionTracks` (`baseUrl`, `languageCode`,
  `kind = "asr"` for auto-generated), then fetch the chosen track's `baseUrl` and parse the timed
  text (plain XML: `&fmt=srv3` removed, as the library does). Client name and version live in one
  constant (`CaptionClient`). Stop 1 times two variants: the full route per video, and the watch
  page fetched once per app run (Innertube key and cookies kept, full route again if refused);
  the faster one that passes is kept.
- Its own OkHttp client (`di/CaptionsModule.kt`): no YouTube key, no `QuotaInterceptor` (these
  calls cost no units), 15 s timeout, the same debug logger. The user's keys are never sent to
  these hosts.
- **Track choice (`PickCaptionTrackUseCase`, pure Kotlin):** manual before auto; the video's own
  language (the `asr` track's language is the spoken one) before English; otherwise the first
  track. Returns the spoken language too (used by content languages).
- **Errors** map to `CaptionResult.None` (no tracks), `Blocked` (empty body, 429, PO token asked
  for, unreadable answer) or `Network`. None of them is shown as an error: the caller falls back.
  A PO-token track (`exp=xpe` in its URL) is `Blocked` for that video only.
- **YouTube's download limit (found at stop 1, 14 Dec 2026):** the watch page and track list
  always worked, but after about 26 to 30 caption downloads within a few minutes YouTube answered
  429 to every caption download from the whole home network (phone and Mac) for more than 70
  minutes. So downloads are budgeted (`CaptionBudget`, in memory, app-wide):
  - at most **15 downloads per build** (For you Refresh, Show more, AI search); a roadmap reads
    the top **4 per stage** (up to 20 for 5 stages);
  - at most **25 downloads in any 10 minutes** across the app, **2 at a time**; stop 2 may tune
    these from the walk, and says so;
  - saved captions (`video_caption`) never count, and a video is never downloaded twice;
  - over the budget, the remaining videos are judged from their description and chapters.
- **When blocked** (a 429, a reCAPTCHA page, the "not a bot" check, or 3 `Blocked` answers in a
  row): captions are off and every build judges from descriptions. **Every 30 minutes** after the
  last failure, the next build tries one download as a probe; success turns captions back on.
  This replaces the fixed 1-hour rest (decided 14 Dec 2026). The block state (blocked since,
  last probe) is saved in `AppPreferences` (`caption_block_`, app-wide, not per persona), so a
  restart doesn't spend downloads rediscovering it (stop 3 fix). The per-build cap of 15 is
  enforced by each build; the budget's own ceiling is 20 (the roadmap's maximum).
- **Route:** the faster `CachedKey` variant (watch page once per app run, 2 requests per read,
  full route as fallback) is used.
- **Spoken language:** auto-dubbed videos list an `asr` track per dub, so the original track is
  chosen (fixed at stop 1). Urdu and Hinglish videos read as `hi`: captions can't tell Hindi,
  Urdu and Hinglish apart, which is fine because Hindi · Urdu is one choice.
- **Trim (`TrimCaptionsUseCase`, pure Kotlin):** the first ~1,500 words, plus 3 samples of ~150
  words from about 40%, 65% and 90% of the length, joined with "[…]". No captions: the description
  (first 1,500 characters) and its chapter lines.
- **Saved:** `video_caption` (one row per video, trimmed text only, never the whole transcript).
  Kept and removed by the same 30-day rule as `video` rows (`removeStale`). Read through
  `CaptionRepository` (cache first, the budget and block rules above, a debug-only force-fail
  switch). `ContentScoreRepository` and `SummaryRepository` sit beside it in the existing
  `domain/repository` and `data/repository` packages.

### Content judging (`JudgeContentUseCase`)
- Input: the persona's goal (For you), the topic plus the stage name and learn line (Roadmap) or
  the query plus goal (AI search), the feedback summary,
  and per video its candidate line (as today) plus the trimmed captions and their source
  (MANUAL / AUTO / DESCRIPTION). Every video in the judged set is judged: from captions when
  they were read (or saved), otherwise from its description and chapters (first 1,500 characters).
- `JudgeContentPrompt` (with a `VERSION`), gpt-6-luna as everywhere (`OpenAiModels`). Videos are
  sent in groups of 8 per call, groups in parallel (so 2 calls for 16, 3 for 20). Each answer:
  `{n, fit 0-100, delivers 0-100, level, reason, languages}`. `delivers` = does the content deliver
  what the title promises (clickbait check). Invalid JSON -> one retry, then that group falls back.
- **Score:** `content_score = fit`, capped at 30 when `delivers < 40`. Videos under 40 are dropped
  from the list. The rest are ordered by content score (ties: title rank).
- **Thin For you Refresh (stop 3 fix):** when fewer than 12 judged picks pass, page 1 is topped
  up to 12 with the best of the dropped weak fits (highest score first), placed after the passing
  ones. A video with `delivers < 40` (clickbait) never comes back. Roadmaps keep their own fill
  rule; AI search keeps what passes.
- **Saved:** `content_score` (persona_id + video_id + context_hash key). `context_hash` =
  `GoalHash.forGoal` for For you, a hash of normalised topic + stage name + learn line for a
  roadmap stage, a hash of normalised query + goal for AI search, plus prompt
  `VERSION` and model. A saved score for the same context is reused, never asked again. Scores
  older than 30 days are deleted on app start (saved picks, roadmaps and searches keep their own
  reason and checked flag, so nothing visible changes).
- **For you:** `RefreshPicksUseCase` ranks up to 36 by title as today, runs a first New voice
  pass on that title order (so page 1's small creators are among those read), then judges the first 16
  (captions for the first 12 of them, within the budget): the best 12 form page 1, the other judged ones lead page 2. `ApplyNewVoiceQuotaUseCase` and the
  Shorts cap run after judging, on the judged order. "Show more" judges the next 12 unjudged
  (`JudgePicksPageUseCase`, 0 units, about 2 OpenAI calls, in `@ApplicationScope` under the same
  per-persona lock and state as Refresh) before showing the page. Pages already seen never change;
  only pages not shown yet are reordered and re-quota'd, and dropped picks leave the batch.
- **Roadmap:** `BuildRoadmapUseCase` step 4 asks `AssignRoadmapPrompt` (VERSION bump) for up to 6
  per stage instead of 3 to 5 (captions for the top 4 of each stage, the other 2 from descriptions), then judges each stage's videos against that stage (level fit counts:
  a video above or below the stage's level scores low). Each stage keeps its best 3 to 5 by content
  score (first stage wins a video still). A stage with fewer than 3 that pass is filled up to 3
  only with videos that couldn't be judged (title order); a video judged under 40 never shows, even
  if the stage ends with 1 or 2 (decided 14 Dec 2026). A stage holds at most 2 Shorts and at most 2
  videos from one channel; a skipped video's place goes to the next best judged one
  (`keepForStage`). Judging runs before the save, so a failed
  build still keeps the old roadmap; a judging failure never fails the build. Up to 20 caption
  downloads and 2 to 5 judge calls (one per stage) per build (`roadmap_video` gets `content_checked`).
- **AI search:** `SearchAiUseCase` ranks up to 20 by title (`RankSearchPrompt` VERSION bump: 20
  instead of 15), judges all 20 (captions for the top 15, within the budget), keeps the best 15.
- **Fallback:** a video that couldn't be judged (OpenAI failed for its group) keeps its title rank and reason, sits after
  the judged ones, and gets `content_checked = false`, shown as "Ranked by title" on its card.
  `content_checked` is nullable: null = saved before v1.1, shows no note. If
  every video fails, the list is exactly what v1.0 would have shown.
- **Pre-check and cost:** unchanged YouTube units. OpenAI: For you about 4 to 5 calls per Refresh
  (2 today + 2 judge), about 40,000 extra prompt tokens (about $0.004 at gpt-6-luna prices); AI
  search 1 + 3 calls. The status line shows "READING THE VIDEOS…" during reading and judging.
- Runs inside the existing per-persona build (same lock, `@ApplicationScope`, `CandidateCache`).
  A judging failure never fails the Refresh.
- **Progress:** each build (For you, roadmap, AI search, Show more) reports `BuildProgress`
  (domain/model: the steps it uses, the current step, done / total counts) through the state flow
  it already exposes per persona; the screens draw it with the `BuildProgress` component. One
  shared model and one component, no per-screen copies. Counts update at most a few times a
  second.

### Content languages
- **Choice:** `ContentLanguages` (domain/model): a set of language groups, English by default.
  Hindi and Urdu are one group (`HI_UR`, codes `hi`, `ur`). Others are single ISO 639-1 codes.
  Remembered per persona in `AppPreferences` (`picks_langs_<personaId>`,
  `roadmap_langs_<personaId>`, `search_langs_<personaId>`); all three added to `clearPersona`.
  A saved roadmap keeps its own choice in `roadmap.languages`.
- **Gather:** `search.list` with `relevanceLanguage` per group. For you keeps 4 searches and shares
  them out across the groups in turn (1 group: 4; 2 groups: 2+2; 3 groups: 2+1+1); the phrase prompt
  writes each phrase for its language (Hindi phrases in the way people type them on YouTube,
  usually Roman script). A roadmap keeps one search per stage and gives the stages out across the
  groups in turn (the plan prompt writes each stage's phrase in its group's language). AI search runs the typed query once per group, at most 3 (with English
  only, the 2-region rule stays), and also the query written in each non-English group's language
  (`TranslateQueryPrompt`, 1 OpenAI call; if it fails, as typed only). Pre-check: 220 units per
  English-only AI search, otherwise 105 per search.
- **Countries:** each non-English group carries its home countries (`LanguageRegions`: `HI_UR` ->
  IN, PK; `es` -> ES, MX, AR, CO; others from a small table, default none). Those countries are
  used as `regionCode` for that group's searches and are added to the allowed countries in
  `FilterCandidatesUseCase` for this build only. With other languages chosen, the filter also drops
  videos whose `audio_language` is set to a language not chosen, before ranking (0 units).
- **Real language (`DetectLanguageUseCase`):** the caption track's spoken language, else the
  video's `snippet.defaultAudioLanguage` (in the `videos.list` answer, 0 extra units; stored as
  `video.audio_language` from v9), else the
  judge's `languages` answer (title and description). Hinglish = both `hi` and `en`. From a
  description only, the judge gives no language unless the spoken one is clear
  (`JudgeContentPrompt` v2). English only (the default) never drops a video by language. With other
  languages chosen, a video with a language signal and none of the chosen languages is dropped; one
  with no signal is kept. When the choice has no English, videos with no signal always come after
  the ones confirmed in a chosen language (search, For you and roadmap stages; `confirmedFirst`).
- **Saved per choice:** `pick_batch.languages`, `roadmap.languages` and `search_cache.languages` (sorted codes, default
  "en"). The search's unique key becomes persona + query + mode + regions + languages; For you shows
  the newest batch for the current choice. `pick.lang` / `search_result.lang` hold the tag.

### Chapters in the player (v1.1, stop 4)
- `ParseChaptersUseCase` (domain, pure Kotlin) reads chapters from the description the way
  YouTube does: lines with a timestamp (`0:00`, `1:02:30`) and a title, the first at 0:00, at
  least 3, in rising order, each at least 10 s long. Otherwise there are no chapters. The same
  parser feeds the description fallback for judging and Summarize (no second copy).
- The player shows them when there are any; tapping one calls the player's `seekTo` and plays.
  The current chapter is worked out from the playback position (already tracked for History), so
  it is right from a resumed start and after rotation or full screen. The card's collapsed state
  is app-wide (`chapters_collapsed` in `AppPreferences`). 0 units, no network.

### Summarize (`SummarizeVideoUseCase`)
- Player action. Gets the saved captions, or makes one download within `CaptionBudget` (it counts,
  and a block is respected: then the description and chapters, and the sheet says "Captions paused
  by YouTube, using the description"), then one OpenAI call (`SummarizePrompt`, VERSION):
  `{points: [4-6 strings], level}`; the source (captions or description) is known, not asked.
  English output. An answer with fewer than 4 usable points is a bad response (Try again).
- Saved in `video_summary` (video_id key, prompt version, source, created_at); same 30-day rule.
  Videos with a summary are not deleted while it is under 30 days old.
- No OpenAI key -> `AppError.NoOpenAiKey` (the sheet shows the missing-key screen for OpenAI).
  OpenAI or network errors show in the sheet with Try again. Not per persona.

## Player

- Use android-youtube-player (YouTube's official IFrame player in a WebView) with controls on,
  `rel=0`, `iv_load_policy=3`, nothing queued after the video. The tapped video starts at once.
- YouTube's own fullscreen button is off: rotating to landscape, or FocusTube's full-screen
  button, shows only the player with system bars hidden. `MainActivity` handles rotation itself
  (`configChanges`), so the WebView isn't recreated and playback continues.
- If the screen is recreated anyway (theme change), playback resumes where it was; an ended video
  is only loaded, never played again under the end state.
- Known limitation: while paused, YouTube's embed can show a "More videos" shelf. It can't be
  turned off in the embedded player.
- A Short's player shrinks (keeping 9:16, at most 560 dp tall) so its title, meta and the action
  buttons always fit on screen without scrolling (`ShortPlayerLayout` measures them first).
- On end of video, stop and show FocusTube's own end state over the player so YouTube's end-screen
  suggestions are never shown.
- Progress goes to History through `MarkWatchedUseCase`: watched at ≥ 50% of the length, or at
  the end (a Short only at the end); once watched, always watched. A video enters History after
  ~10 s of real play (seeking doesn't count). Saves happen every 15 s while playing, on pause, the
  moment it crosses half, at the end and when the screen stops, so not every second. Saves run in
  `@ApplicationScope` so leaving the player never loses one.
- A video not yet watched resumes at its saved position (unless within its last 10 s); a watched
  one starts from 0:00.
- `HistoryRepository.observeWatchedIds(personaId)` is what picks and AI search use to leave out
  watched videos (Milestones 6, 7). Classic search keeps them, with a thin progress bar.
- Mark complete (`MarkCompleteUseCase`): sets `history.completed_at`, adding a History row at
  0:00 if the video was never played. Completed videos leave the Channels feed at once (and
  picks / AI search later); the channel page and Classic search keep them, with a Completed tag. Undo complete clears it; a row that was only there because of Mark complete (never
  played, position 0) is removed from History. It never changes `is_watched`.
- Thumbs (personas with a goal): icon-only `ThumbButton`s before Watch later, "Helpful" and "Not
  for my goal", recording the same feedback as picks. Tapping the given thumb takes it back.
- Swipe rows use `FtSwipeToDismiss` with non-saveable state, so an item brought back by Undo
  doesn't come back already dismissed.

## Secrets and build config

Build types (Milestone 9):
| Build | App id | Signed with | For |
| --- | --- | --- | --- |
| debug | `dev.aladins.focustube.debug` | debug key | Development and on-device tests, with its own data (tests: `dev.aladins.focustube.debug.test`) |
| staging | `dev.aladins.focustube.staging` | debug key | Release settings (R8, not debuggable, profileable): R8 checks and performance numbers. Kept, but used only once before each release APK (decided 14 Dec 2026) |
| release | `dev.aladins.focustube` | release keystore | The real app on Aladin's and others' phones; published as GitHub Releases (`RELEASING.md`) |
| releaseMove | `dev.aladins.focustube` | release keystore | One-off helper, never shared: release but debuggable, so `run-as` can copy data into or out of the real app (`RELEASING.md`) |
Version: `versionName` in `defaultConfig`; `versionCode` = major x 10000 + minor x 100 + patch
(1.0.0 = 10000).

**Keys are the user's own (Milestone 9).** Both keys are typed in the app and stored encrypted in
`SettingsStore` (Tink, `secure_settings`), the same way, through one shared code path (no second
copy for the YouTube key). `YouTubeKeyInterceptor` reads the YouTube key from `SettingsStore`; no
key -> `AppError.NoYouTubeKey` before any request is sent (nothing counted by `QuotaTracker`).
Testing a YouTube key is one 1-unit `videos.list` call (counted). Saving stores the key, then
tests it; a rejected key stays saved with the error shown. `KeyStatus` (in memory) holds the last
check per key and is updated by Settings, screen 22 and rejections during normal use
(`YouTubeKeyRejected`, `OpenAiKeyRejected`: the tab says so with Open Settings; nothing retries).
Without a YouTube key, `DailyUploadsWorker` and feed sync skip quietly.
- **release and staging:** no key field in `BuildConfig`; `local.properties` is not read for a key.
  `verifyReleaseHasNoKey` (after `assembleRelease`) scans the APK for `AIza`, `sk-` and the
  `local.properties` values and fails if it finds any.
- **debug only:** `BuildConfig.DEV_YOUTUBE_KEY` from `local.properties`, provided through
  `src/debug/.../DevYouTubeKeyModule` (main code can't see it). Effective key = saved key, else
  the dev key, unless `dev_key_off` is set. Removing the YouTube key in Settings sets `dev_key_off`,
  so the no-key states show in debug; `DebugKeysReceiver` (`--es devkey on`) turns it back on.
  Settings shows "Developer key (debug build)" while it's in use.
- CI (GitHub Actions): no YouTube key. The repo is public, so CI builds with no key and the
  uploaded debug APK carries none.
  CI also runs gitleaks over the full history.
- `.githooks/pre-commit` blocks commits whose staged diff looks like a key or adds a secret file,
  and runs gitleaks when installed. Enable per clone: `git config core.hooksPath .githooks`.
- Release signing (Milestone 9): the release keystore lives outside the repo and is backed up by
  Aladin; `app/build.gradle.kts` reads its path and passwords from the git-ignored
  `keystore.properties`. Without that file a release build fails with a clear message. Losing the
  keystore means updates can no longer install over the app.
- No Google Cloud app restriction and no `X-Android-Package` / `X-Android-Cert` headers: with
  no key in the APK there is nothing to protect that way (dropped 4 Dec 2026). The guide asks each
  user to restrict their own key to the YouTube Data API v3.
- `.gitignore` must include `local.properties`, `*.jks`, `*.keystore`, `keystore.properties`,
  `/screenshots/`, build outputs.
- The OpenAI key is never in the build, tests, logs or git. Tests use a fake key string and
  `FakeOpenAiApi`; `OpenAiNetworkTest` checks the key never appears in errors or logs.
