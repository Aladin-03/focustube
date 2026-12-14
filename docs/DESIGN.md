# FocusTube design

Approved by Aladin on 27 Nov 2026. Aladin plans some changes to the home screen later
(see MILESTONES "Later"); build what is here until then.

Direction: calm and quiet. Pine green on soft paper, like a well-kept notebook. No red, no badges,
no counters. The one accent marks what the user chose to focus on.

## Colour tokens

Put these in `core/designsystem/theme/Color.kt` and map them onto a Material 3 `ColorScheme`
plus a small `FocusTubeColors` extension for tokens Material doesn't have. Feature code uses
tokens only, never hex values.

| Token | Light | Dark | Used for |
| --- | --- | --- | --- |
| paper (background) | `#F4F5F1` | `#0E1412` | Screen background |
| surface | `#FFFFFF` | `#161E1B` | Bottom bar, cards (every video card), inputs, sheets |
| surface2 | `#EBEEE8` | `#1E2824` | Segmented control track, icon buttons, info boxes, Short tag |
| line (outline) | `#DCE0D9` | `#2A3531` | Borders, dividers |
| ink (onBackground) | `#16201C` | `#E5ECE8` | Main text |
| muted (onSurfaceVariant) | `#5B6761` | `#9BA9A2` | Meta text, inactive icons |
| pine (primary) | `#1E6B58` | `#6CCBAE` | Accent, buttons, active tab, level meter |
| onPine (onPrimary) | `#FFFFFF` | `#08221A` | Text on primary buttons |
| pineSoft (primaryContainer) | `#DCEDE5` | `#1B3A31` | Active tab pill, persona avatar, "Your channel" tag |
| amberSoft | `#F8E9D2` | `#3A2B14` | "New voice" tag, daily-limit banner background |
| amberInk | `#6B3D06` | `#F2C88C` | Text on amberSoft (tag text can use `#8A4E08` in light) |
| meterOff | `#C9D6CF` | `#34433D` | Unfilled bars of the level meter |
| videoScrim | `rgba(14,20,18,0.8)` | same | Duration badge on thumbnails |

Field errors (text, border, over-limit counter) use amberInk, not red. Material's error slots map
to amberInk / amberSoft.

Theme follows the system light/dark setting.

## Typography

Bundle the fonts as resources (all are on Google Fonts under the SIL Open Font License).

| Style | Font | Size / weight | Used for |
| --- | --- | --- | --- |
| screenTitle | Schibsted Grotesk | 24 sp / 600, letter-spacing -0.02em | Persona name in top bar, screen titles |
| displayTitle | Schibsted Grotesk | 32 sp / 600 | Welcome heading |
| section | Schibsted Grotesk | 20 sp / 600 | "Today's picks", day headers (15 sp) |
| videoTitle | Inter | 16 sp / 600 (14 sp in rows) | Video titles |
| body | Inter | 14 sp / 400, line height 1.45 | AI reasons, descriptions |
| meta | Inter | 13 sp / 400, muted | Channel, views, date |
| label | Inter | 12 sp / 500-600 | Tab labels, chips |
| mono | JetBrains Mono | 11-12 sp / 500, letter-spacing 0.04em, uppercase for status lines | Durations, "12 PICKS · SAVED 3 H AGO", "CHECKED TODAY 08:10" |

## Shape and spacing

- Thumbnails: 16 dp corners (large), 12 dp (rows). Cards (video cards included) and settings groups: 18 dp. Sheets: 18 dp top corners.
- Chips, buttons, tabs pills, search field: fully rounded.
- Touch targets at least 48 dp (Milestone 9). Spacing on a 4 dp grid; screen side padding 16-20 dp.
- Primary button height 56 dp (onboarding) / 48 dp elsewhere.

## Shared components (`core/designsystem/components`)

Build each once, use everywhere.

