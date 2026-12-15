# Changelog

## 0.7.0-neon.4 — Phase D of Neon City: the city

- **Game → City:** five districts (your five stats) with a permanent **rebuild** number and a **light** percentage. Rebuild never drops; it comes from all the XP you ever earned in that stat, so long-time users start with a built city. Light shows how close you are to *your own* usual pace over the last four weeks.
- A district under 25 % is marked as dimming. Vacation days do not change the light.
- **District gifts:** a chest when a district stays lit for a week, when a vow reaches 30 votes, on day 100, on each yearly anniversary and at 1000 actions.
- One NPC line per app open when there is an approved text (so far only the Warden after a relapse).
- The app recalculates history once (engine v7). Level, XP, HP and credits do not change.

## 0.7.0-neon.3 — Phase C of Neon City: weekly board, chests, inventory

- **Quest board** in the Game section every week: five cards from your own last four weeks. Pick a tier (Bronze, Silver, Gold) and accept up to three until Thursday; one card can be replaced. Unfinished quests just end on Sunday, no penalty.
- Finished quests give XP to their district and credits; all three give a weekly chest. Hard habits and tasks sometimes drop a chest too.
- **Chests** give credits, consumables, wardrobe vouchers or shards (five shards = a legendary voucher). Take an item for a voucher in the wardrobe.
- **Consumables**: streak freeze, recovery potion, focus scroll, extra board reroll.
- Toasts "Quest: 3/5" and "Chest in the inventory" in the tools (same switch).

## 0.7.0-neon.2 — Phase B of Neon City: Game section and character

- **Tap the hero on the Hub** to open the new Game section. The hero sheet, wardrobe, achievements and economy log are one tap further ("Hero sheet").
- **Create a character** in seven short steps: a scan of your history, origin (with a recommendation), name and form of address, class (district), 1–2 shadows, up to three vows built from your habits, horizon of 3, 6 or 12 months, then hold to sign. "Quick start" takes every recommendation.
- **Dossier:** origin, class, shadows, vows with votes, horizon date and Static. Vows start with the completions of the last 30 days; every completion adds a vote.
- **Weekly note** with last week's facts: actions, best day, weakest district.
- **Game toasts** in the tools for critical hits and a finished comeback quest; switch them off in Settings → Notifications.
- The app recalculates history once (engine update). Nothing changes until you create a character.

## 0.7.0-neon.1 — Phase A of Neon City: safety and comeback

- **Don't miss twice.** The first miss of a strict habit right after you did it is a crack: a quarter of the usual HP and stat penalty, and the streak pauses instead of resetting. Miss it again the next time and it is a normal miss, and the streak resets.
- **The app recalculates your history once** with this rule. Expect slightly higher HP and stat XP where you had single misses. Level, total XP, credits and achievements do not change.
- For the future Game section (no screens yet): Static, the comeback quest after a slip, and rare critical hits (×2 XP). They switch on only after a character is created. To try them now: Debug panel → "Neon: test character".
- The economy log shows cracks, critical hits and comeback quests.

## 0.7.0-neon.0 — Phase 0 of Neon City: the second app

- The app now installs as a separate app, **Life RPG Neon** (`app.liferpg.neon`), next to the original Life RPG. Same signing key; nothing in the original app changes.
- Move your data in with Settings → Backup: export in the original app, import here. Use a copy of the notes folder.
- No gameplay changes yet. Documents brought up to date with 0.6.1; plan and progress files for Neon City added.

## 0.6.1 — Polish after device tests

### Fixed (device bugs from 0.6.0)
- **Notes: false "(conflict)" copies while typing.** An autosave that had already written the file could be cancelled by the next keystroke before the editor recorded what it wrote, so the following save took the app's own write for an external edit and made a conflict copy (and then another, on the copy). A save that has started now always finishes, and the app never treats its own last write as someone else's.
- **Quit milestones: "3 days" again instead of 7.** With two or more quit trackers, each milestone notification re-queued every other tracker's pending milestone a second time. Now only the tracker that fired books its next milestone, the notification states the milestone actually reached, and a milestone is never announced twice.

