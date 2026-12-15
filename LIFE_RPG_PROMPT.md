# PROMPT FOR CLAUDE CODE — "Life RPG": personal Android app

You are building a **personal Android app** (sideloaded APK, single user, Samsung Galaxy S21) that turns real life into an RPG. A game hero stands in the centre of the main screen; the hero is levelled up by real actions: completing habits and tasks, writing notes, logging money, and *not* relapsing into bad habits.

Work in **phases** (section 12). Finish a phase completely (compiles, unit tests green, APK built) before starting the next one. After each phase: build the APK, put it in `releases/`, and write a short changelog + "what to test on the phone" list. Do not ask me questions mid-phase unless something is truly blocking; make a sensible decision, write it into `DECISIONS.md`, and continue.

Read `DESIGN_SYSTEM.md` (same folder) before writing any UI. All UI must follow it.

---

## 1. Hard constraints

- **Platform:** Android only. Target: latest stable SDK. `minSdk 26`.
- **Stack (decided):** Kotlin, Jetpack Compose (Material 3 as a base, fully re-themed), Hilt, Room, DataStore, WorkManager, Jetpack Glance (widgets), Navigation Compose, Coroutines/Flow, kotlinx.serialization, Coil. Use current stable versions via a Gradle version catalog.
- **UI languages:** Ukrainian (default) and English. Every user-visible string lives in `strings.xml` (`values/` = English, `values-uk/` = Ukrainian). No hard-coded strings. In-app language switch in Settings (use per-app locales API).
- **Offline-first, local-only.** No network permission needed in v1. No analytics, no accounts.
- **Sync-ready data model** (a sync server on my VPS comes later; do NOT build the server now):
  - all entity IDs are UUIDs (v7 if available, else v4), never auto-increment;
  - every entity has `createdAt`, `updatedAt`, `deletedAt?` (soft delete), all as epoch millis UTC;
  - all data access goes through repository interfaces; UI never touches Room/DAO directly.
- **Notes are real `.md` files** in a folder on the device that I pick on first launch (section 5). Everything else lives in Room.
- **Backup:** Settings → Export / Import all non-note data as a single JSON file (versioned schema, `schemaVersion` field, forward-compatible import).
- **Quality:** unit tests for the game engine and finance maths (these are the parts that must never be wrong). Lint clean. No crashes on rotation / process death.

## 2. Building the APK and signing (IMPORTANT)

I will only download the APK and install it on my phone. So:

1. Check whether this environment has a working Android SDK + JDK. If not, try to install the command-line SDK. If that is impossible here, create a **GitHub Actions workflow** that builds the APK on every push/tag and uploads it as an artifact (and as a GitHub Release asset), and tell me exactly how to download it.
2. **Use ONE fixed signing key for every build, forever.** If the signing key changes between builds, Android refuses to update the app over the old one and I would have to uninstall it and lose all data. Generate the keystore once, never regenerate it, keep it out of git (`.gitignore`), store its password in `local.properties`/CI secrets, and tell me clearly where the keystore file is and that I must back it up.
3. Produce a **release-type APK signed with that key** (minify off is fine) named `life-rpg-<versionName>-<phase>.apk` in `releases/`. Bump `versionCode` every build.
4. Final message of each phase must include: the APK path, how to install on the phone (enable "install unknown apps" for the browser/file manager), and what to test.

## 3. Information architecture

Main screen ("Hub"): the hero in the centre, six tiles arranged around it. Tiles are the entry points to the six modules.

```
┌──────────────┬──────────────┬──────────────┐
│ NOTES        │              │ HABITS       │
│ (top-left)   │              │ (top-right)  │
├──────────────┤    HERO      ├──────────────┤
│ TASKS        │   (centre)   │ FINANCE      │
│ (mid-left)   │              │ (mid-right)  │
├──────────────┼──────────────┼──────────────┤
│ CRYPTO       │              │ STATS &      │
│ (bottom-left)│              │ SETTINGS     │
│              │              │ (bottom-right)│
└──────────────┴──────────────┴──────────────┘
```

