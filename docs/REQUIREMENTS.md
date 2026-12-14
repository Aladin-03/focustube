# FocusTube requirements

Signed off by Aladin on 26 Nov 2026, with decisions added on 27 and 29 Nov 2026 (Picks reshaped
into For you and Roadmap on 29 Nov 2026; v1.1 scope added 14 Dec 2026). This is the source of
truth for behaviour. If code and this file disagree, ask.

## Who it's for

Aladin, Aladin's sister, friends and family. Installed from an APK, never published. Phones and
Aladin's tablet. No Google sign-in. Nothing syncs back to YouTube.

## v1 scope

### Personas
- First launch shows the keys welcome screen (see "Keys"), then asks you to create a persona: a name plus an optional goal
  (e.g. "Learn fingerstyle guitar. I'm a beginner.").
- Unlimited personas. Switch by tapping the persona name in the top bar.
- **Archive** a persona to put it away; it keeps its channels, Watch later and history.
  An Archived list (from the Personas screen and Settings) lets you restore it, or **delete it
  for good** (Milestone 8, decided 3 Dec 2026; this replaces the old "no hard delete" rule).
  - Delete is offered only on archived personas, next to Restore. To delete an active persona,
    archive it first.
  - Delete always asks first: "Delete [name] for good?" with "Its channels, Watch later, History,
    picks, roadmaps, searches and feedback are removed from this phone. This can't be undone."
    and the buttons Cancel / Delete for good. There is no Undo.
  - Deleting removes everything that belongs to that persona. YouTube data that other personas
    still use (videos, channels) stays; data nobody uses any more is cleaned up by the usual
    30-day rule. Other personas never change.
  - Its name is free again for a new persona.
  - The last active persona can't be archived ("You need at least one persona").
  - Archiving the current persona switches to the oldest remaining active persona and opens its
    start tab. Restoring does not switch persona.
  - Active persona names are unique (ignoring case). If a restored persona's name is taken, it
    gets a number: "Guitar 2". (Decided 27 Nov 2026.)
- Name up to 30 characters, goal up to 300. Personas are listed in creation order.
- Edit name and goal. Edit screen also lists the persona's hidden channels, which can be unhidden.
- A persona **with a goal** gets AI picks and opens on the Picks tab.
- A persona **without a goal** (e.g. "General") has no AI picks, still has both searches and
  My channels, and opens on the My channels tab. Its Picks tab invites you to add a goal.

### Navigation
- Four bottom tabs per persona: **Picks, Channels, Search, Library**.
- Top bar: persona switcher (left), Settings gear (right).
- On wide screens (tablet), the bottom tabs become a navigation rail on the left side and
  content stays at a comfortable phone-like width.

### Picks tab (personas with a goal)
Reshaped on 29 Nov 2026. The Picks tab has two views, switched with SegmentedTabs at the top:
**For you** (default) and **Roadmap**. Both need a goal, a YouTube key and an OpenAI key. Without a
key both show the missing-key screen (19); a goal-less persona sees the "No picks without a goal"
screen (06) instead of the tabs.

#### For you (Milestone 6)
- Picks from the persona's goal. Each shows a one-line reason and a level: beginner, intermediate
  or advanced.
- **12 picks are shown at a time.** One Refresh gathers and ranks a batch of up to 36. "Show more"
  adds the next 12 from that same batch: no YouTube units and no OpenAI call. When the batch is
  used up, "Show more" is replaced by "That's all for this batch. Refresh for new picks."
- About 3 of every 12 go to small creators, tagged **"New voice"**. A small creator is a channel
  with **500 to 100,000 subscribers**.
- Pipeline: region first -> gather widely -> filter on numbers -> AI ranks against the goal.
  Details in `ARCHITECTURE.md`.
- **Saved on the phone.** Picks stay until the user taps Refresh. Opening the tab again, or
  restarting the app, costs nothing. The status line says "12 PICKS · SAVED 3 H AGO".
- **Drop out at once:** videos the persona watched (past about half), marked complete, or gave a
  thumbs down. They leave the list immediately, also while the tab is open.
