# 04 — Game logic (leveling, economy, penalties)

Source of truth for numbers: `game-engine/src/main/kotlin/app/liferpg/game/EconomyConfig.kt`. Source of truth for behaviour: `GameEngine.kt` (519 lines; the `Builder` class does the work) and `Achievements.kt`. Calibration harness: `SixMonthSimulationTest`. If this file disagrees with the code, the code wins — fix this file.

> **Neon City (0.7, second app):** new game layer per `project-kit/design-options/neon-city-spec.md` and `DECISIONS.md` § 0.7 — Neon City. This file describes the engine as of 0.6.1.

## The pipeline

`GameEngine.apply(state, event) → (state', effects)`; `replay()` sorts by `(occurredAt, priority, id)`, so the same ledger always gives the same hero. Replays are deterministic and tested with shuffled input and snapshot + tail replay.

### Levels
- Cumulative XP for level L = `40·L²`; `level = max(1, floor(sqrt(xp/40)))` (exact integer sqrt). Examples: L2 = 160, L5 = 1 000, L10 = 4 000, L20 = 16 000, L30 = 36 000, L50 = 100 000.
- XP needed for the *next* level grows linearly: ≈ 80·L + 40.
- Hero level and each stat level use the same curve (hero XP and stat XP are credited with the *same* amount).
- `softCapLevel = 50` exists in the config but **nothing reads it** — there is no level-50 soft cap in the code.

### XP for one gain (`gainXp`)
`base × rule modifiers × Shaken × (Exhausted | Tired) × On fire → daily soft cap → round(half-up)`; then credits = round(xp × 50 %) unless Exhausted.

| Piece | Value |
|---|---|
| Base XP by difficulty | Trivial 5 · Easy 10 · Medium 20 · Hard 40 |
| Habit streak bonus | +2 % per *previous* consecutive completed period, cap +50 % (cap reached at streak 26) |
| Task: all subtasks done | parent +20 % (any depth) |
| Task: overdue | 50 % |
| Notes (INT) | new note +5; daily note (≥ 50 own words) +10 once/day; cap 30 base XP/day from notes |
| Finance (WLT) | first transaction of the day +5; budget kept (per category per closed month) +30; savings goal +100 |
| Shaken | ×0.75 for 24 h after a relapse |
| Tired (HP < 30) | ×0.85 |
| Exhausted (HP 0, until HP ≥ 30) | ×0.5 and **no credits** |
| On fire (7-day all-habits streak) | ×1.10 |
| Daily soft cap | after 400 XP in a game day the rest of that day is ×0.25 |
| Achievement rewards | bypass buffs and the soft cap: Common 25 XP/50 CR, Rare 75/150, Epic 200/400, Legendary 500/1000 |

### HP, penalties, forgiveness
- HP 0–100, start 100. Missed strict habit: HP −2/−4/−8/−12 (Trivial→Hard) and linked-stat XP −50 % of what completion would have given. Misses settle at that day's rollover so a rest token can cancel the most expensive one.
- Relapse: HP −10 (minor) / −25 (major); stat XP (default WIL) −5 × base XP of the habit; quit counter resets (best kept); Shaken for 24 h.
- Recovery: +8 HP at rollover if the day had a **user** action; Hard completion +3 HP immediately.
- Inactivity decay: a stat idle for > 7 days loses ⌈2 %⌉ of its XP per day, never more than one level per 7-day window, never below level 1. Hero level is never affected.
- Rest tokens: 1 per week (auto-applied to the costliest miss, or manual `RestTokenApplied` refund). Grace: no penalties/decay for the first 3 game days. Vacation: pauses penalties and decay between two dates.
- Clean days on quit trackers auto-credit base XP at rollover; milestones at 1/3/7/14/30/60/90/180/365 days give bonus XP 10/20/40/60/100/150/200/300/500.

