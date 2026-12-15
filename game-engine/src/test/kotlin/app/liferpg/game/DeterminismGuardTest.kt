package app.liferpg.game

import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import java.io.File

/** DECISIONS 0.7 N5: the engine may only use [GameRng]; any other randomness breaks replay. */
class DeterminismGuardTest {
    @Test fun `engine sources use no unseeded randomness`() {
        val root = listOf(File("src/main/kotlin"), File("game-engine/src/main/kotlin")).first { it.isDirectory }
        val banned = listOf("java.util.Random", "Math.random", "kotlin.random.Random", "Random.Default", "Random(", "UUID.randomUUID", "System.currentTimeMillis", "Instant.now", "LocalDate.now")
        root.walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            val text = f.readText()
            banned.forEach { b -> assertWithMessage("${f.name} uses $b").that(text.contains(b)).isFalse() }
        }
    }
}