- Each tile shows a live mini-summary (e.g. Habits: "3/5 today · best streak 14d"; Finance: balance; Notes: count; Tasks: open today; Stats: hero level).
- Tapping the hero opens the **Hero sheet** (section 4.4).
- Tile layout is a fixed composition for phone portrait; it must also not break on small/large font sizes.
- **CRYPTO tile is a stub for now.** It opens a screen "Coming soon" with a single settings field "Android package name of the app to launch". If a package name is saved, the tile launches that app (`getLaunchIntentForPackage`; handle Android 11+ package visibility — a personal sideloaded app may declare `QUERY_ALL_PACKAGES` or add the package to `<queries>`; pick the cleanest working approach and note it in `DECISIONS.md`). Later I will give the real package of my "OKX journal" app and rename it. Keep the internal module name generic (`external_app`), display name "Crypto".

## 4. The game layer (hero, stats, economy)

This is the heart of the app. Implement it as a **pure Kotlin module (`:game-engine`, no Android dependencies)** with full unit tests, driven by an **append-only event ledger**:

- Feature modules emit **events**: `HabitCompleted`, `HabitMissed`, `HabitSkipped`, `Relapse`, `CleanDayElapsed`, `TaskCompleted`, `SubtaskCompleted`, `NoteCreated`, `DailyNoteWritten`, `TransactionLogged`, `BudgetKept`, `DayRollover`, `AchievementUnlocked`, `ItemPurchased`.
- The engine turns events into **effects** (XP, stat XP, HP, credits, buffs/debuffs) and stores both in a `game_ledger` table.
- Hero state (level, stat levels, HP, credits, buffs) is **derived** from the ledger, with cached snapshots. This lets me rebalance the economy later and replay history without losing data, and it is sync-friendly.
- All numbers below live in ONE `EconomyConfig` file (data class with defaults) so they are easy to tweak.
- **Day rollover** happens at a configurable hour (default 04:00 local, so late-night activity counts for "today"). The app must process *missed* rollovers on open (catch-up for days when the phone was off / app not opened) using a WorkManager job plus an on-launch check. Use local dates, store the date string with the event.

### 4.1 Stats

Five hero stats. Every habit and every task must be linked to exactly one stat (user chooses; sensible default per category):

| Stat | Code | Meaning | Typical sources |
|---|---|---|---|
| Strength | STR | body | exercise, sleep, diet habits |
| Intellect | INT | mind | notes, learning, reading |
| Discipline | DIS | consistency | tasks, routines, streaks |
| Wealth | WLT | money | logging finances, budget kept, saving |
| Will | WIL | self-control | quitting bad habits, clean days |

Hero **level** is derived from total XP. Each **stat** has its own XP and level (same curve).

### 4.2 XP, levels, credits

- Hero level: `level = max(1, floor(sqrt(totalXP / 40)))`. Cumulative XP for level L = `40·L²` (L2=160, L5=1000, L10=4000, L15=9000, L20=16000, L25=25000, L30=36000, soft cap 50=100000). Stat level uses the same formula on stat XP.
- Base XP by difficulty (user picks per habit/task): **Trivial 5 · Easy 10 · Medium 20 · Hard 40.**
- The same amount is credited to total XP and to the linked stat's XP.
- **Streak multiplier** (habits): +2% per consecutive completed period, capped at +50%.
- **Task rules:** a (sub)task gives XP on its own completion; completing a parent whose subtasks are all done gives a +20% bonus on the parent. Overdue tasks completed late give 50% XP.
- **Notes:** new note +5 INT; daily note written (≥50 words) +10 INT once/day; cap +30 INT/day from notes.
- **Finance:** first transaction logged each day +5 WLT; staying within a category's monthly budget at month end +30 WLT per category; hitting a savings goal +100 WLT.
- **Credits (CR)**, the soft currency: earned at **0.5 × XP** on each positive effect. Spent in the wardrobe (section 4.5).
- **Daily soft cap:** after 400 XP in one day, further XP that day is multiplied by 0.25 (anti-self-cheating, keeps the economy honest).
- **Calibration target:** a good normal day ≈ 80–120 XP. Consistent play → about **level 9 after 1 month, 12 after 2, 15 after 3, 18 after 4, 20 after 5, 22 after 6** (at ~110 XP/day); a more realistic 80 XP/day gives ~level 18 at 6 months. Write a unit test or a simulation script that checks this curve against `EconomyConfig`.

### 4.3 HP ("Vitality"), degradation, penalties (between default and hardcore)

Hero has **Vitality (HP) 0–100**. Principle: *progress is hard to lose, momentum is easy to lose.*

