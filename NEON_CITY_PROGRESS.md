# Neon City — progress

Second app `app.liferpg.neon` ("Life RPG Neon"). Plan: `prompts/NEON_CITY_MASTER_PROMPT.md`. Spec: `project-kit/design-options/neon-city-spec.md`. Decisions: `DECISIONS.md` § 0.7 — Neon City.

| Phase | What | Status | Commit | versionCode | Not verified |
|---|---|---|---|---|---|
| 0 | Second app id/name, doc fixes, progress + copy registry, backup import test | code done; build pending on Mac | see `git log` (`Neon 0:`) | — (set by build-release.sh) | Gradle build, tests, lint, APK: the cloud session has no Android SDK and no access to Google Maven |
| A | Miss twice, comeback quest, Static number, crits, `LegendSigned` model | not started | | | |
| B | Game section, character creation, Dossier, vows, weekly note | not started | | | |
| C | Weekly board, chests, inventory, consumables | not started | | | |
| D | City: rebuild tiers, light, NPC lines | not started | | | |
| E | Campaign Acts I–II, real-reward shop, Roadmap → Chronicle | not started | | | |
| F | Acts III–IV, perks, contracts, secret quests, merchant, endless chronicles | not started | | | |
| G | Design-system "Game mode" extension and visuals | not started | | | |

## Baseline (phase 0)
- Imported from the original app at 0.6.1 (versionCode 11), Room v8, 178 `@Test` methods (counted, not yet run in this repo).
- To do on the Mac before phase A: `./gradlew :game-engine:test testDebugUnitTest lintRelease`, then `scripts/build-release.sh phase-neon0 0.7.0-neon.0`; record results here.

## Open gaps carried forward
- Existing generated events (rollover, missed, clean day, reconciled finance/notes/metrics) still use random ids (sync gap 1 in `05_DATA_AND_SYNC.md`). Not touched by Neon City (N7).
