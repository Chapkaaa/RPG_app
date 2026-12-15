# 07 — What comes next: the three goals

Status at the start of this kit: **0.6.0 / Phase 6 done**. The original plan's Phase 7 ("notes graph, kanban, polish, then planning for sync") is the entry point. The owner's three goals, in their order:

1. Improve and debug the mobile version.
2. Improve the leveling/progression logic.
3. Ship a desktop version and a server for synchronisation.

Goals interact: **changing game logic (2) forces a replay on every install and must precede or be designed together with sync (3)**, because once two devices share a ledger, every rule change re-scores shared history. Goal 1 findings feed both.

## Suggested sequence

### Step A — Stabilise (goal 1) · small, do first
- Collect the S21 bug list → `BUGS.md` (see `06_MOBILE_PLAYBOOK.md`).
- Fix by severity; each fix gets a unit test when the cause is in rules.
- Add local log export; measure startup/replay/notes scan.
- Release as 0.6.x (`phase6-fix1`, …) with a checklist each time.

### Step B — Understand the real data (bridge to goal 2)
- Export the owner's JSON backup. Write a read-only analysis script/test that, from the real ledger, reports: XP/day distribution, share of XP per stat and per source, how often the 400 cap bites, HP over time, credits earned vs spent, achievements unlocked and when, streak lengths.
- Compare with `SixMonthSimulationTest`'s synthetic plans. Update the calibration to match reality.

### Step C — Rework progression (goal 2)
- Work through the hypotheses in `04_GAME_LOGIC.md` with the owner; pick a few, not all. Each change = an `EconomyConfig`/engine change + tests + a simulation run + a `DECISIONS.md` entry + an engine-version bump (full replay).
- Candidate themes: level curve and a real late-game plan (the unused `softCapLevel`); making hero level reflect stat balance; stronger, felt consequences for failure; anti-inflation of self-assigned difficulty; credit sinks/new content so the economy doesn't dead-end; per-source caps; seasonal/prestige loop for after "level 22 at month 6".
- Decide the **retroactive policy** before shipping: does re-scoring history change owned items/credits? (Credits are derived — a rebalance could make them negative.)
- Keep the owner's calibration promise unless they change it: ~110 XP/day ⇒ L9/12/15/18/20/22 at months 1–6.

### Step D — Make the model sync-safe (prep for goal 3, still Android-only)
- Deterministic ids for derived events; rollover hour as shared state; idempotent reconciliation; a `SyncRepository` seam; exercise `BackupMigrations`; extract pure code into JVM modules. Details and gap list in `05_DATA_AND_SYNC.md`.
- Add golden test vectors (ledger → expected `HeroState`).

### Step E — Server + desktop (goal 3)
- Spike A: tiny server (push/pull by cursor, token auth) + Android sync client behind a debug switch; sync two emulators.
- Spike B: desktop shell (Compose Desktop) reading the shared engine and showing hero + habits; prove replay equality with golden vectors.
- Then widen feature coverage on desktop; decide notes strategy (shared vault vs server).
- Security/ops: TLS, backups of the server DB, token rotation, rate limits; the Android app will need `INTERNET` permission and an opt-in sync toggle (it is currently fully offline and has no network permission).

## Definition of done for any step
Compiles · unit tests green · strict lint · signed APK with the *same key* · `DECISIONS.md` + `CHANGELOG.md` updated · committed locally (no push unless asked) · a "what to test on the S21" checklist · a plain statement of what was *not* verified.

## Risks to keep in mind
- Replaying with new rules silently rewrites history (levels, credits). Always preview the diff (old vs new hero) before releasing.
- Two engines (Kotlin + anything else) drift; prefer one codebase or shared golden vectors.
- Key loss = data loss: the S21 cannot update the app if the signing key is lost. The same applies to any server token/credential model — plan backup/recovery.
- `core:data` is large (7.9k lines in main for engine+data together) and mixes concerns; refactor in small, tested steps.