### Changed
- **Several stats per habit or task.** Pick one or more stats (e.g. Discipline + Wealth); the XP is split equally between them. Older habits, tasks and the whole ledger keep counting for their single stat.
- **Typing:** every text field starts sentences with a capital letter. A new note opens with its title selected and the keyboard up, so typing replaces "Untitled"; the keyboard's Next key moves on to the text. New habits and tasks focus their name field. The note editor no longer loses auto-capitals between autosaves.
- **Habit charts answer taps:** tap a day in the 12-week grid for its date and state; tap a bar in the quit tracker's "clean periods" chart for its dates and length. The current period is shown as the last bar.
- **Tasks tabs:** All · Today · Upcoming · Done, All by default. Sorted by date, today's tasks come first, then overdue ones, then later ones, then tasks without a date.
- **Calmer look:** rounded cards and buttons without outlines, normal-case labels and buttons (no more ALL CAPS), larger text, an iOS-style tab switch; outlines only where they mean something (selected, needs attention, overdue). The Miami colours, sunset buttons and hero stage stay.
- **Shorter, plainer text:** removed leftover developer notes and repeated explanations; Ukrainian wording is gender-neutral and less clumsy (e.g. "Зрив", "Рів. 24", "БГТ").
- Hero sheet: the roadmap is no longer duplicated inline; Achievements, Roadmap and Economy log are one list. Notes: no empty "links here" box.
- Database v8 (auto-migrated; one new column in habits and tasks).

## 0.6.0 — Phase 6: Stats, achievements, wardrobe, roadmap

- **Stats** (Hub → Stats): 7 / 30 / 90 days / all time. XP per day (weekly for long periods) and level history with tap-for-details, radar of the five stats, habit completion rate, good / bad habits, current / best streak, relapses and longest clean period, tasks completed, notes created and words, money in / out / net and spending by category.
- **Achievements:** all 39, with rarity, reward and progress. Grid with filters by rarity and locked / unlocked; locked cards greyed; two hidden ones show **???** until earned. An unlock plays a short burst with a haptic, once.
- **Wardrobe & shop** (Hero → Wardrobe): 9 slots (head, face, torso, legs, feet, accessory, back, aura, background), 35 items in four rarities, unlocked by level or by achievements. Try items on before buying, buy with credits, equip / take off. The equipped outfit shows on the Hub, the Hero sheet and the Hero widget. The Hero sheet lists the equipped set.
- **Roadmap** (Stats or Hero): the six months with target levels and unlocks, current month and progress. **Season recap** after 180 days.
- **Settings:** game-day end hour, widgets help, Danger zone (reset hero only / reset everything, each confirmed), polished Crypto "coming soon" screen.
- Database v7 (auto-migrated from 0.5.0, all data kept). The JSON backup now also carries the wardrobe; achievements come back with the hero ledger.
- First start after the update rebuilds the hero once: achievements you already earned appear on the Achievements screen without an overlay.
- Wardrobe art is placeholder art drawn in code; ASSETS_TODO.md lists every file a real art set needs.
- New unit tests: every achievement condition incl. Back on the Horse, Clean Slate and Phoenix, idempotency and replay, stats calculations per period, wardrobe rules incl. Fully Dressed.

## 0.5.0 — Phase 5: Notifications + Widgets

- **Notifications** (all local): habit reminders at the time set in each habit with a **Mark done** button that completes the habit without opening the app, evening check-in ("2 habits left today"), streak at risk, quit-tracker milestones (1, 3, 7, 14, 30 … days), low vitality (below 30 HP), weekly summary. One channel per type; each switchable with its time in **Settings → Notifications**.
- **Quiet hours** (default 23:00–08:00); a habit reminder can be allowed to ring anyway ("Ring during quiet hours" in the habit).
- Permission explanation screen on Android 13+, hint in Settings when notifications are off, exact-alarm note and link (reminders fall back to a 10-minute window), **battery screen** for Samsung with links to the app's battery settings.
- Reminders are rescheduled after reboot, app update, time-zone changes, habit edits and every day rollover.
- **Home-screen widgets** (dark and light, follow the system theme): **Hero** (avatar, level, HP, XP), **Habits today** (tap a habit to complete it), **Quit counter** (choose the tracker). They update right after changes and every 30 minutes; taps open the matching screen.
- Widget and notification completions give exactly the same XP as the app (same event path; unit-tested).
- Database v6 (auto-migrated from 0.4.0; one new habit column). Notification settings are in the JSON backup.

## 0.4.0 — Phase 4: Notes

