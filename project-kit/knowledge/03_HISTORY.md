# 03 — How the app was built (history)

The whole app was built phase by phase with Claude Code against `LIFE_RPG_PROMPT.md`, on 2026-11-17 and 2026-11-18, one local git commit per phase (7 commits, nothing pushed to any remote). Each phase ended with a signed APK in `releases/`, a CHANGELOG entry, DECISIONS entries and a "what to test on the S21" list. The owner accepted each phase before the next one started ("Phase N is accepted… start Phase N+1").

| Phase | Version | Commit | Date | Delivered |
|---|---|---|---|---|
| 0 | 0.0.1 → 0.0.2 | `72fa85f` | 11-17 | Multi-module project, version catalog, convention plugins, Hilt, Room scaffold, DataStore, uk/en i18n, signing + release script, Hub with placeholder hero and six tiles, Settings (language/theme/backup), Crypto stub. Then the designer's hand-off was applied: full Miami Night/Day token set, type system, components, Lucide icons, hidden Design Gallery, contrast test. |
| 1 | 0.1.0 | `01a0adb` | 11-17 | Pure-Kotlin `:game-engine`: ledger, `EconomyConfig`, levels, stats, HP, penalties, rollover, buffs, decay, rest tokens, grace; 6-month simulation test; ledger in Room with snapshots/replay; layered procedural avatar; Hero sheet; Economy log; **debug panel** (Settings → About → tap version 7×). |
| 2 | 0.2.0 | `f1e8582` | 11-18 | Habits (all schedules, strict flag, rest days, streaks, heatmaps), quit trackers (live counter, relapse with severity/trigger, reduce mode, money saved), tasks (nested, lists, tags, views), rollover wiring, vacation mode. 96 tests. |
| 3 | 0.3.0 | `681c1c6` | 11-18 | Finance board (drag circles), accounts/categories/budgets/goals, transaction popup with conversion and splits, history, overview, WLT hooks reconciled from data. |
| 4 | 0.4.0 | `f7501a8` | 11-18 | Notes in an Obsidian-compatible SAF folder: atomic saves, conflict copies, FTS index, markdown editor + toolbar, wikilinks/backlinks/tags, daily note, INT hooks. |
| 5 | 0.5.0 | `1f6aab2` | 11-18 | Local notifications (6 channels, quiet hours, "Mark done" action), AlarmManager/WorkManager scheduling, battery guidance, Glance widgets (Hero, Habits today, Quit counter). |
| 6 | 0.6.0 (versionCode 8) | `5210682` | 11-18 | Stats screen, all 39 achievements in the engine, wardrobe + shop (35 items, 9 slots), Roadmap + Season recap, Danger zone, Crypto stub polish, asset pass, DB v7. 171 tests. |
| 7 | — | — | — | **Not started**: notes graph view, kanban board, polish, "planning for sync with my server". |

APKs `releases/life-rpg-0.2.0-phase2.apk` … `0.6.0-phase6.apk` exist (git-ignored). Same signing key for every one.

## Turning points and "why it is the way it is"

- **Event-sourcing from day one.** The spec demanded an append-only ledger so the economy could be rebalanced and history replayed; it also makes sync natural. This is the central design decision; almost everything else follows from it.
- **Design hand-off replaced `DESIGN_SYSTEM.md`.** The spec referenced a file that never existed; the owner supplied `design/` instead. Phase 0 shipped with provisional tokens and was rebuilt (0.0.2). Lesson: UI rework is expensive — keep tokens generated, not hand-copied.
- **Procedural avatar instead of downloaded art** (Phase 1, reconfirmed in Phase 6): no freely licensed layered semi-realistic set fit. The renderer is slot → item id → optional PNG in `assets/avatar/<slot>/<item>.png`, otherwise a Compose-Canvas drawer. All 35 wardrobe items are placeholders; `ASSETS_TODO.md` lists the files a real art set needs.
- **Pure rules out of Android code.** From Phase 2 on, habit/task/finance/notes/stats rules were written as pure Kotlin so they are testable on the JVM together with the real engine. This is why 171 tests run without a device.
- **Reconciled game hooks** (Phase 3 onward) replaced "fire once" events for finance, notes and metrics, after the realisation that edits and deletes would otherwise leave phantom XP.
- **Notes: files are the truth.** SAF is slow and has no atomic replace, so saves go temp → bak → rename; conflicts create a second file instead of overwriting; a false-positive conflict bug (provider mtimes lagging) was fixed by comparing *content*, not times.
- **Alarms:** exact alarms are off by default on Android 14+, so reminders fall back to a 10-minute window; `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` was deliberately not requested; Samsung battery guidance lives in Settings.
- **Charts:** the dataviz validator rejected the five stat colours as a categorical palette, so every chart is a single series in the primary colour and the radar labels its axes (icon + code + value).
- **Phase 6 rebuild:** engine version 3 changed the fingerprint, so 0.5.0 → 0.6.0 did one full replay; achievements already earned unlock silently.

## Bugs found and fixed during the build (so they are not re-introduced)

- Idle animation burned ~17 % CPU on the emulator at vsync rate → throttled to ~10 fps, paused in background / battery saver / reduce motion.
- DST bug in game-day maths → rollover uses the *local* clock shift (unit-tested).
- UUID v7 ordering within one millisecond → monotonic counter added (RFC 9562).
- Late-added habit at 23:00 must not cost HP at 04:00 → creation day is never a miss.
- Notes: false conflicts from lagging provider mtimes; fixed by content comparison.
- Alarms: inexact `setAndAllowWhileIdle` got a one-hour window → use `setWindow` 10 min when exact alarms are not allowed.
- Phase 6: chart date labels truncated to one character; step-chart marker clipped at the right edge; "Notes created" showed 0 while the Hub showed 11 (now index-based); duplicate "Take off" button removed.

## What the repo does NOT contain

- No record of device-test findings from the owner's S21 sessions (the changelog has no "fixed after device test" entries). Any bug the owner has seen on the phone is **not documented**; collect them first (see `06_MOBILE_PLAYBOOK.md`).
- No git remote, no CI run history, no issue tracker.