- **Refresh** fetches a new batch. It never brings back a video the persona watched, completed or
  thumbed down, or anything from a hidden channel. A pick that was only shown before (no action)
  may come back if it is still among the best.
- Feedback on each pick: thumbs up, thumbs down, "Never show this channel" (per persona).
  - Thumbs down removes the video at once (Undo snackbar) and teaches the persona.
    "Not for my goal" in the options sheet does the same.
  - Thumbs up stays on the card as a filled icon (tap again to undo) and teaches the persona.
  - The last 20 thumbs up and 20 thumbs down feed into the next Refresh (search phrases and ranking).
  - "Never show [channel]" removes that channel's picks at once (Undo snackbar) and keeps the channel
    out of picks, roadmaps and AI search for that persona. My channels and Classic search are not
    affected. Hidden channels are listed on the persona's edit screen, where they can be unhidden.
  - The player's thumbs up and thumbs down record the same feedback.
- Region filter: the persona's regions (region chip). Applying a different region choice starts a
  Refresh.
- Changing the persona's goal marks the saved picks as out of date ("Your goal changed. Refresh for
  new picks."); they stay visible until Refresh.

#### Roadmap (Milestone 6.1)
- A learning path for one topic. A topic box, prefilled with the persona's goal, that the user can
  edit (e.g. "Learn linear regression"). Tap **Build roadmap**.
- The AI splits the topic into ordered stages from **Intro, Beginner, Intermediate, Advanced,
  Pro**. It uses 2 to 5 of them (aiming for 3 or more), leaving out stages that don't fit the topic.
  If the topic names a level ("... Beginner."), the stages start at that level and go up from it.
  A topic that can't be split into at least 2 stages shows "Couldn't split this into stages. Try a
  broader topic." (Changed in Milestone 9.) Each stage has a
  short "what you'll learn" line.
- **Each stage has 3 to 5 alternative videos** covering the same step, each with a one-line reason,
  so if one doesn't suit you, you can pick another. A video appears in only one stage.
- Stages are CollapsibleSections, remembered per roadmap. Each stage can be ticked off
  ("Done"); a done stage collapses and its header shows a check. Untick to reopen.
- Unlike For you, watched and completed videos **stay** in the roadmap, with their "Watched" or
  "Completed" tag, so you can see your progress. Thumbs down removes that video from its stage
  (Undo) and teaches the persona; hidden channels never appear.