- **Total XP and hero level never decrease.** Stat levels *can* decay (below).
- **Missed scheduled habit** (period ended without completion, habit is `strict`, no rest token used): HP −2/−4/−8/−12 (Trivial/Easy/Medium/Hard) and linked-stat XP −50% of what completion would have given.
- **Flexible habits** (weekly/monthly targets, or "optional / log when I do it"): penalised only if the weekly/monthly target was not met when the period closes — never for individual days. Optional habits are never penalised.
- **Relapse on a negative habit:** HP −10 (minor) or −25 (major) depending on the severity the user set on that habit; linked-stat XP (default WIL) −5× the habit's base XP; the quit-streak timer resets (best streak is kept); a **"Shaken" debuff** for 24h (XP gains ×0.75). A relapse can be logged with a custom time (e.g. "yesterday evening") and an optional note about the trigger.
- **Inactivity decay:** if a stat receives no XP for 7 days, it loses 2% of its XP per day afterwards; a stat can lose at most **one level per 7 days** and never goes below level 1. Hero level is unaffected.
- **HP recovery:** +8 HP at rollover if at least one positive action happened that day; +0 otherwise. Completing a Hard habit/task gives +3 HP immediately.
- **Low HP effects:** HP < 30 → "Tired" (XP ×0.85, hero looks tired); HP = 0 → "Exhausted" (XP ×0.5, no credits, hero greyed out) until HP ≥ 30.
- **Rest tokens:** 1 free token per week that cancels one missed-habit penalty (auto-applied to the most expensive miss, or chosen manually). Plus **Vacation mode** in Settings (pause all penalties and decay between two dates).
- **Grace period:** no penalties during the first 3 days after install.
- **Clean-day rewards for negative habits:** every full clean day auto-credits base XP to the linked stat at rollover (no tapping needed). Milestone bonuses at 1, 3, 7, 14, 30, 60, 90, 180, 365 days: bonus XP + credits + a visual effect.
- Buffs (optional, small): e.g. "On fire" (+10% XP) for a 7-day all-habits-done streak.

### 4.4 The hero and the Hero sheet

- The hero is a **layered avatar**: body base + layers (hair, head/face, torso, legs, feet, accessory, back/aura, background). Rendering is data-driven: each layer is an image asset keyed by item id, so assets can be swapped later without touching code.
- **Visual style target:** semi-realistic / semi-pixel-art, "GTA V / RDR2 character" feel — grounded proportions, not chibi. Combined with the cyberpunk tech-wear look in `DESIGN_SYSTEM.md`.
- **Asset sourcing:** download free assets yourself from sources with permissive licences (look at e.g. Kenney.nl, OpenGameArt, itch.io free packs, and layered character generators). Prefer CC0 / CC-BY. For every asset used: record source, author and licence in `CREDITS.md` and in an in-app "Credits" screen. **Never** use assets extracted from commercial games (GTA, RDR, etc.). If no suitable free semi-realistic pixel set exists or downloading is not possible, build the avatar system with **clean placeholder layers drawn procedurally (vector/Compose Canvas)** in the design-system style, keep the same layer/slot architecture, and write `ASSETS_TODO.md` listing exactly which files to drop in later and at what size/format.
- **Mood states by HP/buffs:** energetic (HP ≥ 70) / normal / tired (<30) / exhausted (0). Idle animation (subtle breathing/blink) at least; keep it light on battery.
- **Visual stat feedback:** high STR → bulkier torso layer/pose; high INT → HUD glasses overlay; high DIS → posture/tidy outfit; high WLT → gold/neon accessories; high WIL → glowing eyes/aura. Implement as thresholds on stat level (e.g. 5/10/15/20/25) that unlock visual tiers.
- **Titles by hero level:** 1–4 Rookie · 5–9 Runner · 10–14 Operative · 15–19 Veteran · 20–24 Elite · 25+ Legend (localised).
- **Hero sheet** (bottom sheet / full screen on tap): level + XP bar, title, HP bar, credits, active buffs/debuffs, the five stats with bars and levels, and **"why did I grow"** insights, e.g. "Strength +3 this month — push-ups 14 days in a row" (computed from ledger: top habit/task per stat for the last 14 / 90 days, current streaks). Buttons: Wardrobe, Achievements, Economy log (shows the last ledger entries with reasons, so I can see exactly why HP/XP changed).
- **Level-up / achievement unlocked** moments: short, tasteful animation + haptic, once.

### 4.5 Wardrobe and shop

