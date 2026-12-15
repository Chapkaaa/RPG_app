# 06 — Mobile improvement and debugging playbook (goal 1)

## First, collect the facts the repo does not have

The repo contains **no record of problems seen on the owner's Galaxy S21** (no device bug is mentioned in `CHANGELOG.md`/`DECISIONS.md`). Before fixing anything, ask the owner for a list and create `BUGS.md` (one line each: what happened, screen, steps, version, device, severity, status). Ask for: crashes, wrong numbers (XP/HP/credits/streaks), reminders that didn't ring, widgets that didn't update, laggy screens, text that clips, anything confusing.

## Known open items, limitations and untested areas

- **Season recap** screen (after 180 days) was never opened on a device; it was only reasoned about. Reach it with the Debug panel's fast-forward.
- **After "Reset hero only"** achievements that depend on current data (notes count, accounts, …) come back on the next change in those areas, not immediately.
- **Silent retroactive unlocks:** achievements earned before the 0.6.0 rebuild appear without the overlay (intentional).
- **Widgets** are approximations (Glance: no chamfer clip, no custom fonts, no gradients); counter widget shows days + hours only; refreshes on change and every 30 min.
- **Reminders** depend on the exact-alarm permission (off by default on Android 14+) and Samsung battery settings; the fallback is a 10-minute window. Real-world reliability on the S21 over several days is unproven.
- **Notes:** renaming a note does not rewrite `[[links]]` elsewhere; graph view not built; conflict copies are created, never merged.
- **Not built:** kanban board, quick-add task widget, notes graph (all Phase 7), real art (placeholders only), real Crypto integration (stub).
- **No instrumented tests**; UI regressions are only caught by hand. Process death/rotation robustness was a spec requirement and is mostly covered by `SavedStateHandle` in ViewModels, not by automated tests.
- **Performance** was measured once (idle animation CPU on the emulator). Hub open time, Notes scan on a large vault, and a large ledger replay are unmeasured.
- Release APK is not minified (minify off by design); size ≈ 14.8 MB.

## Debug tools that already exist

- **Developer tools:** Settings → About → tap the version 7× → *Debug panel* and *Design gallery* (both work in release builds).
- **Debug panel:** fire any game event; set stat/difficulty/streak; fast-forward 1/7/30 days through a persisted `DebugClock` plus the real catch-up; make skipped days "all done" or "missed"; vacation; rest token; rebuild hero; wipe; sample habits/tasks/finance demo; jump to next month; Avatar lab; "+2 000 XP" / "+5 000 CR". **Caution:** the clock offset affects the game clock, not alarms (alarms use the real wall clock).
- **Economy log** (Hero → Economy log): every XP/HP/credit change with its reason and modifiers — the first place to look when "the numbers look wrong".
- **Export/Import JSON** (Settings): complete state snapshot; useful for reproducing a bug on the emulator (`export on S21 → import on emulator`).
- **Replay safety net:** because hero state is derived, a wrong number is usually either a wrong *event* (check the ledger) or a wrong *rule* (add a failing unit test, fix, replay).

## Emulator/device workflow used so far

- AVD `Medium_Phone_API_37.0` (headless) driven with `adb`; helper scripts (`tap.sh`, `shot.sh`, `buyslot.sh`) lived in a session scratchpad and are **not** in the repo — recreate them if needed.
- Debug builds use applicationId suffix `.debug`, so they install beside the real app. Release APK installs over the previous one (same key) and keeps data.
- Useful `adb` checks: `adb logcat -s AndroidRuntime`, `adb shell dumpsys alarm | grep liferpg`, `adb shell dumpsys jobscheduler | grep liferpg`, `adb shell dumpsys appwidget`.

## Suggested order of work for goal 1

1. Get the owner's bug list → `BUGS.md`; reproduce each with a unit test where the cause is in rules, or a debug-panel recipe where it is UI.
2. Add crash/ANR visibility that doesn't need a network (local log file export from Settings) so device problems become reproducible.
3. Add a small number of instrumented/Compose UI smoke tests for the riskiest flows (habit complete → XP; finance drag → transaction; note save; reminder rescheduling).
4. Measure startup, Hub frame time, notes scan time and full-replay time with a large synthetic ledger (e.g. 2 years of events) and set budgets.
5. Accessibility/large-font pass (Hub was verified at 130 % font; other screens less so).
6. Then polish items (Phase 7): kanban, notes graph, link-rewrite on rename.

## Release checklist (every build)

`scripts/build-release.sh <phase> <version>` → tests + lint green → cert SHA-256 unchanged (`64:b5:d7:32…7e:b3`) → update `DECISIONS.md` + `CHANGELOG.md` → commit locally (do not push) → give the owner the APK path, install steps and a "what to test on the S21" list. Remind the owner to back up `signing/` and `local.properties`.
