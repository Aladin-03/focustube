# FocusTube milestones

Built in this order. Each milestone: plan -> approval -> build on a branch -> test on the
connected phone -> report -> Aladin tests -> merge to `main`. See `CLAUDE.md`.

Status: update this table as milestones finish.

| # | Milestone | Status |
| --- | --- | --- |
| 1 | Foundation | Done |
| 2 | Personas | Done |
| 3 | Classic search and player | Done |
| 4 | Library | Done |
| 5 | My channels | Done |
| 5.1 | Channel feed fix-up | Done |
| 6 | AI picks: For you | Done |
| 6.1 | AI picks: Roadmap | Done |
| 7 | AI search (with 7.1 fix-ups) | Done |
| 8 | Persona delete (home page moved to Later) | Done |
| 9 | Polish and release | Done |
| 10 | v1.1: content-judged picks, languages, Summarize, chapters | Done (v1.1.0, 14 Dec 2026) |

## 1. Foundation
**Scope:** Gradle project (version catalog, Kotlin, Compose, Hilt, KSP, Spotless/ktlint), app id
`dev.aladins.focustube`, the package structure from `ARCHITECTURE.md` (packages are created when
first used), design-system theme
(colours light/dark, bundled fonts, type, shapes, spacing), the core shared components that the
empty screens need (`FtTopBar`, `FtBottomBar`/rail, `EmptyState`, buttons), navigation with the
four tabs and placeholder screens, the Settings route, `.gitignore` with all secrets excluded,
`local.properties` key wiring into `BuildConfig`, and a GitHub Actions workflow that builds the
debug APK and runs unit tests on every push.
**Acceptance:**
- App installs and opens on the phone; four tabs switch; gear opens Settings placeholder.
- Light and dark themes both match `DESIGN.md` tokens (screenshots of each tab in both).
- No key or secret in the repo (`git log -p` shows none). Missing key gives a clear warning.
- `lintDebug`, `testDebugUnitTest` pass; a theme/token unit test or screenshot check exists.

## 2. Personas
**Scope:** Room database (the `persona` table; other tables arrive with the milestone that first
uses them; schema export on, CI schema check, migration test set-up), persona repository, screens 01-04, persona switcher in the top bar, start tab rule (goal -> Picks,
no goal -> My channels), current persona remembered across restarts.
**Acceptance:** first launch shows Welcome; create 3 personas; switch; edit; archive one; restore
it; force-stop and reopen: everything kept. DAO and repository tests pass.

## 3. Classic search and player
**Scope:** YouTube client, `QuotaTracker`, `AppError`, Classic search (screen 12) with region
sheet (13) and Videos/Shorts filter, saved searches, player (14, 15) with FocusTube end state,
LimitBanner (18), Settings: default regions + YouTube daily limit display + Archived personas link.
**Acceptance:** search, filter, open and watch a video and a Short; nothing plays next; same search
twice spends no units; simulated quota error shows the banner and keeps saved results.

## 4. Library
**Scope:** Watch later, History (screen 16), watched rule (`MarkWatchedUseCase`), Watch later
actions from player and lists.
**Acceptance:** save videos; watch past half -> appears in History as watched; swipe removes from
Watch later; per-persona separation verified.

## 5. My channels
**Scope:** Add channel (09) with persona checklist (replaced in 5.1), My channels feed and list (08), channel page
(10), `DailyUploadsWorker`, Check now.
**Acceptance:** follow channels in two personas; feed groups by day; daily worker runs (trigger it
manually with adb for the test); channel page sorts work.

## 5.1 Channel feed fix-up
Added 29 Nov 2026 after Aladin used Milestone 5. Branch `m5.1-channel-feed`.
**Scope:**
- Channel lists separate per persona: Add channel (09) adds to the current persona only (remove
  `PersonaChecklistSheet` and `setFollowers`); channel page (10) shows "Remove from / Add to
  [persona]" instead of "In: Guitar, General · Edit". The shared YouTube cache (`channel`,
  `channel_upload`, `video`) stays shared.
- Mark complete: `history.completed_at`, `MarkCompleteUseCase` / undo, button on Channels feed rows,
  channel page rows and in the player, "Completed" tag and "Undo complete" in History.
