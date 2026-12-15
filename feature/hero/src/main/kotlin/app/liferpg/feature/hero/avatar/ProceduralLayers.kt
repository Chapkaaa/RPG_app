package app.liferpg.feature.hero.avatar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import app.liferpg.game.Mood

/**
 * Art palette for the *placeholder* avatar (content, not UI chrome): fabric and skin tones are
 * art constants; every neon/trim colour comes from the design tokens via [AvatarInk].
 * Replaced wholesale when real layer assets are dropped into assets/avatar/ (see ASSETS_TODO.md).
 */
internal object AvatarArt {
    val skin = Color(0xFFC99A78)
    val skinShade = Color(0xFFA87B5C)
    val hair = Color(0xFF1E1A24)
    val jacket = Color(0xFF2B2440)
    val jacketShade = Color(0xFF221C33)
    val pants = Color(0xFF242032)
    val boots = Color(0xFF15121D)
    val sole = Color(0xFF4A425E)
    val eye = Color(0xFF1A1424)
}

/** Token colours the avatar may use (passed in from the theme). */
data class AvatarInk(
    val trim: Color,      // secondary (cyan)
    val accent: Color,    // primary (magenta)
    val gold: Color,      // gold-fill
    val wil: Color,       // stat-wil
    val int: Color,       // stat-int
    val outline: Color,   // stroke around the silhouette
)

/** Unit → pixel mapping for the 100 × 212 avatar box, bottom-centred in the draw area. */
internal class AvatarSpace(scope: DrawScope) {
    val s: Float = minOf(scope.size.width / 100f, scope.size.height / 212f)
    private val ox = (scope.size.width - 100f * s) / 2f
    private val oy = scope.size.height - 212f * s
    fun p(x: Float, y: Float) = Offset(ox + x * s, oy + y * s)
    fun poly(vararg xy: Float): Path = Path().apply {
        for (i in xy.indices step 2) {
            val o = p(xy[i], xy[i + 1])
            if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
        }
        close()
    }
    fun size(w: Float, h: Float) = Size(w * s, h * s)
}

/** One procedural drawer per item id (or per tier overlay). */
internal fun interface LayerDrawer {
    fun DrawScope.draw(space: AvatarSpace, pose: AvatarPose, ink: AvatarInk, blink: Boolean)
}

internal object ProceduralLayers {

    internal fun DrawScope.outlined(space: AvatarSpace, path: Path, fill: Color, ink: AvatarInk, width: Float = 1.2f) {
        drawPath(path, fill)
        drawPath(path, ink.outline, style = Stroke(width * space.s))
    }

    /** Built-in starter layers plus every wardrobe item ([WardrobeArt]). */
    val items: Map<String, LayerDrawer> by lazy { starter + WardrobeArt.items }