- Slots: head, face, torso, legs, feet, accessory, back, aura, background.
- Rarities: common (150–400 CR) · rare (600–1500) · epic (2500–5000) · legendary (achievement-only or ~10 000). Items can also be **level-gated** (e.g. needs hero level 10) or unlocked by achievements.
- Ship ~30 starter catalog items (placeholder art is fine, per section 4.4) in a JSON/DB seed so I can add more later.
- Income check: ~0.5 CR per XP ≈ 7–10k CR over 6 months, so a handful of rare items and one or two epics should be reachable by month 6; legendary via achievements.

### 4.6 Six-month progression plan (display in Hero sheet as "Roadmap")

| Month | Target hero level (≈110 XP/day) | Unlocks |
|---|---|---|
| 1 | ~9 | wardrobe slots: torso, legs, feet; first rare item purchasable; first stat visual tier |
| 2 | ~12 | face + accessory slots; Operative title (L10); 30-day streak milestone |
| 3 | ~15 | back slot; first epic purchasable; second visual tiers |
| 4 | ~18 | aura slot; Veteran title (L15) cosmetic upgrade |
| 5 | ~20 | background slot; Elite title at L20; legendary-tier achievement gear starts to unlock |
| 6 | ~22 | full wardrobe; "season recap" screen summarising the 6 months |

Make the roadmap data-driven (a config list), not hard-coded in UI.

## 5. Module: Notes (top-left) — "Apple Notes first, Obsidian-compatible"

- On first launch, ask me to pick a folder via the **Storage Access Framework** (`ACTION_OPEN_DOCUMENT_TREE`), persist the URI permission, and show clearly which folder is used. Settings lets me re-pick it. The folder must be openable as an Obsidian vault on my computer later: plain `.md`, UTF-8, real subfolders, `[[wikilinks]]`, `#tags`, optional YAML frontmatter.
- **Files:** one note = one `.md` file. Folder = real directory. Title = filename. Daily notes go to `Daily/YYYY-MM-DD.md` (template configurable in Settings).
- **Index:** SAF is slow, so keep a Room cache/index (title, path, tags, links, modified time, FTS search) rebuilt incrementally on app resume by comparing modified times. Files are the source of truth; handle files edited externally (e.g. by Obsidian/Syncthing) gracefully, and never lose data on conflicts (keep both).
- **v1 features (Apple-Notes-like):** folder tree with create/rename/move/delete; note list with search; editor with a formatting toolbar (headings, bold/italic/strikethrough, bullet/numbered lists, checklists `- [ ]`, quote, code, divider, link); markdown rendered live or via preview toggle (choose the best approach for Compose, e.g. styled text via `VisualTransformation` + a renderer for preview; document the choice); `#tags` with a tag browser; `[[wikilink]]` autocomplete and tappable links; **backlinks** panel; pinned notes; recent notes; "today's daily note" quick button.
- **Later (not v1, but design the index so it is possible):** graph view of notes and links (Phase 7).
- Gameplay hooks per section 4.2.
- Safety: write atomically (temp file then rename where SAF allows), autosave with debounce, never leave a half-written file.

## 6. Module: Habits (top-right)

Two kinds of habit, both fully customisable (name, icon, colour, tags, linked stat, difficulty, description):

**Positive habits** ("I do X")
- Schedules: daily · specific weekdays · N times per week · N times per month · **optional** (no schedule, just log when it happens). `strict` flag: strict habits can be "missed" (penalty per 4.3); non-strict are never penalised for a single day.
- It must NOT be mandatory to tick every day. A day can be: done / not done / skipped (rest day, no penalty) / **"I messed up"** (explicit fail, e.g. "didn't brush teeth tonight").
- Habit list with filters (by tag/stat/kind), calendar heatmap per habit, streak and best streak, completion rate, optional reminder times.

**Negative habits / quit trackers** ("I want to stop X": smoking, alcohol, etc.)
- Big live counter since last relapse, formatted `0 d 3 h 15 min` (update every minute while visible; seconds optional via toggle).
- Button **"Relapse / I slipped"**: asks time (default now), optional note about the trigger, then resets the counter (best streak kept; history kept). Optional severity (minor/major) for 4.3.
- Per habit: best streak, number of relapses, average clean period, relapse history list, a simple chart of clean periods. Optional `costPerDay` field → "money saved" counter.
- Optional modes: **quit** (target 0) and **reduce** (allowed up to N per week; going over counts as relapse).
- Milestone notifications (section 10) and rewards (4.3).

Habit XP/penalty events go through the engine (section 4).