- Channel feed by section (08): goal-less = This week / This month / Last 6 months; goal = Best for
  your goal, then New. Collapsible sections, collapsed state saved per persona.
- OpenAI groundwork pulled forward from Milestone 6: encrypted OpenAI key in Settings with Test,
  `OpenAiDataSource`, `AppError.NoOpenAiKey`.
- Relevance: back catalog loading (up to 300 newest uploads per channel), `video_relevance` table,
  `ScoreChannelVideosUseCase` (scores per persona and goal, cached; re-scored when the goal
  changes), scoring of new uploads after each check, "Best for your goal" sort on the channel page.
- Room v5 with an auto-migration that keeps all data, plus a MigrationTest case for 4 -> 5.
**Acceptance:**
- Install the M5 build with channels in two personas, then this build over it: every persona's
  channels, Watch later and History are still there.
- Add a channel in persona A: persona B is unchanged. Add it to B too, remove it from A: B keeps it.
- Goal-less persona: three date sections, nothing older than 6 months, collapse one, force-stop,
  reopen: still collapsed.
- Goal persona with a key: Best for your goal (first) and New (below it) fill, with levels; change
  the goal and the ranking updates; no key: date sections plus the note, and no level meters.
- A Short in the player: Watch later, Complete and Channel are visible without scrolling (phone and
  tablet, portrait); the video keeps its shape.
- Mark complete on a feed row and in the player: gone from the feed at once, Undo works, shows in
  History as Completed, Undo complete brings it back. A video watched past half is not in the feed.
- YouTube units spent and OpenAI calls are reported (back catalog once per channel; no re-scoring
  on reopen).

## 6. AI picks: For you
Reshaped 29 Nov 2026: the Picks tab gets two views, For you (this milestone) and Roadmap (6.1).
Branch `m6-ai-picks`.
**Scope:**
- Picks tab shell: SegmentedTabs For you / Roadmap (Roadmap shows a "Coming next" EmptyState
  until 6.1), goal-less screen (06), no-key screen (19).
- `RefreshPicksUseCase` pipeline (OpenAI key and data source exist since 5.1): search phrases
  (4 new ones each Refresh, written from the previous batch's), gather, `FilterCandidatesUseCase`, rank up to 36, `ApplyNewVoiceQuotaUseCase`
  per page of 12, save as a `pick_batch`.
- For you screen (05): PickCards, status line, region chip, Refresh, "Show more" (next 12 from the
  saved batch, free), end-of-batch line, goal-changed note, LimitBanner.
- Hidden at once: watched, completed, thumbs down, hidden channels (one combined flow).
- Feedback: `feedback` and `hidden_channel` tables; thumbs on PickCards and in the player; options
  sheet (07); hidden channels section on the edit persona screen (03) with Unhide.
- Room v6 auto-migration (new tables only) and a MigrationTest case for 5 -> 6.
**Acceptance:**
- Upgrade from the 5.1 build keeps every persona's channels, scores, Watch later and History.
- With a key and a goal, Refresh gives 12 picks with reasons and levels, about 3 New voice.
- Show more adds 12 without spending YouTube units or OpenAI calls; after the batch ends, the
  end line shows.
- Reopen the tab and restart the app: same picks, nothing spent.
- Watch a pick past half, mark one complete, thumbs down one: each leaves the list at once.
  Refresh: none of them come back.
- Never show a channel: its picks go at once, it never returns, it is listed on the edit screen,
  Unhide works.
- Change regions: a Refresh runs with them. Change the goal: the out-of-date note shows.
- Without a key: screen 19. Goal-less persona: screen 06.
- Units and OpenAI tokens per Refresh are reported (target about 408 units, 2 OpenAI calls).
- Unit tests with fake data: filter, new-voice quota per page, hidden-at-once flow, batch paging.

## 6.1 AI picks: Roadmap
Added 29 Nov 2026. Branch `m6.1-roadmap`, after Milestone 6 is merged.
**Scope:**
- Roadmap view (screen 20): saved roadmaps list, topic box prefilled from the goal, region chip,
  Build roadmap.
- Roadmap detail (screen 21): stages as CollapsibleSections with "what you'll learn", 3 to 5
  alternative VideoRows each (reason, Watched / Completed tags, thumbs down), tick a stage Done,
  Refresh, delete with Undo.
- `BuildRoadmapUseCase`: OpenAI plans stages and one search phrase each, one `search.list` per
  stage (regions rotated), cached videos from the persona's channels added, filter (reuses
  `FilterCandidatesUseCase`), OpenAI assigns 3 to 5 per stage.
