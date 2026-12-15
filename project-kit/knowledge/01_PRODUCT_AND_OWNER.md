# 01 — Product, owner and working agreements

## What Life RPG is

A **personal Android app** (sideloaded APK, one user, Samsung Galaxy S21) that turns real life into an RPG. A hero stands in the middle of the main screen (the **Hub**); real actions level the hero up: completing habits and tasks, writing notes, logging money, and *not* relapsing into bad habits.

- Current version: **0.6.1** (versionCode 11), built through **Phase 6** of 7 planned phases.
- Package/app id: `app.liferpg` (debug build adds `.debug`, so it never overwrites the real app). The GitHub copy `Chapkaaa/RPG_app` builds a **second app**, `app.liferpg.neon` ("Life RPG Neon"), that installs next to it; Kotlin packages and `namespace` stay `app.liferpg`.
- UI languages: Ukrainian (default) and English. Every user-visible string is a resource (`values/` = English, `values-uk/` = Ukrainian).
- Offline-first and local-only today: no accounts, no analytics, no network use.
- The original product spec is `LIFE_RPG_PROMPT.md` (in the repo root). It is still the product's "constitution" — if code and spec disagree, `DECISIONS.md` says which one won and why.

## The six Hub modules

| Tile | Module | What it does |
|---|---|---|
| Notes (top-left) | `feature:notes` | Notes are real `.md` files in a folder the user picks (Obsidian-compatible). Room is only an index/cache. |
| Habits (top-right) | `feature:habits` | Positive habits (schedules, strict flag, rest days) and negative "quit trackers" with a live counter and relapse logging. |
| Tasks (mid-left) | `feature:tasks` | Nested tasks, lists, tags, priority → XP. Kanban board postponed to Phase 7. |
| Finance (mid-right) | `feature:finance` | CoinKeeper/Saldo-style drag-and-drop board; integer minor units; UAH/USD with manual rates. |
| Crypto (bottom-left) | `feature:external_app` | Stub that launches another app by package name (the owner's future "OKX journal"). |
| Stats (bottom-right) | `feature:stats` + `feature:settings` | Stats, achievements, roadmap, season recap; Settings is reached from here. |

Hero, wardrobe, shop and achievements live in `feature:hero`; the game rules live in the pure-Kotlin `:game-engine`.

## The game in one paragraph

Five stats (STR, INT, DIS, WLT, WIL). Every habit/task is linked to one or more stats (since 0.6.1; XP is split equally between them). Feature modules append **events** to an append-only **ledger**; the engine turns events into **effects** (XP, stat XP, HP, credits, buffs). Hero state is *derived* from the ledger by replay, so the economy can be rebalanced and history re-scored. Hero level = `max(1, floor(sqrt(totalXP / 40)))`. HP ("Vitality") 0–100 drops on misses and relapses; total XP and hero level never decrease, stat levels can decay after 7 idle days. Details: `04_GAME_LOGIC.md`.

## Who the owner is and how they like to work

- Single owner/user, Ukrainian speaker, builds this for themselves and tests on their own Galaxy S21.
- Works in **phases**: a phase is "done" only when it compiles, unit tests are green, strict lint passes, a signed APK is produced, `DECISIONS.md` + `CHANGELOG.md` are updated, the work is committed locally, and a **"what to test on the S21" checklist** is given.
- Prefers that the assistant **decides sensibly and records the decision** in `DECISIONS.md` instead of asking questions mid-phase; asks only if something is truly blocking.
- Wants plain answers: what changed, what was verified, what was *not* verified.
- A designer's hand-off (`design/HANDOFF.md`, tokens in `design/project/tokens.json`) is the UI source of truth. Visual style: "Miami Night / Miami Day" neon-tech look, chamfered corners, Chakra Petch / Exo 2 / Inter / JetBrains Mono.

## Non-negotiable rules (from the owner)

1. **One signing key forever.** `signing/life-rpg-release.jks` (alias `liferpg`) + passwords in `local.properties`. Never regenerate, never commit, never paste secrets anywhere. Changing the key makes Android refuse updates and the owner would lose all app data. Cert SHA-256 starts `64:b5:d7:32…` and ends `…7e:b3`; every build must show the same.
2. `versionCode` only ever goes up (`scripts/build-release.sh` does it).
3. **Commit locally per phase; never push unless the owner asks.**
4. Never send the owner's personal data (email, name, project details) to outside services.
5. Money is integer minor units everywhere — never `Float`/`Double`.
6. Every entity has a UUID id and `createdAt/updatedAt/deletedAt` (soft delete). Sync-readiness is a design rule, not a later add-on.
7. UI never touches Room/DAOs directly; all data goes through repository interfaces.
8. No hard-coded user-visible strings; no colours outside design tokens.
9. Game numbers live in **one** place: `EconomyConfig`.
10. Nothing from commercial games' art; asset licences must allow commercial use and be recorded in `CREDITS.md`.

## Glossary

- **Game day** — local date shifted by the rollover hour (default 04:00), so 01:00 still belongs to "yesterday/today" as the owner perceives it. Stored as ISO `yyyy-MM-dd` on every event.
- **Ledger** — table `game_ledger`, one row per `GameEvent`, append-only; undo = soft delete + replay.
- **Effect** — engine output (XP / STAT_XP / HP / CREDITS / buff changes) cached in `game_effects` for the Economy log.
- **Replay** — recomputing `HeroState` from the ledger. Triggered by a changed `EconomyConfig` fingerprint (engine version), a late event, an undo, or an import.
- **Rest token** — one free per week; cancels one missed-habit penalty.
- **Vitality / HP** — 0–100; Tired < 30 (XP ×0.85), Exhausted at 0 (XP ×0.5, no credits).
- **Shaken** — 24 h debuff after a relapse (XP ×0.75). **On fire** — +10 % XP buff after a 7-day all-habits streak.
- **Quit tracker** — a negative habit with a "time since last relapse" counter.
- **Metrics** — `MetricsObserved` ledger events reporting the *current shape* of user data (e.g. number of notes) so achievements stay replayable.
- **CR** — credits, the soft currency (0.5 × XP).