## 7. Module: Tasks (mid-left) — Habitica meets Notion

- Tasks with unlimited-ish nested subtasks (support depth ≥ 3), checkbox completion, notes/description, due date (+ optional time), priority → mapped to difficulty/XP, linked stat, **tags** (coloured, multiple).
- Views: Today · Upcoming · All · Done, and filter/sort by tag, stat, due date, priority. Search.
- Lists/projects (groups) like Notion databases: a task belongs to a list; list view first, **board (kanban: To do / Doing / Done) view as a toggle** (can land in Phase 7 if time-constrained).
- Quick-add from the Hub and from a widget.
- Recurring items are handled by Habits, not Tasks (keep it simple).
- Completion → engine event with XP per section 4.2.

## 8. Module: Finance (mid-right) — CoinKeeper / Saldo style

References: the **CoinKeeper** and **Saldo** apps. Core interaction: **drag-and-drop circles**.

- **Accounts:** multiple accounts (cash, card, savings, crypto, etc.), each with its own currency. Supported currencies: **UAH, USD** (EUR optional/easy to add). Balances are entered manually. A **base currency** (default UAH) with manually set exchange rates (Settings) is used for the combined total.
- **Layout:** accounts as circles at the top, income sources as circles on one side, expense categories as circles at the bottom (10–20 categories, fully customisable: name, icon, colour, monthly budget optional).
- **Drag an account circle onto an expense category circle** → popup to enter amount (and optional note/date/tag; split between sub-categories supported; currency conversion if account currency ≠ entry currency). **Drag an income-source circle onto an account** → income popup. **Drag account → account** = transfer (with optional conversion rate).
- Circles show the period total (day/week/month selectable) and, if a budget exists, a progress ring.
- Screens: main drag board · transaction history (filter by account/category/period/tag) · category detail · account detail · simple monthly overview (income vs expenses, by category). Edit/delete/undo of transactions with balance recalculation.
- All maths in integer minor units (kopiykas/cents) — never floats. Unit-test conversions, transfers, splits and balance recalculation.
- Gameplay hooks per section 4.2.

## 9. Module: Stats & Settings (bottom-right)

- **Stats:** aggregates across all modules with period selector (7 / 30 / 90 days / all time): notes created and words written, tasks completed, habit completion rate, number of good and bad habits, current/best streaks, relapse count and longest clean period, money in/out/net by category, XP per day chart, radar chart of the five stats, level history. Reuse the data viz rules from `DESIGN_SYSTEM.md`.
- **Achievements screen** (section 11).
- **Settings:** language (uk/en), theme (system / dark / light), notifications (per type + quiet hours), widgets help, day rollover hour, rest-token info, vacation mode, base currency + exchange rates, notes folder, Crypto app package name, export/import JSON backup, Credits (asset licences), About/version, "Danger zone" (reset hero only / reset everything, each with confirmation).

## 10. Notifications and Widgets (both mandatory)

**Notifications** (all local, no server): use WorkManager/AlarmManager appropriately, request `POST_NOTIFICATIONS` on Android 13+, handle battery optimisation realistically (Samsung can be aggressive; add a Settings hint). Types, each toggleable, plus quiet hours:
- per-habit reminders at chosen times;
- evening check-in (default 21:00): "N habits left today";
- streak-at-risk;
- quit-tracker milestones (1d, 3d, 7d, 14d, 30d…);
- low HP warning;
- weekly summary.
Notification actions where useful (e.g. "Mark done" directly from the notification).

**Home-screen widgets** (Jetpack Glance), styled per design system, updating on data change and periodically:
1. **Hero widget:** avatar thumbnail, level, HP bar, XP bar.
2. **Habits today:** checklist of today's habits, tap to complete.
3. **Quit counter:** live-ish counter for chosen negative habit(s).
4. (Nice to have) **Quick add task.**

## 11. Achievements (build all 39; data-driven, with unlock animation, rarity, XP + CR reward)

Use rarities Common / Rare / Epic / Legendary. Suggested set (adjust thresholds if the economy test says so):

**Habits**
1. First Step — complete any habit once (Common)
2. Week Warrior — 7-day streak on any habit (Common)
3. Fortnight — 14-day streak (Rare)
4. Iron Routine — 30-day streak (Rare)
5. Centurion — 100-day streak (Epic)
6. Perfect Day — complete all scheduled habits in one day (Common)
7. Perfect Week — every scheduled habit done for 7 days (Epic)
8. Variety Pack — have 5 active habits across 3 different stats (Common)

