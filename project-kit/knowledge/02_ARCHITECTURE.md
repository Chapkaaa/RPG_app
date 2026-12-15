# 02 — Architecture and build

## Stack (versions as of 0.6.0, from `gradle/libs.versions.toml`)

JDK 21 (Temurin, user-level install), Gradle 9.9.1, AGP 9.5.1 (built-in Kotlin — Android modules do **not** apply the Kotlin Android plugin), Kotlin 2.4.21, KSP 2.3.14, Hilt 2.60.1, Compose BOM 2026.09.00, Room 2.8.x (deliberately not Room 3; "revisit when sync work starts"), DataStore, WorkManager, Glance (widgets), type-safe Navigation Compose, kotlinx.serialization, Coil. compileSdk/targetSdk 37, **minSdk 26**.

## Modules and dependencies

```
app ──► core:design, core:data, feature:* (all of them)
core:data ──► game-engine
feature:hub ──► feature:hero, feature:tasks
feature:habits, tasks, widgets, stats, debug ──► feature:hero   (shared GameText vocabulary + avatar)
feature:hero, finance, notes, reminders, settings, external_app ──► (core only)
core:design, game-engine ──► (nothing)
```

| Module | Pure JVM? | Role |
|---|---|---|
| `:game-engine` | **yes** (only kotlinx.serialization + java.time) | The whole rules engine: events, reducer, economy config, levels, achievements, insights. Fully unit-tested. **The most portable asset for desktop/server work.** |
| `:core:data` | no (Room, DataStore, SAF, Hilt) | Entities/DAOs, repositories, backup, settings, plus a lot of *pure* rule code (`habits/HabitRules`, `QuitRules`, `HabitsRollover`, `tasks/TaskRules`, `finance/FinanceRules`, `finance/Money`, `progress/Stats`, notes `Markdown`/`MdEdit`/`NoteStore`) that has no Android imports and is tested on the JVM. |
| `:core:design` | no | Miami design system: tokens (generated), theme, components, charts, avatar-related drawing, icons (Lucide, ISC). |
| `:feature:*` | no | One module per screen group; ViewModels + Compose UI + navigation graph fragments. |
| `:app` | no | `MainActivity` (AppCompatActivity for per-app locales), `MainViewModel` (level-up/achievement overlays), NavHost, Hilt wiring, notifications/boot receivers. |

Convention plugins in `build-logic/` keep each module's `build.gradle.kts` to a few lines (`liferpg.android.feature` etc.). Lint is strict (`warningsAsErrors`) in every module; only `ObsoleteLintCustomCheck` is disabled.

## Data flow (the part to understand first)

```
UI (Compose) → ViewModel → Repository (interface) → Room DAO / DataStore / SAF
                                   │
                                   └─► GameRepository.record(event) ──► game_ledger (append-only)
                                                                     └► GameEngine.apply / replay
                                                                          └► HeroState snapshot (app_meta) + game_effects cache
```

- Modules **never** change hero state. They only record events (`HabitCompleted`, `TaskCompleted`, `TransactionLogged`, …).
- One completion path: in-app tap, Habits widget and the "Mark done" notification all go through `HabitActions.complete() → HabitsRepository.markDone() → HabitCompleted` (`SameEventPathTest` proves identical XP).
- **Reconciliation pattern** (Finance, Notes, Metrics): instead of firing an event once, a sync object derives the events that *should* exist from the data and retracts/adds the difference in one ledger `replace`. This keeps edits/deletes from leaving orphan bonuses.
- Day rollover: `GameRepositoryImpl` catch-up runs on every `MainActivity.onStart` and in a 6-hourly WorkManager job (idempotent, max 400 days). It generates day-closing events (missed habits, clean days, `DayRollover`) stamped 1 ms before the rollover instant.

## Persistence

- **Room DB `liferpg.db`, version 8**, additive auto-migrations 1→2→…→8 (schema JSON in `core/data/schemas/…/8.json`; v8 = 0.6.1 multi-stat column in habits and tasks). No destructive fallback. Tables: `app_meta`, `game_ledger`, `game_effects`, `tags`, `habits`, `habit_entries`, `habit_relapses`, `task_lists`, `tasks`, `fin_accounts`, `fin_categories`, `fin_budgets`, `fin_transactions`, `fin_goals`, `notes`, `note_folders`, `note_tags`, `note_links`, `notes_fts` (FTS4), `wardrobe_items`, `wardrobe_owned`, `wardrobe_equipped`.
- **DataStore**: app settings (language, theme, base currency + rates, notification settings, rollover hour, notes folder name, crypto package; the notes folder itself is a persisted SAF permission grant). Device-specific; part of the JSON backup's `settings` section except the notes folder.
- **Notes**: `.md` files via the Storage Access Framework are the source of truth; Room only caches the index. `NoteFs` interface hides SAF so file logic is tested on an in-memory filesystem.
- **Wardrobe catalogue**: `core/data/src/main/assets/wardrobe/catalog.json` (35 items), seeded into Room, versioned.
- **JSON backup**: envelope `{format:"life-rpg-backup", schemaVersion:1, appVersion, exportedAt, sections{}}`; each module contributes a section through a Hilt `@IntoSet BackupContributor`; unknown fields/sections are ignored on import. Notes are not in the backup (the folder is their backup). Android Auto Backup is disabled on purpose.

## Build, test, release

```bash
scripts/build-release.sh <phase-label> [versionName]   # e.g. phase6 0.6.0
```

Runs `:game-engine:test testDebugUnitTest lintRelease assembleRelease`, bumps `versionCode` in `version.properties`, verifies the cert with `apksigner`, copies to `releases/life-rpg-<versionName>-<phase>.apk`. It refuses to build if `local.properties` has no signing config (no silent debug-signing fallback). `.github/workflows/build.yml` is an optional CI path (needs 4 secrets; never configured).

- **178 unit tests** (count of `@Test` at 0.7.0-neon.0), all JVM. Key suites: `XpRulesTest`, `PenaltyRulesTest`, `DecayBuffReplayTest`, `AchievementsTest`, `LevelsAndClockTest`, `SixMonthSimulationTest` (calibration harness), `HabitRolloverEngineTest`, `FinanceRulesTest`, `FinanceGameSyncTest`, `NotesTest`, `NotifyTest`, `ProgressTest`, `BackupManagerTest`, `GameRepositoryTest`, `ContrastTest` (fails the build if a text colour pair drops under 4.5:1).
- There are **no instrumented (on-device) tests**. UI verification so far = emulator (AVD `Medium_Phone_API_37.0`, headless) + the owner's S21.
- Design tokens: edit `design/project/tokens.json`, run `python3 scripts/generate_design_tokens.py`; a unit test fails if `LrPalette.kt` drifts from the JSON.

## Things that are easy to get wrong

- AGP 9 built-in Kotlin: don't add `org.jetbrains.kotlin.android`.
- `nonTransitiveRClass=true`: use `import …feature.hero.R as HeroR` for another module's resources.
- Composables can't be invoked inside non-composable lambdas (precompute strings).
- Resource strings: `\???` must be escaped; plurals lint (`PluralsCandidate`) is an error under `warningsAsErrors`.
- JVM signature clashes between overloads need `@JvmName`.
- Changing `EconomyConfig` or engine logic changes the config fingerprint → every device does one full replay on next start (this is intended; bump the engine version when rules change).
- `core:data` mixes Android code and pure rules in one module. For desktop/server reuse the pure parts must be extracted first (see `05_DATA_AND_SYNC.md`).