- **Notes in your own folder:** pick a folder once (Storage Access Framework); every note is a plain `.md` file there with real subfolders, so the folder opens as an Obsidian vault. The folder in use is shown in Notes and Settings, and can be changed.
- **Folders:** create, rename, move, delete (to `.trash/`, recoverable). **Notes:** create, rename (title = file name), move, pin, delete (to `.trash/`).
- **Editor:** Markdown styled as you type (headings, bold/italic/strike, lists, checklists, quotes, code, links, `#tags` as chips), read view with tappable links, tags and checkboxes, toolbar above the keyboard with 12 formatting buttons, `[[wikilink]]` autocomplete, "open link", backlinks panel. Autosave; atomic writes; conflict copies instead of overwriting changes made elsewhere; edits from Obsidian / Syncthing are picked up on resume.
- **Search** (full text, Ukrainian too), **tag browser**, pinned and recent notes, **daily note** (`Daily/YYYY-MM-DD.md`, template in Settings) from Notes or the new button on the Hub tile.
- **Game hooks:** +5 INT per new note, +10 INT for today's daily note with 50+ words of your own (once a day, withdrawn if shortened below 50 the same day), max +30 INT per day from notes.
- **Hub:** live Notes tile ("142 notes · today's note written") with a daily-note button.
- Database v5 (auto-migrated from 0.3.0; habits, tasks, finance and hero kept). Backup stores the notes index metadata (paths, pins); the notes stay in your folder.
- New unit tests: Markdown tags/links/words/styling, toolbar edits, atomic save with a crash at every step, conflict detection, recovery, incremental index plan, and the notes game hooks incl. caps and shortened daily notes.

## 0.3.0 — Phase 3: Finance

- **Finance board** (CoinKeeper / Saldo style): accounts on top, income sources, expense categories. Long-press and drag account → category (expense), account → account (transfer), income → account (income): lift + glow, pulsing drop targets, settle + haptic, then the amount popup. Tap path for one-handed and TalkBack use. Day / week / month totals, budget rings, combined total in the base currency.
- **Amount popup:** number pad, entry currency (UAH / USD) with conversion to the account currency (prefilled from your rates, overridable), transfers with the received amount, today / yesterday / any date, note, tags, split between several categories.
- **Accounts:** cash / card / savings / crypto / other, own currency, opening balance, "set balance" (correction), icon and colour, savings goal, archive.
- **Categories:** 10–20+ fully customisable expense categories and income sources (name, icon, colour, sub-categories, order), monthly budget with "left / over by", 6-month chart, savings goal.
- **History** with search in notes and filters by period, account, category and tag; edit any transaction; delete with Undo. **Monthly overview:** income vs expenses, by category and by source.
- **Game hooks:** +5 WLT for the first transaction each day, +30 WLT per category whose monthly budget was kept, +100 WLT per savings goal. Reconciled from your data, so deleting or editing never leaves a bonus behind.
- **Settings → Currency and rates:** base currency and manual exchange rates.
- **Hub:** live Finance tile ("Total 24 067 ₴ · +20 000 ₴ this week").
- Database v4 (auto-migrated from 0.2.0; habits, tasks and hero kept); finance in the JSON backup.
- Money formatting follows the app language (`42 000,50 ₴` / `$1,200.50`).
- Debug panel: finance demo, jump to next month.
- New unit tests: conversions, transfers, splits, budgets, balance recalculation after edit/delete, history filters, overview, savings goals, and every game hook incl. deleted-transaction cases.

## 0.2.0 — Phase 2: Habits + Tasks

- **Habits:** positive habits with daily / weekdays / N per week / N per month / optional schedules, strict flag, difficulty, linked stat, tags, icon and colour, reminder time (stored for Phase 5). Today: done, rest day, "I messed up", undo. Streak and best streak, 30-day completion rate, 7-day strip and a 12-week heatmap. Filters by kind, stat and tag.
- **Quit trackers:** live counter `0 d 03 h 15 min` (seconds toggle), "I slipped" with custom time, severity and trigger note, best streak, relapse count, average and per-period chart, history (deletable), money saved, quit and reduce (N per week) modes.
- **Rollover:** missed strict days, weekly/monthly targets (prorated, rest days count), catch-up for days the app was closed, clean-day rewards with milestones, "all habits done" for On fire; backdated slips recompute clean-day rewards. Rest tokens: count + manual use on a charged miss. **Vacation mode** in Settings.
- **Tasks:** nested subtasks (any depth), notes, due date + optional time, priority → XP, linked stat, coloured tags (shared with habits), lists (Inbox + your own). Views Today / Upcoming / All / Done, search, filters by list / stat / tag, sort by due / priority / newest / A–Z. Late completion half XP, +20 % parent bonus when every subtask is done. Quick-add from the Hub.
- **Hub:** live Habits ("3/5 today · best 14d") and Tasks ("4 open today") tiles, "+" on the Tasks tile.
- Database v3 (auto-migrated, existing hero data kept); habits, tasks and tags in the JSON backup.
- New design components: quit counter, heat strip, heatmap, bar chart, stepper, date/time pickers, colour/icon/tag pickers; 28 more icons.
- Debug panel: sample habits, complete today's habits, nested task demo (on top of fast-forward).
- 96 unit tests (48 engine, 41 data incl. period closing, catch-up, rest tokens, vacation, grace period, reduce mode, task XP rules).

