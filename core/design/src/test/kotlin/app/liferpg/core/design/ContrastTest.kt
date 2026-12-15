package app.liferpg.core.design

import com.google.common.truth.Truth.assertWithMessage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.io.File
import kotlin.math.pow

/**
 * HANDOFF §10: WCAG contrast of token pairs, computed from design-tokens.json (the exported
 * source the Kotlin palette is generated from). Fails the build if a text pair drops below 4.5:1.
 */
class ContrastTest {
    private val tokens: Map<String, Map<String, String>> by lazy {
        val root = Json.parseToJsonElement(File("design-tokens.json").readText()).jsonObject
        val list = root.getValue("color").jsonObject.getValue("tokens").jsonArray
        val out = mutableMapOf("dark" to mutableMapOf<String, String>(), "light" to mutableMapOf())
        val refs = mutableMapOf<String, String>()
        for (e in list) {
            val o = e.jsonObject
            val name = o.getValue("name").jsonPrimitive.content
            when (val v = o.getValue("value")) {
                is JsonObject -> listOf("dark", "light").forEach { out.getValue(it)[name] = v.getValue(it).jsonPrimitive.content }
                is JsonPrimitive -> refs[name] = v.content.trim('{', '}')
                else -> error("unexpected $name")
            }
        }
        refs.forEach { (n, ref) -> out.values.forEach { it[n] = it.getValue(ref) } }
        out
    }

    private fun lum(hex: String): Double {
        val h = hex.removePrefix("#")
        fun ch(i: Int): Double {
            val v = h.substring(i, i + 2).toInt(16) / 255.0
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch(0) + 0.7152 * ch(2) + 0.0722 * ch(4)
    }

    private fun ratio(fg: String, bg: String): Double {
        val a = lum(fg); val b = lum(bg)
        return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    }

    private fun check(theme: String, fgs: List<String>, bgs: List<String>, min: Double) {
        val t = tokens.getValue(theme)
        for (fg in fgs) for (bg in bgs) {
            val r = ratio(t.getValue(fg), t.getValue(bg))
            assertWithMessage("$theme: $fg on $bg = %.2f:1 (needs %.1f)".format(r, min)).that(r).isAtLeast(min)
        }
    }

    private val themes = listOf("dark", "light")
    private val coloured = listOf("primary", "secondary", "accent", "gold", "success", "warning", "danger",
        "stat-str", "stat-int", "stat-dis", "stat-wlt", "stat-wil")

    @Test fun `text and text-muted on every surface`() = themes.forEach {
        check(it, listOf("text", "text-muted"), listOf("bg", "surface", "surface-2", "surface-3"), 4.5)
    }

    @Test fun `coloured text on bg and surface`() = themes.forEach {
        check(it, coloured, listOf("bg", "surface"), 4.5)
    }

    @Test fun `on-primary on primary and accent`() = themes.forEach {
        check(it, listOf("on-primary"), listOf("primary", "accent"), 4.5)
    }

    @Test fun `focus ring is visible on bg, surface, surface-2`() = themes.forEach {
        check(it, listOf("focus-ring"), listOf("bg", "surface", "surface-2"), 3.0)
    }

    @Test fun `dark violet is usable for borders and icons`() =
        check("dark", listOf("violet"), listOf("bg"), 3.0)

    @Test fun `generated Kotlin palette matches design-tokens json`() {
        val kt = File("src/main/kotlin/app/liferpg/core/design/theme/LrPalette.kt").readText()
        for (theme in themes) {
            val block = kt.substringAfter("val $theme: Map<String, Color> = mapOf(").substringBefore(")\n")
            tokens.getValue(theme).forEach { (name, hex) ->
                val h = hex.removePrefix("#").uppercase()
                val argb = "0x" + (if (h.length == 8) h.substring(6) else "FF") + h.substring(0, 6)
                assertWithMessage("$theme/$name out of sync — run scripts/generate_design_tokens.py")
                    .that(block).contains("\"$name\" to Color($argb)")
            }
        }
    }
}
