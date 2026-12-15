# Life RPG — instructions for Claude Code

Personal Android app (Kotlin, Compose, Room, Hilt) + pure-Kotlin rules engine. Version 0.6.1, Phases 0–6 done. **This repo is the second app ("Life RPG Neon", `app.liferpg.neon`)**: the Neon City game layer is built here in phases from `prompts/NEON_CITY_MASTER_PROMPT.md`; progress in `NEON_CITY_PROGRESS.md`. Owner: one Ukrainian-speaking user; **reply in Ukrainian**, keep code/identifiers in English. Be brief: what changed, what was verified, what was not.

## Read first (in this order)
1. `project-kit/knowledge/01_PRODUCT_AND_OWNER.md` — product, rules, glossary
2. `project-kit/knowledge/02_ARCHITECTURE.md` — modules, data flow, build
3. `DECISIONS.md` — why things are the way they are (authoritative over the knowledge files)
4. Then by task: `04_GAME_LOGIC.md` (leveling), `05_DATA_AND_SYNC.md` (sync/desktop/server), `06_MOBILE_PLAYBOOK.md` (bugs), `07_ROADMAP_NEXT.md` (what to do next), `03_HISTORY.md` (past decisions and bugs).
If code and these files disagree, the code wins — fix the file.

## Hard rules
- **Signing key is permanent:** `signing/life-rpg-release.jks` + passwords in `local.properties`. Never regenerate, commit, print or upload them. Every APK must show the same cert SHA-256 (`64:b5:d7:32…7e:b3`).
- Commit locally when asked or at the end of a phase; **never push** unless the owner says so. Never send the owner's personal data to external services.
- Money = `Long` minor units. Every entity: UUID id + `createdAt/updatedAt/deletedAt`. UI → ViewModel → repository interface → DAO; never UI → DAO.
- All game numbers in `EconomyConfig`; rules in `:game-engine` (pure JVM). Changing rules changes the config fingerprint → full replay of history: say so, update tests (`SixMonthSimulationTest`), add a `DECISIONS.md` line.
- No hard-coded strings (add to `values/` and `values-uk/`), no colours outside design tokens, no art from commercial games.
- `versionCode` only goes up.

## Commands
```bash
./gradlew :game-engine:test testDebugUnitTest      # ~178 JVM tests
./gradlew lintRelease                               # strict: warnings are errors
scripts/build-release.sh <phase> <versionName>     # tests + lint + signed APK → releases/
scripts/make-project-kit.sh                         # rebuild project-kit/upload for a Claude Project
```
JDK 21 at `~/Library/Java/JavaVirtualMachines/jdk-21.0.13+9/Contents/Home`; Android SDK at `~/Library/Android/sdk`.

## Definition of done (every release)
Compiles · tests green · strict lint · signed APK with the same key · `DECISIONS.md` + `CHANGELOG.md` updated · local commit · "what to test on the S21" checklist · plain statement of what was not verified.

## Goals, in the owner's order
1. Improve/debug mobile. 2. Improve leveling logic. 3. Desktop version + sync server. They depend on each other — see `07_ROADMAP_NEXT.md` before starting.