## 0.1.0 — Phase 1: Game engine + Hero

- New pure-Kotlin **`:game-engine`**: append-only event ledger, `EconomyConfig` with every number, levels (`40·L²`), five stats, XP pipeline (streaks, task rules, notes/finance rewards, buffs, 400 XP daily soft cap), credits, Vitality/HP with Tired and Exhausted, missed-habit and relapse penalties, Shaken debuff, On fire buff, inactivity decay (max one level per 7 days), weekly rest tokens, 3-day grace period, vacation, clean-day rewards with milestones, level-up effects, "why did I grow" insights and a data-driven 6-month roadmap.
- 47 engine tests (+ 13 data-layer tests for the ledger repository) incl. a 6-month simulation: ~110 XP/day → levels 8/12/15/18/20/22, ~80 XP/day → level 18; DST-safe game days.
- Ledger stored in Room (`game_ledger` + derived `game_effects`, auto-migrated from v1), hero snapshot with incremental apply or full replay, undo, JSON backup of the ledger, day-rollover catch-up on launch + 6-hourly background job.
- **Layered avatar** (data-driven slots; PNGs in `assets/avatar/` override the procedural placeholders, see ASSETS_TODO.md) with moods (energetic / steady / tired / exhausted-grey), breathing and blinking, and visual tiers for all five stats.
- **Hero screen:** stage, mood, credits, rest tokens, active effects, stats with levels, "why did I grow" (14 / 90 days), roadmap, Economy log (every XP/HP/credit change with its reason and multipliers).
- Hub hero and tiles now show the real engine state; one-time **level-up** overlay with haptic.
- **Debug panel** (Settings → About → tap version 7× → Developer tools): fire any event, set stat/difficulty/streak, fast-forward 1/7/30 days, make skipped days "all done" or "missed", vacation, rest token, rebuild, wipe, and an Avatar lab.

## 0.0.2 — Phase 0 + design system ("Miami Night / Miami Day")

- `core:design` rebuilt from `design/HANDOFF.md`: all colour tokens for both themes (generated from `tokens.json`, exported as `core/design/design-tokens.json`), sunset / neon-night / miami / horizon gradients, type scale with Chakra Petch (Latin) + Exo 2 (Cyrillic) + Inter + JetBrains Mono (tabular numbers), cut-corner `ChamferShape` map, spacing, strokes, motion tokens with reduce-motion and battery-saver handling.
- Components: Hero Stage, Hub Tile, buttons, progress bars/ring/flame, chips, checkbox/toggle/48 dp segmented control, text and search fields, bottom sheet, dialog, toast, list row, scaffold, card; `glow`, `neonBorder`, `hudBrackets`, focus ring.
- Lucide line icons with duotone module icons.
- **Hub** re-laid out per the design: hero stage in the centre spanning two rows, Notes/Tasks left, Habits/Finance right, wide Crypto + Stats in the thumb zone; labels never clip or break mid-word up to 130 % font size.
- Settings, Credits, Crypto stub, hero sheet and placeholder screens moved to the new components.
- New app icon (sunset gradient, chamfered plate, placeholder "L", themed monochrome icon).
- Hidden **Design Gallery**: Settings → About → tap the version 7 times.
- Contrast unit test (WCAG, HANDOFF §10) — the build fails if a text pair drops below 4.5:1.

## 0.0.1 — Phase 0: Foundation

- Multi-module Gradle project (version catalog + `build-logic` convention plugins): `app`, `core:design`, `core:data`, `feature:hub`, `feature:settings`, `feature:external_app`.
- Design system `core:design` (provisional tokens until DESIGN_SYSTEM.md arrives): dark + light themes, bundled fonts (Exo 2, Inter, JetBrains Mono), chamfered HUD panels, segmented progress bars, HUD line icons.
- **Hub** screen: placeholder procedural hero in the centre (idle breathing), level/title/HP/XP, six tiles with mini-summaries (zeros until modules exist). Tap hero → preview sheet.
- Module tiles open "coming in phase N" screens; Stats & Settings tile opens Settings.
- **Crypto** stub: "Coming soon" screen with package-name field, installed-app picker and test launch; once set, the tile launches that app (long-press = back to the stub).
- **Settings:** language (Українська default / English, per-app locale), theme (System / Dark / Light), JSON backup export/import, Crypto app, Credits & licences, version.
- Data layer: Hilt, Room DB scaffold (schema exported), DataStore settings, UUID v7 ids, versioned forward-compatible JSON backup.
- Release signing with one permanent key; `scripts/build-release.sh`; optional GitHub Actions workflow.