    private val starter: Map<String, LayerDrawer> = mapOf(
        // ---------------------------------------------------------------- BODY: skin, neck, hands, eyes
        "body_base" to LayerDrawer { sp, pose, ink, blink ->
            val cx = pose.cx + pose.headLean
            val hy = pose.headY
            // neck
            drawPath(sp.poly(45f, hy + 14f, 55f, hy + 14f, 56f, pose.shoulderY, 44f, pose.shoulderY), AvatarArt.skinShade)
            // head
            val head = sp.poly(
                cx - 8f, hy - 12f, cx, hy - 16f, cx + 8f, hy - 12f, cx + 10f, hy, cx + 7f, hy + 12f,
                cx, hy + 16f, cx - 7f, hy + 12f, cx - 10f, hy,
            )
            outlined(sp, head, AvatarArt.skin, ink)
            // hands
            val handY = 118f + (if (pose.mood == Mood.EXHAUSTED) 3f else 0f)
            val lx = pose.cx - pose.shoulderHalf - pose.armWidth * 0.3f
            val rx = pose.cx + pose.shoulderHalf + pose.armWidth * 0.3f
            drawOval(AvatarArt.skin, sp.p(lx - 3.5f, handY), sp.size(7f, 8f))
            drawOval(AvatarArt.skin, sp.p(rx - 3.5f, handY), sp.size(7f, 8f))
            // eyes (glow with Will tier ≥ 2)
            val eyeY = hy - 1f
            val glowing = pose.wilTier >= 2
            val eyeColor = if (glowing) ink.wil else AvatarArt.eye
            if (glowing) {
                val r = (2.5f + pose.wilTier * 0.6f) * sp.s
                drawCircle(ink.wil.copy(alpha = 0.35f), r * 1.6f, sp.p(cx - 4f, eyeY))
                drawCircle(ink.wil.copy(alpha = 0.35f), r * 1.6f, sp.p(cx + 4f, eyeY))
            }
            if (blink) {
                drawLine(eyeColor, sp.p(cx - 6f, eyeY), sp.p(cx - 2f, eyeY), 1.2f * sp.s)
                drawLine(eyeColor, sp.p(cx + 2f, eyeY), sp.p(cx + 6f, eyeY), 1.2f * sp.s)
            } else {
                drawOval(eyeColor, sp.p(cx - 5.5f, eyeY - 1.2f), sp.size(3f, 2.4f))
                drawOval(eyeColor, sp.p(cx + 2.5f, eyeY - 1.2f), sp.size(3f, 2.4f))
            }
            // tired: shadows under the eyes
            if (pose.mood == Mood.TIRED || pose.mood == Mood.EXHAUSTED) {
                drawLine(AvatarArt.skinShade, sp.p(cx - 6f, eyeY + 2.6f), sp.p(cx - 2f, eyeY + 2.6f), 1f * sp.s)
                drawLine(AvatarArt.skinShade, sp.p(cx + 2f, eyeY + 2.6f), sp.p(cx + 6f, eyeY + 2.6f), 1f * sp.s)
            }
            // mouth: slight smile when energetic, flat otherwise
            val my = hy + 7f
            if (pose.mood == Mood.ENERGETIC) {
                drawLine(AvatarArt.skinShade, sp.p(cx - 3f, my), sp.p(cx, my + 1f), 1f * sp.s)
                drawLine(AvatarArt.skinShade, sp.p(cx, my + 1f), sp.p(cx + 3f, my), 1f * sp.s)
            } else {
                drawLine(AvatarArt.skinShade, sp.p(cx - 3f, my + 0.5f), sp.p(cx + 3f, my + 0.5f), 1f * sp.s)
            }
        },
        // ---------------------------------------------------------------- LEGS
        "pants_cargo" to LayerDrawer { sp, pose, ink, _ -> Garments.pants(this, sp, pose, ink, AvatarArt.pants, cargo = true, stripe = ink.trim) },
        // ---------------------------------------------------------------- FEET
        "boots_runner" to LayerDrawer { sp, pose, ink, _ -> Garments.boots(this, sp, pose, ink, AvatarArt.boots, AvatarArt.sole) },
        // ---------------------------------------------------------------- TORSO (jacket + sleeves)
        "jacket_techwear" to LayerDrawer { sp, pose, ink, _ ->
            Garments.jacket(this, sp, pose, ink, AvatarArt.jacket, AvatarArt.jacketShade, trim = ink.trim)
        },
        // ---------------------------------------------------------------- HAIR
        "hair_undercut" to LayerDrawer { sp, pose, ink, _ ->
            val cx = pose.cx + pose.headLean
            val hy = pose.headY
            val hair = sp.poly(cx - 10f, hy - 4f, cx - 9f, hy - 13f, cx - 2f, hy - 18f, cx + 7f, hy - 17f, cx + 11f, hy - 9f, cx + 10f, hy - 3f, cx + 6f, hy - 11f, cx - 4f, hy - 12f)
            outlined(sp, hair, AvatarArt.hair, ink, width = 1f)
        },
    )

    // -------------------------------------------------------------------- tier overlays (spec §4.4)