- `roadmap`, `roadmap_stage`, `roadmap_video` tables, Room v7, MigrationTest 6 -> 7.
**Acceptance:**
- "Learn linear regression" builds 3 to 5 stages in order, each with 3 to 5 different videos and
  reasons; no video in two stages.
- Add India to a roadmap's regions: it rebuilds using India. Building the same topic again opens
  the saved one, spending nothing.
- Watch later and Mark complete work on roadmap rows; a completed video stays with its tag.
- Thumbs down a roadmap video: it leaves its stage at once (Undo) and never comes back on Refresh.
- Too little quota left: the build doesn't start. A failed build keeps the old roadmap.
- Upgrade from the M6 build keeps picks, feedback, hidden channels, channels, Watch later and History.
- Tick a stage Done, force-stop, reopen: still done and collapsed. Watched videos stay with a tag.
- Refresh keeps Done ticks for stages with the same name. Delete with Undo works.
- Units and OpenAI tokens per build reported (target: about 305 to 510 units, 2 OpenAI calls).
  Opening a saved roadmap and restarting the app spend nothing.

## 7. AI search
Planned 1 Dec 2026. Branch `m7-ai-search`, after Milestone 6.1 is merged.
**Scope:**
- AI / Classic toggle on the Search tab, remembered per persona.
- AI search (screen 11): `SearchAiUseCase` (gather with the typed query in up to 2 regions, own-channel
  matches, filter, rank 15 with `RankSearchPrompt`), saved per search, Refresh, status line, region
  chip, goal-changed note, no-key state, LimitBanner and the 220-unit pre-check.
- Rows: VideoListItem with ReasonBox and LevelMeter, Your channel / New voice / Short tags, Watch
  later, Mark complete, ⋯ options sheet. Hidden-at-once flow.
- Separate recent lists for AI and Classic.
- Room v8 auto-migration (`search_cache.goal_hash`, `search_result.is_new_voice`), MigrationTest 7 -> 8.
- Test clean-up: instrumented tests delete the `test-prefs-*` files they create in the app's cache.
**Acceptance:**
- Upgrade from the 6.1 build keeps roadmaps, picks, feedback, hidden channels, channels, saved
  Classic searches, Watch later and History.
- In Guitar (with a goal and a key) "travis picking" gives up to 15 results with reasons and levels;
  a followed channel's matching upload shows "Your channel"; a few small creators show "New voice".
- In General (no goal) an AI search works and ranks by the query alone.
- The same AI search again, after leaving the tab and after a restart, spends no units and no
  OpenAI call. Refresh asks again.
- Mark complete, thumbs down (Guitar) and Never show a channel on AI results: each leaves at once,
  Undo works, Refresh doesn't bring them back. Watched past half leaves too.
- Change the goal: the out-of-date note shows. No key: AI mode shows the key screen and Classic works.
- Too little quota left: the AI search doesn't start; LimitBanner when the limit is reached. A failed
  AI search keeps the old results; Try again after a rank failure spends 0 units.
- Switch AI / Classic with a query: each mode's saved copy shows without spending.
- Classic search still works exactly as before (filter, More results, recents).
- After the on-device tests, no `test-prefs-*` files are left in the app's cache, and the key still works.
- Units and OpenAI tokens per AI search reported (target about 105 to 210 units, 1 OpenAI call).

### 7.1 AI search fix-ups
Added 3 Dec 2026, on the `m7-ai-search` branch before it merged.
- The "not enough quota" message is general (no "for a Refresh" on a new search).
- A network error clears itself once the phone is back online (and on the next search).
- A failed AI search doesn't move the region turn on; only a saved search does.