| Component | Description |
| --- | --- |
| `FtTopBar` | Persona avatar (letter in pineSoft circle) + name + chevron as a button; right slot for an action (gear, add). |
| `FtBottomBar` / `FtNavRail` | Four tabs: Picks (sparkle), Channels (screen), Search (magnifier), Library (bookmark). Active = icon inside a pineSoft pill + ink bold label. Rail on wide screens. |
| `PrimaryButton`, `SecondaryButton` | Filled pine / outlined line. Fully rounded. |
| `RegionChip` | Globe icon + "US, UK, DE +4". Opens the region sheet. |
| `BuildProgress` (v1.1) | Shown while a For you Refresh, a roadmap build or an AI search runs (and on Show more while it reads), in place of the cards / rows, above the saved ones when there are saved ones. A surface card with the steps as a short checklist: done steps get a pine check, the current one a small spinner and its live count, later ones muted. Steps: "Writing searches" (For you) or "Planning stages" (Roadmap), "Searching YouTube" ("2 of 4"), "Checking channels and numbers", "Choosing by title", "Reading captions" ("8 of 15"; when blocked: "Captions paused by YouTube, using descriptions", no spinner) and "Judging the content" ("2 of 4 groups"). A thin determinate progress bar under the reading step. Steps a run doesn't use are left out (AI search has no planning step). Screen readers hear the current step when it changes (polite live region), not every count. |
| `LanguageChip` (v1.1) | Same shape as RegionChip, with a language (translate) icon + "EN" / "EN, HI·UR". Sits right of the RegionChip on For you, Roadmap (20, 21) and AI search. Opens the language sheet (24). Accessibility label "Content languages: English, Hindi and Urdu". |
| `SegmentedTabs` | Two options in a surface2 track; selected option on surface with a light shadow. In dark theme the selected option also gets a 1 dp muted (`#9BA9A2`) outline, because surface alone is too close to the track (needs 3:1 for non-text UI; checked in ContrastTest). Used for Feed / Channels, Watch later / History, AI / Classic, For you / Roadmap. |
| `LevelMeter` | Three small rising bars (4×7, 4×10, 4×13 dp) + level word. Filled bars in pine, the rest meterOff. Beginner = 1, Intermediate = 2, Advanced = 3. Shown on goal-scored rows in the Channels feed (New and Best for your goal) and on the channel page. `core/ui/VideoLevelMeter` maps a video's level to it. |
| `Tag` | Small uppercase label, 6 dp corners: "New voice" (amber), "Short" (surface2 / muted), "Your channel" (pineSoft / pine), "Coming later". "Watched" (pineSoft / pine) marks a watched video in the Library. "Completed" (pineSoft / pine) marks a video the user marked complete. Language tags (v1.1): "EN", "HI", "UR", "HI+EN" (surface2 / muted, mono), only when 2+ languages are chosen. |
| `Thumbnail` | Rounded image with duration badge (mono, videoScrim) and optional progress bar (pine) along the bottom. |
| `PickCard` | One `VideoCard`: large 16:9 thumbnail (16 dp corners, inset by the card padding), title (+ New voice tag), meta, the reason (LevelMeter + one line, straight on the card), action row (48 dp buttons reaching the card edge so their icons line up with the 12 dp padding): thumbs up, thumbs down, "Later", more (⋯). Thumbs up given = filled pine icon (accessibility state "Selected"). |
| `VideoCard` | The card every video sits in, so its thumbnail, text, reason and actions read as one unit: surface (`#FFFFFF` on paper in light, `#161E1B` on `#0E1412` in dark), 18 dp corners, inner padding 12 dp on picks and 10 dp on rows (so row text keeps its width at 200%), no shadow, no border; clipped so ripples stay inside. Only PickCard and VideoRow use it. |
| `VideoRow` | One `VideoCard`: 136×77 dp thumbnail (12 dp corners) left, title (2 lines, ellipsis) / meta / tags right, optional trailing buttons (48 dp touch, 4 dp from the card edge; never make the row taller than the thumbnail) and an optional `below` part (reason and ⋯) inside the same card. Cards keep the 16 dp screen margins, with 8 dp between cards. Tapping the thumbnail and text part opens the video. Used in channels, search, roadmap, library. |
| `ReasonBox` | Optional LevelMeter + one-line reason (ink, body). No box or tint of its own: it sits straight on the video card, so the card is the only container. v1.1: a video that was not read shows a small muted meta line under the reason, "Ranked by title" (no icon, no colour). |
| `StatusLine` | Mono uppercase muted line ("SAVED 3 H AGO") + optional Refresh icon button. |
| `LimitBanner` | amberSoft box, clock icon, title + explanation. |
| `EmptyState` | Illustration block, title, text, primary button, optional text link. |
| `SettingsGroup` / `SettingsRow` | Rounded surface group with mono section label above; rows with value + chevron. |
| `OptionsSheet` | Bottom sheet for pick options. (The add-to-personas checklist is gone since 5.1: each persona has its own channel list.) |
| `CollapsibleSection` | Section header (section style title + chevron up/down) that collapses its rows. Heading semantics, state "Expanded" / "Collapsed". Used for the Channels feed sections and roadmap stages. Optional `leading` slot (the roadmap's Done check), `subtitle` line ("what you'll learn") and `isMuted` (a done stage's title in muted); without them it looks exactly as in the feed. |
| `InfoBox` | surface2 box with an info icon and text, optional text action ("Open Settings"). |
| `TogglePill` | Outlined pill with icon + label that fills pineSoft when on. The player's Watch later and Complete buttons. |
| `VideoListItem` (`core/ui`) | A VideoRow with the Watch later bookmark (and Mark complete under it), Short / Completed tags and progress. Optional for roadmap rows: "Watched" and "New voice" tags, a `below` slot (the ReasonBox) and ⋯ (`onMore`) beside it, inside the row's card. |
| `MarkCompleteButton` (`core/ui`) | Outlined check circle (not complete) / filled pine check circle (complete), 48 dp touch target. Sits under the Watch later bookmark at the end of feed and channel-page rows; the two stack vertically, centred on the thumbnail height. |

Watch later toggle: an outlined bookmark (not saved) / filled pine bookmark (saved) at the end of search rows; in the player a pill "Watch later" button that turns pineSoft when saved.

Icons: simple 2 dp stroke line icons (Material Symbols Rounded outlined is fine). No emoji in UI.
Top-bar action icons (Settings gear, Back arrow) use ink (`onBackground`), not muted.
Inactive tab icons use muted.

## Screens

The approved wireframes number the screens; keep these names in code.

| # | Screen | Key content |
| --- | --- | --- |
| 01 | Welcome / create first persona | Logo mark, "Who is this feed for?", name field, optional goal field, info box ("With a goal, FocusTube picks videos for you and says why..."), Create persona button. |
| 02 | Personas | Persona cards (current one outlined), + New persona, Archived (n) link. |
| 03 | Create / edit persona | Name, goal, hidden channels (channel rows with an Unhide text button, Undo snackbar; section hidden when empty), Archive persona (with "keeps everything" note). |
| 04 | Archived personas | List with Restore and, next to it, a Delete text button (muted ink, never red). Delete opens the shared ConfirmDialog (also used by "Clear history"): title "Delete [name] for good?", body "Its channels, Watch later, History, picks, roadmaps, searches and feedback are removed from this phone. This can't be undone.", buttons Cancel / Delete for good. While the delete waits for the persona's running work, the dialog stays open and the confirm button shows a "Deleting…" progress state (Cancel disabled). After deleting: the dialog closes, the row goes, snackbar "[name] deleted" (no Undo). Empty list: EmptyState "No archived personas". (Delete added in Milestone 8.) |
| 05 | Picks, For you | Top bar, SegmentedTabs For you / Roadmap, goal line, "Today's picks" + status line ("12 PICKS · SAVED 3 H AGO" / "FINDING PICKS…" / "READING THE VIDEOS…" (v1.1), with BuildProgress below while it runs), region chip, language chip (v1.1), refresh button, PickCards, then a "Show more" SecondaryButton (next 12 from the saved batch) or the end line "That's all for this batch. Refresh for new picks." Goal changed: InfoBox "Your goal changed. Refresh for new picks." above the cards. First visit with no batch: EmptyState "Find picks for your goal" + Find picks button. |
| 06 | Picks, no goal | EmptyState "No picks without a goal" + Add a goal / Search instead. No For you / Roadmap tabs. |
| 07 | Pick options sheet | Save to watch later, Not for my goal (same as thumbs down), Never show [channel], Add [channel] to My channels (or "In My channels" when followed). Also opened from the ⋯ on roadmap rows. |
| 08 | Channels | Top bar with + (add channel), SegmentedTabs Feed / Channels (n), "CHECKED TODAY 08:10" + Check now (the status line says "LOADING OLDER UPLOADS…" / "SORTING BY YOUR GOAL…" while that runs). Feed: CollapsibleSections of VideoRows, each row with Watch later and Mark complete. No goal: This week / This month / Last 6 months. Goal and key: Best for your goal first (rows with LevelMeter, "Show more" after 20), then New (rows with LevelMeter). Goal without key: InfoBox "Add your OpenAI key to sort these by your goal" + Open Settings above the date sections; no LevelMeters. |
| 09 | Add channel | Search field, channel rows with "Add" (adds to the current persona; accessibility label "Add [channel] to [persona]") or "Added". No persona sheet. |
| 10 | Channel page | Avatar, name, subscribers, video count, "Remove from [persona]" text button or "Add to [persona]" outlined button (Undo snackbar after removing), sort chips Newest / Popular / Best for your goal (third chip only when the persona has a goal, follows the channel and a key is saved), uploads with Watch later and Mark complete; completed uploads stay with a Completed tag. |
| 11 | AI search | Rounded search field with persona avatar, AI / Classic toggle (SegmentedTabs, remembered per persona), region chip, status line ("15 RESULTS · SAVED 3 H AGO" + Refresh; "SEARCHING…", "RANKING…", then "READING THE VIDEOS…" (v1.1) while running, with BuildProgress), language chip next to the region chip (v1.1). Rows: VideoListItem with a ReasonBox (LevelMeter + one-line reason) below, Your channel / New voice / Short / Completed tags, Watch later bookmark and MarkCompleteButton stacked, ⋯ (options sheet 07; "Not for my goal" only with a goal). No More results. Before a search: "RECENT AI SEARCHES" list. Goal changed: InfoBox "Your goal changed. Refresh for new results." No key: EmptyState "Add your OpenAI key" + Open Settings / Use Classic search below the toggle. No usable results: "No good matches. Try other words." Errors / limit: InfoBox with Try again / LimitBanner. |
| 12 | Classic search | Same layout, plain results. Filter chips All · Videos · Shorts (default All); filtering uses saved results and costs nothing. Shorts carry a "Short" tag in All. |
| 13 | Region filter sheet | Country checkboxes, + Add a country, Reset to defaults, Apply. |
| 14 | Player | Back, "Watching as [persona]" chip, 16:9 player, title, channel row + Channel button, actions (for a persona with a goal: icon-only ThumbButtons "Helpful" and "Not for my goal" first; then Watch later and Complete TogglePills and Channel, wrapping onto a second line when needed; a Short's player shrinks so all of them stay on screen), description card, end mark "That's it. Nothing plays next." v1.1: a Summarize action after Channel, opening the summary sheet (25), and a Chapters card (26) between the actions and the description when the video has chapters. |
| 15 | Player, Short | Same screen with a tall 9:16 video, at most 560 dp tall and shrunk further when needed so the title, meta and actions (Watch later, Complete, Channel) are on screen without scrolling (phone and tablet, portrait). |
| 16 | Library | SegmentedTabs Watch later (n) / History. Watch later: "4 VIDEOS · 1 H 12 MIN" status line, newest first. History: day headers (Today, Yesterday, "Mon 24 Nov"), newest first, "Clear history" (asks first, no Undo). Rows: VideoRow cards with progress bar and a "Watched" tag or "Stopped at 6:50"; a completed video also shows a "Completed" tag and an "Undo complete" text button. Swipe left to remove (the card slides off a surface2 background with a delete icon) with an Undo snackbar. |
| 17 | Settings | Keys group (M9): YouTube key row and OpenAI key row, each "Saved" / "Not set", opening the same key sheet (masked field, Save and test, Remove key, "How to get it" link) with status "Key works" or the error; a Test row per key, Videos group (default regions, YouTube daily limit with progress bar and reset time), Personas group (Archived, Backup "Coming later"), version footer. |
| 18 | Daily limit reached | LimitBanner on top of the saved content; refresh greyed out. |
| 19 | Missing key (M9: YouTube or OpenAI) | EmptyState "You haven't added your YouTube key" / "...your OpenAI key" / "...your YouTube and OpenAI keys", one line on what it unlocks ("Channels and Search need it." / "AI picks, AI search and Summarize need it."), PrimaryButton "Add key" (opens Settings at that key) and SecondaryButton "How to get it" (opens the guide, 23). AI search adds a "Use Classic search" text button when only OpenAI is missing. Shown on Channels, Search and Picks (under the For you / Roadmap tabs), and in the Summarize sheet. One shared component, the key passed in. |
| 24 | Language sheet (v1.1) | Bottom sheet like the region sheet (13): title "Content languages", one line "Results mix the languages you pick.", checkboxes English, Hindi · Urdu, Spanish, then languages added before, "+ Add a language" (searchable list), Apply. At least one must stay on (Apply disabled with none). Applying a new choice starts a Refresh (For you), sets the next build's languages (20) or rebuilds the roadmap (21), or reruns the search (AI search). |
| 25 | Summary sheet (v1.1) | Opened by a "Summarize" TogglePill-style button in the player actions (after Channel). Bottom sheet: title "Summary", the video title in meta, 4 to 6 bullet points (body), a LevelMeter line "For: beginners", then a mono source line "FROM THE CAPTIONS" / "FROM THE DESCRIPTION (NO CAPTIONS)". While working: "READING THE VIDEO…" status line with a progress indicator. No key: the missing-key screen for OpenAI inside the sheet. Error: InfoBox with Try again. |
| 26 | Chapters card (v1.1, in the player) | A surface card "Chapters" (section style) with "6 CHAPTERS" in mono meta, collapsible (open by default, collapsed state remembered app-wide). Rows: mono timestamp (muted) + chapter title (body, 1 line, ellipsis), 48 dp tall, whole row tappable (accessibility label "Jump to [title], [time]"). The playing chapter: pine timestamp and title, a 3 dp pine bar on the left. Tapping seeks and plays. Not shown when there are no chapters. |
| 22 | Keys welcome (M9) | First open only, before 01. Close (X) top right. Logo mark, "Two keys, your own" heading, short intro ("FocusTube talks to YouTube and OpenAI with your own keys. They stay on this phone."). Two cards: **YouTube key** ("Needed for Channels and Search. Free.") and **OpenAI key** ("Optional. Unlocks AI picks, AI search and Summarize. Costs a few cents a day."), each with a masked paste field, "Save and test" and a "How to get it" text button; a saved key shows "Key works". Bottom: PrimaryButton "Continue" (same as close). Closing leads to 01. |
| 23 | How to get a key (M9) | Full-screen route per key. Title "Get a YouTube key" / "Get an OpenAI key", numbered text steps (no pictures in v1; some steps have an "Open this page" link), a PrimaryButton "Open Google Cloud" / "Open OpenAI" (opens the browser), a cost note in an InfoBox, and at the end "Paste your key" which opens the key sheet. |
| 20 | Picks, Roadmap (6.1) | SegmentedTabs on Roadmap. Search-style topic field prefilled with the goal (up to 300 characters), region chip, language chip (v1.1), "Build roadmap" PrimaryButton. Below: "YOUR ROADMAPS" mono label and rows (topic, "2 OF 5 STAGES DONE · SAVED 2 D AGO", chevron), newest first. While building: status line "PLANNING STAGES…", "FINDING VIDEOS…", then "READING THE VIDEOS…" (v1.1), with BuildProgress showing each step. Empty list: short InfoBox "A roadmap splits a topic into stages, each with a few videos to choose from." The region chip changes only the next build's regions. Building a topic that already has a roadmap opens it; with other regions chosen, a snackbar says "You already have this roadmap. Change its regions here." A finished new build opens by itself. Deleting a roadmap returns here with "Roadmap deleted · Undo". |
| 21 | Roadmap detail (6.1) | Back, topic as screen title, region chip, language chip (v1.1; changing it rebuilds), status line "SAVED 2 D AGO" + Refresh, ⋯ menu with Delete roadmap. Stages in order as CollapsibleSections: leading Done check (outlined circle / filled pine check, 48 dp), stage name ("Beginner") in section style, "what you'll learn" line in meta below. Rows: VideoRow with ReasonBox (one-line reason, no LevelMeter: the stage is the level), Watched / Completed / New voice / Short tags, Watch later bookmark and MarkCompleteButton stacked as in the Channels feed, and ⋯ (options sheet 07). A stage with no videos shows "No good videos found for this stage. Refresh to try again." in meta. Errors and the daily limit: InfoBox / LimitBanner as on For you. Done stage collapses and its title turns muted. Footer note "Pick any one video per stage. The others cover the same step." |

Sample content used in the design: personas Guitar ("Learn fingerstyle guitar. I'm a beginner."),
Cooking, General; channels Fingerstyle Fred, Ana Plays, Strum School, Lena Strings.
Use these for previews and fake data, never for real defaults.

## Copy style

Plain, short, friendly. Name things as the user sees them. Errors say what happened and what to
do. No exclamation marks, no emoji.
