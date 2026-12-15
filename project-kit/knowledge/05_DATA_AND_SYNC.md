# 05 — Data model and the road to sync, desktop and a server

Everything below that says "today" was read from the code at 0.6.0. Everything under "Proposal" or "Open questions" is a design suggestion, not a decision — record the decision in `DECISIONS.md` when the owner makes it.

## What is already sync-ready (today)

- **UUID v7 ids** (`Ids.newId()`, time-ordered, monotonic inside one millisecond) stored as TEXT on every table.
- **`SyncFields`** (`id, createdAt, updatedAt, deletedAt?`, epoch millis UTC) is implemented by every entity: ledger, habits, entries, relapses, tasks, lists, tags, all `fin_*` tables, notes index tables, wardrobe tables. Deletes are soft deletes.
- **The game ledger is append-only** with soft-delete undo. A union of two devices' ledgers is a valid ledger; hero state is derived by replay, so no hero state needs to be merged.
- **Backup format** is a versioned envelope with named sections and forward-compatible import (`BackupFile`, `BackupContributor`). It is effectively a "full snapshot" wire format already.
- **Repositories are interfaces**; UI never touches DAOs.
- **Pure rule code** with no Android imports: all of `:game-engine`, plus in `core:data` the `habits/*Rules`, `tasks/TaskRules`, `finance/FinanceRules`+`Money`, `progress/Stats`, `notes/Markdown`+`MdEdit`+`NoteStore`.

## What is NOT sync-ready (known gaps)

1. **Derived events have random ids.** `DayRollover`, missed-habit, clean-day and reconciled finance/notes/metrics events are created on each device with `Ids.newId()`. Two devices catching up the same day would each emit their own rollover → **duplicates** in a merged ledger (double HP recovery, double penalties). Needs either deterministic ids (e.g. UUIDv5 of `type + day + sourceId`) or a single "authority" that emits day-closing events.
2. **Game clock.** `DebugClock` offset and the per-device rollover hour setting: devices with different rollover hours disagree about which game day an event belongs to. The rollover hour must become a synced setting (or a ledger event).
3. **Reconciliation retracts events** (`replace` = soft-delete old + insert new). On two devices this can ping-pong (each retracts the other's reconciled events). Needs deterministic ids + idempotent reconcile.
4. **Late-event replay.** A pulled event older than `HeroState.lastKey` forces a full replay (already supported, cost grows with ledger size). Fine for a personal ledger (thousands of events), but measure.
5. **Settings live in DataStore**, not Room, and are device-specific (notes folder grant, notification times, crypto package). Decide which are per-user (language, base currency, rates, rollover hour) vs per-device.
6. **Notes** are files. They are not in the backup and not in any table that would be synced; the index is a per-device cache. Desktop would read the same vault (Syncthing/Obsidian/own sync).
7. **Wardrobe**: owned/equipped rows are syncable; the catalogue is seeded from `assets/wardrobe/catalog.json` (versioned) — it must stay identical across clients (ship it with each client or serve it).
8. **`game_effects` and the hero snapshot** (`app_meta`) are caches — never sync them; rebuild by replay.
9. **No auth, no network layer, no conflict policy** exist. `INTERNET` is not even requested.
10. **Backup `schemaVersion` is 1** and `BackupMigrations` is empty — no migration has ever been exercised.
11. `core:data` is an Android module: Room (KMP-capable from 2.7, so possible), DataStore, SAF, Hilt. A desktop client cannot depend on it as is.

## Entity map (what would be synced)

| Table | Mutable? | Suggested merge rule |
|---|---|---|
| `game_ledger` | append-only (+ soft delete) | set-union by id; tombstone wins |
| `habits`, `tasks`, `task_lists`, `tags`, `fin_*` | yes | per-row last-writer-wins on `updatedAt` (per-field later if needed) |
| `habit_entries` | one state per habit per game day | LWW on row; key = (habitId, day) → make id deterministic |
| `habit_relapses` | append-mostly | union by id |
| `wardrobe_owned` | append-only | union; also derivable from `ItemPurchased` events |
| `wardrobe_equipped` | one row per slot | LWW |
| `notes*`, `note_*`, `notes_fts` | cache | not synced (files are) |
| `game_effects`, `app_meta` | cache | not synced |

## Proposal for goal 3 (desktop + server) — to be validated, not decided

**Server (VPS):** small HTTP service with per-user auth (single user ⇒ one long-lived token or passkey; add TLS). Endpoints: `POST /sync/push` (batch of changed rows per table since cursor), `GET /sync/pull?since=<cursor>`; the server stores rows verbatim plus a monotonically increasing server cursor, and is **dumb about game rules** (it never replays; clients do). Storage: SQLite or Postgres with a table per entity or one `(table, id, json, updatedAt, deletedAt, cursor)` table. Start with "full snapshot + incremental changes since cursor".

**Why this fits the app:** the ledger is already event-sourced, so conflicts are limited to the handful of mutable tables; hero state is recomputed on each client.

**Prerequisites in the Android app (do these first, they are valuable even without a server):**
1. Deterministic ids for derived events (gap 1) + tests that two catch-ups produce identical ledgers.
2. Move rollover hour (and other per-user settings) into synced state.
3. Introduce a `SyncRepository` interface and a `change_log`/`dirty` marker (or use `updatedAt > lastSyncedAt`), plus a "sync status" in Settings.
4. Exercise `BackupMigrations` with a schemaVersion 2 to prove the migration path.
5. Extract pure code (engine + rules) into JVM modules usable from desktop/server.

**Desktop client options (decide with a spike):**
- **A. Kotlin Multiplatform / Compose Desktop (recommended to evaluate first):** `:game-engine` is already pure JVM; extract the pure rules from `core:data` into a `:core:domain`/`:rules` module; Room KMP or SQLDelight for persistence; Compose Multiplatform for UI. Pros: one rules codebase, no logic drift. Cons: `core:design` uses Android resources/fonts/Glance-specific code and must be ported; AGP 9 + KMP plugin interplay needs checking.
- **B. Web/Electron/Tauri + TypeScript:** reimplement the engine. Pros: easy UI iteration, can double as a web client. Cons: two engines that must stay bit-identical (the replay determinism is the whole point) — only acceptable if the engine is compiled to a shared artifact (e.g. Kotlin/JS or WASM) or covered by shared golden test vectors.
- **C. Server-side engine:** the server replays the ledger and serves hero state; clients are thin. Cons: breaks offline-first.

**Golden test vectors idea:** export a ledger + expected `HeroState` JSON from the Kotlin tests; any second implementation (or the server) must reproduce it exactly.

## Open questions to ask the owner before building

- Is this single-user forever, or could the server host more users?
- Must the desktop work fully offline (yes/no)? Which features are required on desktop (all six modules, or Notes/Tasks/Finance/Stats first)?
- Where do notes live on desktop — the same Obsidian vault (Syncthing) or inside the sync server?
- What happens to the owner's existing data: first sync = upload from the S21 (source of truth)?
- Acceptable server stack/ops on the VPS (language, DB, backups, domain/TLS)?
- Should rebalancing (changing `EconomyConfig`) re-score history on all devices simultaneously (config in the synced state)?
