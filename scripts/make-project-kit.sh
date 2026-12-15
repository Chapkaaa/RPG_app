#!/usr/bin/env bash
# Collects everything worth uploading to a Claude Project into ONE flat folder:
#   project-kit/upload/
# Run again whenever the code or docs changed. Never copies secrets (local.properties, signing/).
set -euo pipefail
cd "$(dirname "$0")/.."

OUT=project-kit/upload
rm -rf "$OUT"; mkdir -p "$OUT"

# 1. the kit's own knowledge files + the repo's living documents
cp project-kit/knowledge/*.md "$OUT"/
cp DECISIONS.md CHANGELOG.md LIFE_RPG_PROMPT.md ASSETS_TODO.md CREDITS.md "$OUT"/
cp README.md "$OUT/REPO_README.md"
cp design/HANDOFF.md "$OUT/DESIGN_HANDOFF.md"
cp version.properties "$OUT/version.properties.txt"

# 2. key source files, flattened: path/with/slashes -> path__with__slashes (so Claude sees the origin)
SRC=(
  # engine (pure Kotlin) — the heart of goal 2
  game-engine/src/main/kotlin/app/liferpg/game/*.kt
  game-engine/src/test/kotlin/app/liferpg/game/SixMonthSimulationTest.kt
  game-engine/src/test/kotlin/app/liferpg/game/XpRulesTest.kt
  game-engine/src/test/kotlin/app/liferpg/game/PenaltyRulesTest.kt
  game-engine/src/test/kotlin/app/liferpg/game/AchievementsTest.kt
  # data layer — the heart of goal 3
  core/data/src/main/kotlin/app/liferpg/core/data/common/SyncFields.kt
  core/data/src/main/kotlin/app/liferpg/core/data/common/Ids.kt
  core/data/src/main/kotlin/app/liferpg/core/data/db/LifeRpgDatabase.kt
  core/data/src/main/kotlin/app/liferpg/core/data/db/GameLedgerEntities.kt
  core/data/src/main/kotlin/app/liferpg/core/data/db/Phase2Entities.kt
  core/data/src/main/kotlin/app/liferpg/core/data/db/FinanceEntities.kt
  core/data/src/main/kotlin/app/liferpg/core/data/db/WardrobeEntities.kt
  core/data/src/main/kotlin/app/liferpg/core/data/game/GameRepository.kt
  core/data/src/main/kotlin/app/liferpg/core/data/game/GameRepositoryImpl.kt
  core/data/src/main/kotlin/app/liferpg/core/data/backup/BackupFormat.kt
  core/data/src/main/kotlin/app/liferpg/core/data/backup/BackupManager.kt
  core/data/src/main/kotlin/app/liferpg/core/data/progress/Stats.kt
  core/data/src/main/kotlin/app/liferpg/core/data/progress/Metrics.kt
  core/data/src/main/kotlin/app/liferpg/core/data/habits/HabitRules.kt
  core/data/src/main/kotlin/app/liferpg/core/data/habits/QuitRules.kt
  core/data/src/main/kotlin/app/liferpg/core/data/tasks/TaskRules.kt
  core/data/src/main/kotlin/app/liferpg/core/data/finance/FinanceRules.kt
  core/data/src/main/kotlin/app/liferpg/core/data/finance/FinanceGameSync.kt
  core/data/src/main/kotlin/app/liferpg/core/data/wardrobe/Wardrobe.kt
  core/data/src/main/assets/wardrobe/catalog.json
  core/data/schemas/app.liferpg.core.data.db.LifeRpgDatabase/7.json
  # build and module wiring
  settings.gradle.kts
  gradle/libs.versions.toml
  scripts/build-release.sh
)
for f in "${SRC[@]}"; do
  [[ -f "$f" ]] || { echo "missing: $f" >&2; continue; }
  flat="${f//\//__}"
  cp "$f" "$OUT/$flat"
done

# JSON/.kts/.sh/.properties are fine as-is; Claude Projects read them as text.
count=$(ls "$OUT" | wc -l | tr -d ' ')
size=$(du -sh "$OUT" | cut -f1)
echo "Prepared $count files ($size) in $OUT"
echo "Upload ALL of them to the Claude Project's knowledge; paste project-kit/PROJECT_INSTRUCTIONS.md into its instructions."