    /** INT: HUD glasses (tier 1), tinted visor (2), glowing visor (3+), side HUD (4+). */
    val intOverlay = LayerDrawer { sp, pose, ink, _ ->
        val t = pose.intTier
        if (t <= 0) return@LayerDrawer
        val cx = pose.cx + pose.headLean
        val y = pose.headY - 1f
        if (t >= 3) drawRect(ink.int.copy(alpha = 0.25f), sp.p(cx - 9f, y - 3.5f), sp.size(18f, 7f))
        if (t >= 2) drawRect(ink.int.copy(alpha = 0.45f), sp.p(cx - 8f, y - 2.5f), sp.size(16f, 5f))
        drawLine(ink.int, sp.p(cx - 9f, y - 2.5f), sp.p(cx + 9f, y - 2.5f), 1.2f * sp.s)
        drawLine(ink.int, sp.p(cx - 9f, y + 2.5f), sp.p(cx + 9f, y + 2.5f), 0.8f * sp.s)
        if (t >= 4) {
            drawLine(ink.int, sp.p(cx + 10f, y - 6f), sp.p(cx + 16f, y - 9f), 1f * sp.s)
            drawRect(ink.int.copy(alpha = 0.5f), sp.p(cx + 15f, y - 13f), sp.size(7f, 5f))
        }
    }

    /** WLT: gold watch (1), chain (2), neon-gold trims (3), earring + rings (4+). */
    val wltOverlay = LayerDrawer { sp, pose, ink, _ ->
        val t = pose.wltTier
        if (t <= 0) return@LayerDrawer
        val cx = pose.cx
        val rx = cx + pose.shoulderHalf + pose.armWidth * 0.3f
        drawRect(ink.gold, sp.p(rx - 3f, 113f), sp.size(6f, 3f))
        if (t >= 2) {
            val path = Path().apply {
                val a = sp.p(cx - 6f, pose.shoulderY - 2f); val b = sp.p(cx, pose.shoulderY + 9f); val c = sp.p(cx + 6f, pose.shoulderY - 2f)
                moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y)
            }
            drawPath(path, ink.gold, style = Stroke(1.1f * sp.s))
        }
        if (t >= 3) {
            drawLine(ink.gold, sp.p(cx - pose.shoulderHalf, pose.shoulderY + 1f), sp.p(cx - 8f, pose.shoulderY - 3f), 1f * sp.s)
            drawLine(ink.gold, sp.p(cx + pose.shoulderHalf, pose.shoulderY + 1f), sp.p(cx + 8f, pose.shoulderY - 3f), 1f * sp.s)
        }
        if (t >= 4) drawCircle(ink.gold, 1.4f * sp.s, sp.p(cx + pose.headLean + 10.5f, pose.headY + 3f))
    }

    /** WIL: aura behind the body (tier 3+), stronger with each tier. Eyes glow from tier 2 (body layer). */
    val wilAura = LayerDrawer { sp, pose, ink, _ ->
        val t = pose.wilTier
        if (t < 3) return@LayerDrawer
        val alpha = 0.10f + 0.06f * (t - 3)
        val c = sp.p(pose.cx, 110f)
        drawCircle(
            Brush.radialGradient(listOf(ink.wil.copy(alpha = alpha * 2), Color.Transparent), center = c, radius = 70f * sp.s),
            radius = 70f * sp.s, center = c,
        )
    }

    /** STR tier 4+: shoulder plates (visibly armoured silhouette). */
    val strOverlay = LayerDrawer { sp, pose, ink, _ ->
        if (pose.strTier < 4) return@LayerDrawer
        val cx = pose.cx; val sy = pose.shoulderY; val sh = pose.shoulderHalf
        drawPath(sp.poly(cx - sh - 3f, sy - 1f, cx - sh + 6f, sy - 4f, cx - sh + 7f, sy + 5f, cx - sh - 3f, sy + 8f), AvatarArt.jacketShade)
        drawPath(sp.poly(cx + sh - 6f, sy - 4f, cx + sh + 3f, sy - 1f, cx + sh + 3f, sy + 8f, cx + sh - 7f, sy + 5f), AvatarArt.jacketShade)
        drawLine(ink.trim, sp.p(cx - sh - 3f, sy - 1f), sp.p(cx - sh + 6f, sy - 4f), 1f * sp.s)
        drawLine(ink.trim, sp.p(cx + sh - 6f, sy - 4f), sp.p(cx + sh + 3f, sy - 1f), 1f * sp.s)
    }
}