## 8. Persona delete
Added 3 Dec 2026. Branch `m8-home-and-delete`, after Milestone 7 is merged. Built, tested and
merged 3 Dec 2026. The home page changes were moved to "Later" (Aladin will describe them after
using the app).
**Scope:**
- **Delete an archived persona for good:** Delete next to Restore on Archived personas (04),
  confirm dialog, `DeletePersonaUseCase` removing all of that persona's rows in one transaction,
  plus its `AppPreferences` keys and in-memory caches (see REQUIREMENTS "Personas" and
  ARCHITECTURE "Data model").
**Acceptance:**
- Archive a test persona with channels, Watch later, History, a thumbs down, a hidden channel,
  For you picks, a roadmap and saved searches. Delete it from Archived: the dialog shows; Cancel
  keeps it; Delete for good removes it and the snackbar shows. Deleting while that persona's
  For you Refresh runs: the dialog shows "Deleting…" until the Refresh ends, then it's gone; no crash.
- Afterwards no row in any table carries its id, and its `AppPreferences` keys are gone.
- Every other persona's channels, Watch later, History, feedback, picks, roadmaps and searches are
  exactly as before (row counts compared before and after). A channel or video that another
  persona also uses is still there.
- A new persona can use the deleted persona's name. Force-stop and reopen: still gone, no crash.
- Active personas show no Delete (archive first). The Settings link to Archived shows the same list.