**Quitting (Will)**
9. Day One — 24h clean on a negative habit (Common)
10. Three Days Strong — 3 days clean (Common)
11. One Week Clean — 7 days (Rare)
12. Two Weeks Clean — 14 days (Rare)
13. Month of Iron Will — 30 days clean (Epic)
14. Back on the Horse — complete a new clean day after a relapse, 3 times total (Common, hidden-flavoured)
15. Ninety — 90 days clean (Legendary)

**Tasks (Discipline)**
16. Getting Things Done — complete first task (Common)
17. Ten Down — 10 tasks completed (Common)
18. Century of Tasks — 100 tasks (Rare)
19. Divide and Conquer — finish a task with ≥5 subtasks (Common)
20. Clean Slate — zero overdue tasks for 7 days (Rare)
21. Deep Project — complete 10 tasks inside one list (Rare)

**Notes (Intellect)**
22. First Entry — create first note (Common)
23. Diarist — daily note 7 days in a row (Rare)
24. Knowledge Base — 50 notes (Rare)
25. Connected — 25 `[[links]]` between notes (Rare)
26. Wordsmith — 10 000 total words written (Epic)
27. Tagger — use 10 different tags (Common)

**Finance (Wealth)**
28. First Transaction — log first transaction (Common)
29. Bookkeeper — log transactions 7 days in a row (Common)
30. On Budget — stay within all budgets for a month (Rare)
31. Saver — reach a savings goal (Rare)
32. Multi-Wallet — create 3 accounts in 2 currencies (Common)
33. Financial Month — log finances 30 days in a row (Epic)

**Hero**
34. Level 10 — reach hero level 10 (Rare)
35. Level 20 — reach hero level 20 (Epic)
36. Fully Dressed — equip an item in every slot (Rare)
37. Phoenix — return from Exhausted (HP 0) to HP ≥ 70 (Rare)
38. Balanced — all five stats at level ≥ 8 (Epic)
39. Half-Year Hero — use the app for 180 days with ≥ 120 active days (Legendary)

Achievements must be evaluated by the engine from events/ledger (not by UI code) and be idempotent.

## 12. Phases (do them in this order)

**Phase 0 — Foundation:** project setup, Gradle catalog, Hilt, Room scaffold, DataStore, i18n (uk/en), design-system implementation (`core:design` — tokens from `DESIGN_SYSTEM.md`, dark + light themes, fonts bundled), navigation shell, **Hub screen with the placeholder hero and the six tiles**, Settings skeleton (language, theme), JSON export/import skeleton, signing + APK build pipeline (section 2). *Deliverable: installable APK showing the Hub in both themes.*

**Phase 1 — Game engine + Hero:** `:game-engine` module with ledger, `EconomyConfig`, levels, stats, HP, penalties, rollover catch-up, buffs; simulation test for the 6-month curve; avatar layer renderer with assets or procedural placeholders; Hero sheet; a **debug panel** (hidden behind tapping the version 7×) to fire any event and fast-forward days so I can test degradation on the phone. *Deliverable: hero reacts to fake events.*

**Phase 2 — Habits + Tasks:** sections 6 and 7 wired into the engine.

**Phase 3 — Finance:** section 8 wired into the engine.

**Phase 4 — Notes:** section 5 wired into the engine.

**Phase 5 — Notifications + Widgets:** section 10.

**Phase 6 — Stats, achievements, wardrobe/shop, roadmap screen, Crypto stub polish, asset pass:** sections 4.5, 4.6, 9, 11.

**Phase 7 (later, optional):** notes graph view, kanban board, polish, then planning for sync with my server.

## 13. Working agreements

- Keep a `DECISIONS.md` (every non-obvious decision, one line each) and a `CHANGELOG.md`.
- Keep modules separated: `app`, `core:design`, `core:data`, `game-engine`, `feature:hub`, `feature:hero`, `feature:habits`, `feature:tasks`, `feature:finance`, `feature:notes`, `feature:stats`, `feature:external_app`, `widgets`. You may adjust if you have a good reason; note it.
- Prefer boring, well-supported libraries. No unnecessary dependencies.
- Performance: Hub must open fast; heavy work off the main thread; animations must not burn battery.
- When something in this spec conflicts or is impossible, choose the closest sensible option, document it in `DECISIONS.md`, and keep going.
- Start now with **Phase 0**.