### Achievements
39 data-driven definitions in `Achievements.all`, evaluated at the end of every event (`Builder.finish()`), idempotent through `state.unlocked[id] = day`. Two kinds of inputs: **counters** the reducer maintains from events (streaks, tasks done, clean periods, Back on the Horse, Phoenix, …) and **metrics** reported by `MetricsReporter` as `MetricsObserved` events (notes, links, words, tags, accounts, overdue tasks, slots filled, …). Hidden: "Back on the Horse", "Phoenix" (`???` until unlocked).

### Wardrobe economy
35 items, 4 rarities (common 150–400 CR, rare 600–1 500, epic 2 500–5 000, legendary achievement-only/~10 000). Slots open by hero level: head/torso/legs/feet 1, face/accessory 10, back 13, aura 16, background 19. Credits can't go negative.

### Roadmap targets (config, not UI)
Month 1…6 → level 9 / 12 / 15 / 18 / 20 / 22 at ≈ 110 XP/day.

## Calibration status (measured, `SixMonthSimulationTest`)

~110 XP/day → levels **8 / 12 / 15 / 18 / 20 / 22** at months 1–6 (month 1 is one level low while streak bonuses ramp up), ≈ 10 238 CR in 6 months. ~80 XP/day → level 18 at 6 months. Within ±1 of the spec table. The simulation uses *synthetic* day plans — it has never been compared with the owner's real usage data.

## Observations worth investigating for "improve the leveling" (hypotheses, not conclusions)

These come from reading the config and engine; each needs real data or a simulation before changing anything.

1. **Curve shape.** Linear XP-per-level means the 6-month curve flattens naturally: L22 at ~110/day, L30 ≈ 11 months, L50 ≈ 2.5 years. Is that the intended long-term feel? The unused `softCapLevel` shows a late-game decision was deferred.
2. **Hero level ignores balance.** Hero XP is the plain sum of all gains; stats only decorate. A hero can be level 20 with four neglected stats (the "Balanced" achievement is the only incentive). Options: hero level from stat levels, weighted XP, or diminishing returns per stat per day.
3. **Penalty/reward asymmetry.** Misses cost HP and *stat* XP, never total XP/level; decay never touches hero level. "Progress is hard to lose" is by design, but check whether the only real consequence of failing (HP) is felt: HP recovers +8/day and low HP only scales XP by 0.85/0.5.
4. **Difficulty is self-assigned** (Trivial…Hard, plus task priority). Nothing stops inflating difficulty. The 400 XP soft cap is the only brake. Consider caps per source, or "effort" signals (time, streak, variance).
5. **Soft cap vs. normal days.** Normal days are 80–120 XP, so the 400 cap almost never bites; it only matters for bulk-logging. Check if it should scale with level.
6. **Credit economy.** 0.5 CR/XP ⇒ ~10 k CR in 6 months, while the priced catalogue totals 35 550 CR (12 common 2 750, 12 rare 12 500, 6 epic 20 300; the 5 legendary items are achievement-only) and nothing else consumes credits. After the wardrobe is bought, credits are meaningless — design sinks or new content.
7. **Streak bonus** counts *previous* periods and caps at +50 %; weekly/monthly habits reach the cap far slower than daily ones in real time.
8. **Notes cap (30 INT/day)** and **finance +5 WLT** are small versus habits/tasks; WLT and INT levels will lag STR/DIS/WIL for most real usage patterns. Compare stat levels in real data.
9. **Month-1 shortfall** (level 8 vs target 9) is a known, documented tolerance.

## How to change the logic safely

1. Edit `EconomyConfig` (numbers) or `GameEngine.Builder` (rules). Never hard-code numbers elsewhere.
2. Update/extend tests: `XpRulesTest`, `PenaltyRulesTest`, `DecayBuffReplayTest`, `AchievementsTest`, and re-run `SixMonthSimulationTest`; adjust its expected levels deliberately and say why in `DECISIONS.md`.
3. Bump the engine version / config fingerprint so every install replays once. Replaying re-scores *all history* — warn the owner that levels, credits and even owned-item affordability can change retroactively (credits could go negative after a rebalance: decide the policy first).
4. Achievements added later must be pure functions of counters/metrics so they stay replayable.