## 9. Polish and release
Planned 3 Dec 2026. Branch `m9-polish-release`, after Milestone 8 is merged. Built, tested and
merged 5 Dec 2026; released as `v1.0.0` (GitHub Release). Aladin's phone moved to the release build.
**Scope:**
- **Small fixes:**
  - For you Refresh moves the region turn before searching, so a failed Refresh still moves it.
    Move it only when the batch is saved, as AI search and roadmaps do.
  - Where a screen shows the quota title and message on one line it repeats itself ("Not enough
    left today. Not enough of today's YouTube limit left. …"). Make it read once.
  - A roadmap topic that ends in a level ("Learn blues guitar licks. Beginner.") fails with
    "Couldn't read OpenAI's answer": OpenAI plans fewer than 3 stages and the build rejects it.
    A narrow or level-bound topic must still build (fewer stages accepted, or the prompt asks for
    stages within that level), and a real "too few stages" case gets its own clear message, not
    "Couldn't read OpenAI's answer".
  - Upgrade the Compose BOM to the newest stable (2026.12.00 or later), clearing the lint warning.
- **Empty and error states everywhere:** every screen has a designed empty state, a loading state
  and an error state (offline, quota, no key, OpenAI errors), using `EmptyState`, `InfoBox`,
  `LimitBanner` and the shared error text. No blank screens, no raw exception text.
- **Tablet layout:** navigation rail from 600 dp, content centred at `contentMaxWidth` (built and
  checked at stop 1; from 5 Dec 2026 walks are on the phone only).
- **Accessibility:** content descriptions on every icon button and on any thumbnail that is a
  control on its own (thumbnails inside a row that already reads the title stay decorative, so
  TalkBack doesn't read the title twice), touch targets at least 48 dp, contrast checked in light and dark (WCAG AA), font scale 200% doesn't break layouts.
- **Performance:** cold start, list scrolling (Baseline Profile if it helps), no work on the main
  thread, image sizes, R8 for the release build with the rules Retrofit, kotlinx.serialization,
  Room, Hilt and Tink need.
- **Bring your own YouTube key and key onboarding** (added 4 Dec 2026, replaces the Google Cloud
  key restriction and the X-Android headers): no key in the release APK; YouTube key in Settings
  next to the OpenAI key (encrypted, tested on save); the keys welcome screen on first open (22);
  "How to get it" guides for both keys (23); the missing-key screen (19) on every tab that needs a
  key, with How to get it / Add key. `AppSignature` and the header code from stop 1 are removed.
- **Release:** a release keystore created outside the repo and backed up by Aladin off the Mac,
  signing config read from a git-ignored `keystore.properties`, version name and code scheme, a
  signed release APK with no key inside, a safe way to move Aladin's phone from the debug build to
  the release build without losing data, and a GitHub release with the APK.
**Acceptance:**
- The four small fixes work (For you turn unchanged after a failed Refresh; quota line reads once;
  "Learn blues guitar licks. Beginner." builds a roadmap; Compose BOM upgraded, lint clean).
- Every screen's empty, loading and error states checked by hand in light and dark (screenshots).
- TalkBack can reach and name every control on the main screens; font scale 200% works.
- The release APK (R8 on) runs every main flow with no crash: For you, roadmap, AI and Classic
  search, channels, player, Library, Settings, persona delete.
- A fresh install of the release build shows the keys welcome screen; closing it leads to persona
  creation; with no keys, Channels, Search and Picks show the missing-key screen and Library works.
  How to get it opens the guide; Add key opens Settings at that key. A wrong key is caught on save.
  With a pasted YouTube key, Channels and Classic search work; with both keys, Picks and AI search work.
- The release APK contains no YouTube or OpenAI key (searched for `AIza` and `sk-`).
- Aladin's phone ends up on the release build with all personas, channels, Watch later, History,
  picks, roadmaps and searches intact (both keys typed again afterwards; say so first).
- The release APK installs on a second phone. A GitHub release `v1.0.0` has the APK attached and
  no secret in the repo or the release.

## 10. v1.1: Content-judged picks, languages, Summarize
Planned 14 Dec 2026 (outline for Aladin's review; no prompt yet). Branch `m10-v1.1`, from `main`
at v1.0.0. Released as `v1.1.0`. Phone only, 100% text size. Backup moves to v1.2.
Room v9 (auto-migration: 3 new tables, new columns with defaults, the search key index), with a
MigrationTest case for 8 -> 9.

**Stop 1: Caption reader proof (decides whether we go on)**
- Check youtube-transcript-api's current source for the route, then build `CaptionReader`,
  `PickCaptionTrackUseCase`, `TrimCaptionsUseCase`, `video_caption` and Room v9.
- A debug-only receiver reads a list of video ids on the phone and prints a table (no text):
  found / none / blocked, manual or auto, language, words, milliseconds.
- Walk: about 30 real videos picked to cover English, Hindi, Urdu, Hinglish, Spanish, Shorts,
  music with no captions and a live replay. Report the success rate and speed.
- **Gate:** a video counts against the reader only when YouTube lists a caption track for it but
  the text can't be fetched or parsed, or the request is blocked (`contentDetails.caption` misses
  auto captions, so it isn't the measure; videos with no tracks don't count). If fewer than about
  7 in 10 of the counted videos are read, or one read takes more than about 2 s, stop and discuss
  (the fallback route is description-only judging).
- Unit tests with saved sample answers (manual, auto, none, blocked, empty body, 429).

**Stop 2: Judge content in For you, Roadmap and AI search**
- `JudgeContentUseCase`, `JudgeContentPrompt`, `content_score`, `CaptionBudget` (15 per build,
  25 per 10 min, 2 at a time, probe every 30 min after a block, description fallback), the For
  you flow (judge first 16, Show more judges the next 12), the roadmap flow (6 per stage by title,
  captions for the top 4, judged against the
  stage and its level, keep 3 to 5), the AI search flow (rank 20, judge 20, keep 15), clickbait cap,
  "Ranked by title" note, status line, step-by-step `BuildProgress` on all three (and Show more), persona delete covers `content_score`.
- Walk (Guitar, then a throwaway persona): Refresh shows reasons that mention what is said in the
  video; at least one known clickbait-style title is dropped or ranked low; Show more takes a few
  seconds and spends 0 units; reopen and restart spend nothing; with captions forced to fail
  (debug switch) every video is still judged from its description, the progress card says
  "Captions paused by YouTube, using descriptions", and no card says "Ranked by title"; with
  OpenAI judging forced to fail the list matches title ranking and every new card says "Ranked by
  title". A Refresh, a roadmap build and an AI search run back to back within 10 minutes never
  get a 429 (caption downloads per run and per 10 minutes reported). A block, real or simulated,
  is probed again after 30 minutes and captions come back on. Roadmap "Learn blues guitar licks": every stage's videos
  match that stage's level (no advanced video under Beginner), reasons name what the video
  teaches, and the build finishes in under about 30 s. During every run the progress card ticks
  through its steps with live counts ("Reading captions 8 of 15"), light and dark screenshots. Units unchanged (about 408 per Refresh,
  305 to 510 per roadmap); OpenAI calls and tokens per Refresh, Show more, roadmap build and AI
  search reported.

**Stop 3: Content languages** (plus two stop 2 fixes: the caption block state saved across
restarts, and a thin For you Refresh topped up to 12 without clickbait)
- Language chip + sheet (24) on For you, Roadmap (20, 21) and AI search, `ContentLanguages`, per-language search with `relevanceLanguage`,
  language countries (IN, PK for Hindi · Urdu), `DetectLanguageUseCase`, language tags, saved
  batches and searches keyed by languages, remembered choice per persona.
- Walk: For you with English + Hindi · Urdu gives a mix with HI / HI+EN tags and Indian or
  Pakistani creators even though the persona's regions don't include them; English only shows no
  tags and matches stop 2; switching back to a saved choice spends nothing; restart remembers the
  choice. AI search "guitar chords" in Hindi · Urdu only shows Hindi or Urdu videos (Hinglish allowed).
  A roadmap built in Hindi · Urdu keeps that choice; changing it on the roadmap rebuilds it.
  Units per Refresh still about 408; AI search per group as planned.
- **Done 14 Dec 2026**, with these fix-ups after the walk: the judge gives no language when a
  description doesn't make it clear; videos whose YouTube audio language wasn't chosen are dropped
  before ranking; a non-English AI search also searches the query written in that language; English
  only never drops by language; unclear-language videos rank after confirmed ones when English
  isn't chosen; a roadmap stage has at most 2 Shorts and 2 videos per channel.

**Stop 4: Summarize and chapters, then release v1.1.0**
- Summarize button and sheet (25), `SummarizeVideoUseCase`, `video_summary`.
- Chapters card in the player (26), `ParseChaptersUseCase` (shared with the description fallback),
  tap to jump.
- Walk: summarize an English video, a Hindi video, a Short and a video with no captions (source
  line says description); second open is instant; no key shows the missing-key screen; offline
  shows Try again. Chapters: a video with chapters shows the card; tapping a chapter jumps there
  and plays; the playing chapter is highlighted; a video without chapters shows no card.
- Staging: run once on the staging build (R8) before the release APK.
- Release: version 1.1.0, upgrade test from the v1.0.0 release build on the phone keeps every
  persona, channel, Watch later, History, pick, roadmap and search (install over, never
  uninstall), `verifyReleaseHasNoKey`, signed APK, tag and GitHub Release only on Aladin's go
  (`RELEASING.md`).
- **Done 14 Dec 2026**, released as v1.1.0. Walk fix-ups: "Captions paused by YouTube" shows only
  when YouTube held captions back; the OpenAI key texts name Summarize. YouTube's caption block was
  still on, so every walk summary came from the description. On-device tests: call counts by type
  (the judge's calls), and a blank `KeepInFrontActivity` kept open for every test against the
  phone's app freezer; 88 of 88 pass. Staging walked in part (Aladin's call). Upgrade of the real
  app from v1.0.0: backup with the v1.0.0 `releaseMove`, `install -r`, all 19 old tables kept their
  row counts, database 8 -> 9, keys kept.

**Acceptance (whole milestone):** the four walks above pass; `lintDebug` and
`testDebugUnitTest` pass; on-device tests run with `am instrument` (never uninstalling); the 8 -> 9
MigrationTest passes; the persona-tables test includes `content_score`; no key in any commit.

## Later (not planned yet)
- **Home page changes:** Aladin will describe them after using the app. They get their own plan.
- v1.2: Backup export / import to a file (moved from v1.1 on 14 Dec 2026).
- **Picture guides:** screenshots in the two "How to get it" guides (cropped, nothing private
  showing). v1 ships them as text only.
- Siblings / parent PIN, landing page.
- A sync backend, likely Firebase (also crash reports and analytics).