- Rows in a stage have the same Watch later and Mark complete buttons as the Channels feed, and
  the ⋯ options sheet. Small creators carry the "New voice" tag (no quota, but the filter keeps a few
  small creators in each stage's pool).
- Region chips (US, UK, Germany, Australia and so on, India or any other country addable):
  a new roadmap starts from the persona's regions. The region chip on the Roadmap view changes
  only the regions for the next build; the persona's regions and For you are untouched. Changing
  the regions on a saved roadmap rebuilds it with the new regions (like Refresh) and applies to
  that roadmap only; a newly added region (India) is searched first.
- **Saved per persona.** A persona can keep several roadmaps, **one per topic**; the Roadmap view
  lists them (topic, stages done "2 of 5", saved date) below the topic box. Opening one costs
  nothing. Building a topic that already has a roadmap (same words, ignoring case and spacing)
  opens the saved one instead of spending anything; if other regions were chosen for the build, a
  short note says "You already have this roadmap. Change its regions here." A new build opens by
  itself when it finishes, if the Roadmap view is still showing. **Refresh** rebuilds it (keeps the Done ticks
  for stages with the same name). Roadmaps can be deleted (with Undo); deleting one never touches
  History or Watch later.
- The Picks tab remembers, per persona, whether For you or Roadmap was open last.
- Cost: 3 to 5 YouTube searches (about 300 to 505 of the 10,000 daily units) and 2 OpenAI calls per
  build. Like For you, a build doesn't start when too little of today's limit is left, and a failed
  build keeps the saved roadmap as it was.

### My channels
Changed on 29 Nov 2026 (Milestone 5.1).
- **Each persona has its own channel list, fully separate.** Add channel adds the channel to
  the current persona only; there is no persona checklist. If the same channel is added to two
  personas, they are two independent entries: removing it from one, or anything else done in
  one, never touches the other.
- Add a channel by searching for it (name, link or @handle). Starts empty. No import from
  YouTube or Google Takeout.
- New uploads are checked automatically once a day, plus a "Check now" button.
- **Feed** (first half of the Channels tab). Watched and completed videos are left out.
  - **Persona without a goal:** latest uploads in three sections: **This week** (last 7 days),
    **This month** (8 to 30 days ago) and **Last 6 months** (31 days to 6 months ago), newest
    first. Nothing older than 6 months; the channel page has the rest.
  - **Persona with a goal:** **Best for your goal** first: the channels' videos of any age, ranked
    by how well they fit the goal, each with its level (beginner, intermediate, advanced). Below it,
    a **New** section (uploads from the last 30 days that are relevant to the goal). This is the
    "From your channels" idea, brought forward from v1.1. (Order changed on 29 Nov 2026: Best
    first.)
  - Without an OpenAI key, a goal persona's feed shows the three date sections instead, with a
    short note: "Add your OpenAI key to sort these by your goal" and an Open Settings link.
    No levels are shown without a key (on the feed or the channel page), even for videos scored
    earlier; they come back once a key is saved.
  - Every section can be collapsed and expanded. The app remembers which sections are collapsed,
    for each persona, across restarts.
- Channels list (second half): the persona's channels by name, "Latest upload 2 h ago",
  remove with Undo.
- Channel page: uploads with **Newest** and **Popular** sorts, plus **Best for your goal** when
  the persona has a goal, follows the channel and an OpenAI key is saved. "Remove from [persona]" (with Undo) or
  "Add to [persona]". It no longer lists other personas.

### Search
The Search tab stays flat: a list of the most relevant results, never a roadmap.
AI / Classic toggle at the top; the tab remembers per persona which one was used last (first
time: AI for a persona with a goal and a saved key, otherwise Classic).
- **AI search (Milestone 7):** the **15 most relevant** videos for what you typed, as one flat list,
  ranked by the AI against the query and, when the persona has one, its goal (the query wins: the
  goal only helps with level and angle). Each result has a one-line reason and a level (beginner,
  intermediate, advanced). Works in goal-less personas too (ranked against the query only).
  - May include videos from the persona's own channels that match the query, tagged
    **"Your channel"**. Small creators (500 to 100,000 subscribers) are not penalised and carry the
    **"New voice"** tag; the AI is asked to include a few when they fit.
  - Shorts appear mixed in with the "Short" tag (no Videos / Shorts filter in AI search).
  - **Drop out at once:** videos the persona watched (past half), marked complete or thumbed down,
    and videos from its hidden channels. A refresh never brings them back.
  - Rows have Watch later, Mark complete and ⋯ (the options sheet: thumbs down "Not for my goal"
    only in personas with a goal; "Never show [channel]" in every persona).
  - No "More results": the 15 are the answer. Refresh asks again.
  - **Saved** like Classic searches: the same search (persona, query, mode, regions) reopens from the
    phone for free until Refresh. AI and Classic searches have separate recent lists.
  - Changing the persona's goal marks saved AI results as out of date ("Your goal changed. Refresh
    for new results."); they stay until Refresh.
  - **No key:** without a YouTube key the whole Search tab shows the missing-key screen (19). With a
    YouTube key but no OpenAI key, AI mode shows the missing-key screen for OpenAI, plus Use Classic search.
    Classic search keeps working.
  - Cost: 1 to 2 YouTube searches (about 105 to 210 of the 10,000 daily units) and 1 OpenAI call.
    A search doesn't start when too little of today's limit is left, and a failed search keeps the
    saved results as they were.
- **Classic search:** plain YouTube results. Works without an OpenAI key and in every persona.
  Has an All · Videos · Shorts filter (default All). A Short is 3 minutes or less and vertical.
  (Decided 27 Nov 2026.)
- Shorts appear mixed in results with a "Short" label.
- Same search (same persona, query, mode and regions) reuses saved results until Refresh.

### Regions
- Region filter on For you picks, Roadmap, AI search and Classic search.
- Defaults (set in Settings): United States, United Kingdom, Germany, France, Spain, Italy,
  Netherlands. Users can add other countries.
- Each persona remembers its own region choice; new personas start from the defaults.
- From v1.1, choosing a non-English content language also searches that language's countries,
  for that search only (see "Content languages").

### Player
- Embedded YouTube player. Title, channel, views, date, description (collapsed).
- Actions: thumbs up, thumbs down, Watch later, open channel.
- **No** recommendations, autoplay, up-next or comments. When a video ends, show FocusTube's
  own end state ("That's it. Nothing plays next.") instead of YouTube's suggestions.
- Shorts play one at a time in the same player (tall video). No swiping to the next.
- Rotating to landscape goes full screen.

### Library
- **Watch later** and **History**, both per persona, stored on the phone.
- A video counts as **watched** when played past about half its length, or to the end for a Short.
- **Mark complete** (added 29 Nov 2026): a button on video rows in the Channels feed and channel
  page, and in the player. It hides the video from every feed of that persona (Channels feed,
  picks, AI search) right away, with an Undo snackbar. A completed video shows in History with a
  "Completed" tag and an "Undo complete" action, which brings it back to the feeds. Completing is
  per persona. Undoing a completion never un-watches a video that was already watched by playing.
  Classic search and the channel page still show completed videos, with the tag.
- History grouped by day; items can be removed; Watch later items removed by swipe. Removing a
  History row (or Clear history) also removes its "Completed" mark.

### Caching and quota
- Fetch in bulk and cache picks, search results and channel lists on the phone. Screens show
  the saved copy with "updated X ago" until Refresh.
- Each user's own YouTube key has a daily limit (10,000 units) that cannot be bought. Phones that
  share one key (e.g. Aladin's phone and tablet) share its limit. It resets at midnight Pacific time.
- When the limit is reached, show a clear banner: "YouTube's daily limit is reached. Your saved
  picks, channels and watch later still work. New results come back after midnight Pacific."
  Refresh and new searches are disabled. Never fail silently.
- Cached YouTube data older than 30 days is refetched or dropped (YouTube API policy).

### Settings
- **Keys** group: YouTube key and OpenAI key. Each: paste, test on save ("Key works" or the
  error), remove, and a "How to get it" link to its guide. Both stored encrypted on the phone only.
- Default regions.
- YouTube daily limit: how much is used today and when it resets.
- Archived personas.
- "Backup and restore" row shown as "Coming later".

### Keys (bring your own; decided 4 Dec 2026, Milestone 9)
- **No key ships in the app.** The public APK has no YouTube or OpenAI key built in. Every user
  pastes their own keys in the app; Aladin pastes his on his phone and tablet and his family's
  devices; friends get their own. The YouTube key in `local.properties` is for development and
  tests only and is never in a release build.
- **YouTube key (required for most things):** Channels and Search (both modes) need it. It's free
  from Google Cloud (YouTube Data API v3).
- **OpenAI key (optional, for AI):** For you, Roadmap, AI search and "Best for your goal" need it.
  It needs prepaid credit on the user's OpenAI account (cents per day of normal use).
- **Which tab needs what:** Channels and Search need the YouTube key. Picks needs both. AI search
  needs both. Library and the player work without either.
- **First open:** a welcome screen explains the two keys before persona creation: what each is
  for, a paste field for each with "How to get it", and a test call on save. It has a close
  button: users can go in with no keys, look around and create personas. It shows once, and only
  before the first persona exists (an updated or restored install never sees it).
- **Saving a key** stores it, then tests it. A key that fails stays saved with the error shown
  ("YouTube didn't accept this key…"); offline shows "Not tested yet".
- **"How to get it" guides** (one per key): short numbered text steps (no pictures in v1), links
  to the right web pages (console.cloud.google.com, platform.openai.com/api-keys), and a note on cost.
  The YouTube guide suggests restricting the key to the YouTube Data API v3.
- **Missing key on a tab:** the tab shows "You haven't added your YouTube key" (or OpenAI key,
  or both) with a short line on what it unlocks and two buttons: **How to get it** (opens the
  guide) and **Add key** (opens Settings at that key, its sheet open). The screen replaces the
  tab's content (on Channels: both Feed and the Channels list, and + is hidden). Saved content is
  not lost; it shows again once the key is added.
- **Key rejected later** (a key deleted or blocked in Google Cloud or OpenAI): the tab says "YouTube
  didn't accept your key. Check it in Settings." with Open Settings; Settings shows it as failed.
- Keys are sent only to Google (YouTube key) and OpenAI (OpenAI key), never anywhere else, never
  logged, never in backups or git.

## v1.1 scope (agreed 14 Dec 2026, Milestone 10)

Four additions: AI picks judge videos by what is said in them (captions), content languages
chosen per search, the Summarize button, and chapters in the player. Backup moves to v1.2.

### Judge videos by their content (captions)
- **For you, Roadmap and AI search** look inside the best videos before showing them, not only at
  the title and description. It matters most on roadmaps, where a video must really teach its
  stage at the right level (Aladin, 14 Dec 2026).
- **Which videos are judged:** the title-based ranking runs as today; then the videos about to
  be shown are judged: on For you the first 12 plus 4 spares, on AI search the top 20, of which
  the best 15 are kept. "Show more" on For you judges the next 12 the same way (no YouTube units,
  a few seconds). On a roadmap, each stage's 6 best title matches are judged and the 3 to 5 that
  really teach that stage, at that stage's level, are kept.
- **Captions where YouTube allows, descriptions otherwise** (decided 14 Dec 2026 after stop 1):
  YouTube blocks caption downloads for the whole home network for over an hour after about 30
  quick downloads. So each build downloads at most 15 captions (a roadmap: the top 4 per stage),
  the app never downloads more than about 25 in 10 minutes, and a video already read is never
  downloaded again. The other videos are judged from their description and chapters. If YouTube
  blocks captions anyway, everything is judged from descriptions and the app tries one caption
  again every 30 minutes. The build never fails or waits because of it.
- **Captions:** a caption track a person wrote is preferred, then an auto-generated one. Language
  order: the video's own language, then English. A video with no captions is judged from its
  description and chapters.
- **Trimmed, not whole:** the AI reads the start (about 1,500 words) plus a few short samples from
  the middle and the end, so it sees depth and level, not just the intro.
- **What the AI judges:** fit with the goal (For you), the stage and its "what you'll learn" line
  (Roadmap) or the query (AI search), the level
  (beginner, intermediate, advanced), and whether the video delivers what its title promises.
  The one-line reason is written from the content. Clickbait and poor fits are left out.
- **Final order:** the content score decides the order. Everything else stays as in v1: hidden
  videos never show, thumbs up and down still teach the persona, about 3 New voice per page of
  12, at most 2 Shorts per page.
- **Saved once:** each video's captions and its score (per persona and goal, or per search) are
  saved on the phone, so a video is read only once. Reopening costs nothing. Saved captions
  follow the 30-day rule like other YouTube data.
- **Fails quietly:** if judging fails (OpenAI fails or the phone is offline), the list falls back
  to the title ranking and each card that wasn't judged shows a small muted note: "Ranked by
  title". Nothing else breaks and nothing is lost. Picks, roadmaps and
  searches saved before v1.1 show no note.
- **Cost:** reading captions uses no YouTube units (it doesn't go through the Data API). It adds
  about 2 to 3 OpenAI calls per Refresh or AI search (well under 1 cent) and a few seconds; the status
  line says "READING THE VIDEOS…". A roadmap build reads more videos (up to 20 captions), so it takes
  longer (about 15 to 30 seconds; fine, Aladin 14 Dec 2026) and about 4 to 5 extra OpenAI calls
  (still about 1 cent).
- **Step-by-step progress:** while a Refresh, roadmap build or AI search runs, the screen shows
  what is happening now: searching YouTube (2 of 4), checking channels, choosing by title, reading
  captions (8 of 15), judging the content. Done steps are ticked. When captions are blocked, the
  reading step says "Captions paused by YouTube, using descriptions".
- "Captions" means the same thing as YouTube's transcript: the transcript YouTube shows is built
  from the video's caption track, whether a person wrote it or YouTube generated it.
- Known risk: YouTube has no official way to read other people's captions, so the caption reader
  uses the same public route as the open-source youtube-transcript-api library. If YouTube blocks
  it, everything falls back to title ranking until the reader is fixed.

### Content languages (per search)
- **Language chip** next to the region chip on For you, Roadmap and AI search. It opens a sheet with
  checkboxes: English (on by default), **Hindi · Urdu** (one choice: they're understood alike,
  so picking it allows both), Spanish, and "+ Add a language" for others.
- The choice is for **this Refresh or this search**, not a setting. Each persona remembers its last
  choice, separately for For you, Roadmap and AI search, so Hindi doesn't need picking every time.
  A saved roadmap keeps the languages it was built with; changing them on the roadmap rebuilds it,
  like its regions.
- Results mix all chosen languages. A video that mixes Hindi and English (Hinglish) counts as both,
  so it shows if either is chosen.
- **Real language:** YouTube's language tags are often missing or wrong, so the spoken language of
  the caption track decides; without captions, YouTube's audio language, then the AI's reading of
  the title and description (the AI gives no language when it can't tell from them, since many
  creators write in English but speak another language).
- **English only (the default) never leaves a video out by language.** When other languages are
  chosen, a video in a language that wasn't chosen is left out (videos whose YouTube audio language
  says so are left out before the AI ranks them). A video whose language is unclear stays, but when
  English isn't chosen it always comes after the videos confirmed in a chosen language.
- **Countries follow the language:** a non-English language also searches the countries where it
  is spoken (Hindi · Urdu: India and Pakistan; Spanish: Spain, Mexico, Argentina, Colombia) for that
  search only, even if they're not in the persona's regions. The persona's regions don't change.
- **Card tag:** when more than one language is chosen, each card shows a small language tag
  (EN, HI, UR, HI+EN). With English only, no tags.
- **Cost:** the same number of YouTube searches as today, shared out between the languages
  (For you: 4 searches; Roadmap: one per stage as today, given out across the languages). AI
  search runs the query as typed once per language (at most 3) and, for each language other than
  English, also the query written in that language (one extra OpenAI call): Hindi · Urdu only is 2
  searches, about 205 units.
- **Roadmap stages:** each stage shows at most 2 Shorts and at most 2 videos from one channel; the
  next best video takes the place of one left out.
- Applying a different language choice starts a Refresh (For you) or reruns the search, like the
  region chip. Saved picks and searches are kept per language choice: switching back to a choice
  that was saved costs nothing.

### Chapters in the player (added 14 Dec 2026)
- When a video's description has chapters (the timestamps YouTube turns into chapters), the player
  shows a **Chapters** list. Tapping a chapter jumps the video there and plays.
- The chapter playing now is highlighted. No chapters: nothing extra shows. Works offline, 0 units.

### Summarize (player)
- A **Summarize** button in the player's actions (needs an OpenAI key; without one it opens the
  missing-key screen for OpenAI).
- Opens a sheet with a short summary in English: what the video covers in 4 to 6 points, and who
  it's for (level). A line says where it came from: "From the captions" or "From the description
  (no captions)".
- Uses the same caption reader and saved captions as picks and roadmaps. The summary is saved per video, so
  opening it again is instant and free. Errors show in the sheet with Try again.
- Works for any video in any persona, including Shorts.

## Not in v1.1 (leave room in the code and UI)
- Backup export / import to a file (v1.2).
- Siblings / parent PIN. Landing page.
- A sync backend (likely Firebase, which would also give crash reports and analytics). Later.

## Never
- No Google sign-in, no comments, no history sync with YouTube, no Shorts swipe feed,
  no autoplay, no notification badges or counters.
