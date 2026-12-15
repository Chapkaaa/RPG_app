# Neon City — progress

Second app `app.liferpg.neon` ("Life RPG Neon"). Plan: `prompts/NEON_CITY_MASTER_PROMPT.md`. Spec: `project-kit/design-options/neon-city-spec.md`. Decisions: `DECISIONS.md` § 0.7 — Neon City.

| Phase | What | Status | Commit | versionCode | Not verified |
|---|---|---|---|---|---|
| 0 | Second app id/name, doc fixes, progress + copy registry, backup import test | done (built on the Mac) | `Neon 0:` | 12 (0.7.0-neon.0) | Run on the S21 |
| A | Miss twice, comeback quest, Static number, crits, `LegendSigned` model | done (Mac: 195 tests green, strict lint clean, signed APK) | `Neon A:` | 13 (0.7.0-neon.1) | S21; crit toast moved to phase B |
| B | Game section, character creation, Dossier, vows, weekly note | done (Mac: 206 tests green, strict lint clean, signed APK, cert 64:b5:d7:32…7e:b3) | `Neon B:` | 14 (0.7.0-neon.2) | Run on the S21 |
| C | Weekly board, chests, inventory, consumables | done (Mac: 221 tests green, strict lint clean, signed APK sha256 ebe8e3d1…64fc, cert 64:b5:d7:32…7e:b3) | `Neon C:` | 15 (0.7.0-neon.3) | Run on the S21 |
| D | City: rebuild tiers, light, NPC lines, gifts | done (Mac: 235 tests green, strict lint clean, signed APK sha256 aaf1c262…8afe, cert 64:b5:d7:32…7e:b3) | `Neon D:` | 16 (0.7.0-neon.4) | S21; board ×1.5 for dim districts not wired; no city graphics (phase G) |
| E | Campaign Acts I–II, real-reward shop, Roadmap → Chronicle | not started | | | |
| F | Acts III–IV, perks, contracts, secret quests, merchant, endless chronicles | not started | | | |
| G | Design-system "Game mode" extension and visuals | not started | | | |

## Baseline (phase 0)
- Imported from the original app at 0.6.1 (versionCode 11), Room v8, 178 `@Test` methods (counted, not yet run in this repo).
- Mac, 2026-12-15: `:game-engine:test testDebugUnitTest lintRelease` green, 178 tests, 0 failed; strict lint clean. APK `releases/life-rpg-neon-0.7.0-neon.0-phase-neon0.apk`, package `app.liferpg.neon`, versionCode 12, cert SHA-256 64:b5:d7:32…7e:b3.

## Open gaps carried forward
- Existing generated events (rollover, missed, clean day, reconciled finance/notes/metrics) still use random ids (sync gap 1 in `05_DATA_AND_SYNC.md`). Not touched by Neon City (N7).
