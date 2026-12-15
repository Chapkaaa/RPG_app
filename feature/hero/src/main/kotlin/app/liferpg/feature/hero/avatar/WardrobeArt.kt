package app.liferpg.feature.hero.avatar

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import app.liferpg.feature.hero.avatar.ProceduralLayers.outlined

/**
 * Parametric garments shared by the starter outfit and the wardrobe items (same silhouettes,
 * different fabric / trims), so every catalogue item has placeholder art until real PNG layers
 * are dropped into assets/avatar/<slot>/<itemId>.png (ASSETS_TODO.md).
 */
internal object Garments {
    fun pants(d: DrawScope, sp: AvatarSpace, pose: AvatarPose, ink: AvatarInk, fabric: Color, cargo: Boolean, stripe: Color?) = with(ProceduralLayers) {
        with(d) {
            val cx = pose.cx
            val w = pose.waistHalf
            outlined(sp, sp.poly(cx - w, 116f, cx - 1f, 116f, cx - 2f, 168f, cx - 4f, 200f, cx - 14f, 200f, cx - w - 1f, 168f), fabric, ink)
            outlined(sp, sp.poly(cx + 1f, 116f, cx + w, 116f, cx + w + 1f, 168f, cx + 14f, 200f, cx + 4f, 200f, cx + 2f, 168f), fabric, ink)
            if (cargo) {
                drawRect(AvatarArt.jacketShade, sp.p(cx - w - 0.5f, 140f), sp.size(5f, 9f))
                drawRect(AvatarArt.jacketShade, sp.p(cx + w - 4.5f, 140f), sp.size(5f, 9f))
            }
            if (stripe != null) {
                drawLine(stripe.copy(alpha = 0.7f), sp.p(cx - 12f, 160f), sp.p(cx - 3f, 160f), 1.4f * sp.s)
                drawLine(stripe.copy(alpha = 0.7f), sp.p(cx + 3f, 160f), sp.p(cx + 12f, 160f), 1.4f * sp.s)
            }
        }
    }

    fun boots(d: DrawScope, sp: AvatarSpace, pose: AvatarPose, ink: AvatarInk, fabric: Color, sole: Color, soleWidth: Float = 1.6f) = with(ProceduralLayers) {
        with(d) {
            val cx = pose.cx
            outlined(sp, sp.poly(cx - 15f, 197f, cx - 3f, 197f, cx - 2f, 209f, cx - 19f, 209f, cx - 18f, 203f), fabric, ink)
            outlined(sp, sp.poly(cx + 3f, 197f, cx + 15f, 197f, cx + 18f, 203f, cx + 19f, 209f, cx + 2f, 209f), fabric, ink)
            drawLine(sole, sp.p(cx - 19f, 209f), sp.p(cx - 2f, 209f), soleWidth * sp.s)
            drawLine(sole, sp.p(cx + 2f, 209f), sp.p(cx + 19f, 209f), soleWidth * sp.s)
        }
    }

    /** Jacket with sleeves; [longHem] makes a coat, [trim] colours zip and collar. */
    fun jacket(d: DrawScope, sp: AvatarSpace, pose: AvatarPose, ink: AvatarInk, fabric: Color, shade: Color, trim: Color, longHem: Float = 0f) = with(ProceduralLayers) {
        with(d) {
            val cx = pose.cx
            val sy = pose.shoulderY
            val sh = pose.shoulderHalf
            val wh = pose.waistHalf
            val aw = pose.armWidth
            outlined(sp, sp.poly(cx - sh, sy + 2f, cx - sh + aw * 0.6f, sy + 4f, cx - sh + aw * 0.4f, 92f, cx - sh - 2f, 119f, cx - sh - aw - 1f, 118f, cx - sh - aw, 90f), fabric, ink)
            outlined(sp, sp.poly(cx + sh, sy + 2f, cx + sh + aw, 90f, cx + sh + aw + 1f, 118f, cx + sh + 2f, 119f, cx + sh - aw * 0.4f, 92f, cx + sh - aw * 0.6f, sy + 4f), fabric, ink)
            val hemL = (if (pose.disTier >= 2) 124f else 122f) + longHem
            val hemR = (if (pose.disTier >= 2) 124f else 128f) + longHem
            val body = sp.poly(
                cx - sh, sy, cx - 8f, sy - 4f, cx + 8f, sy - 4f, cx + sh, sy,
                cx + wh + 2f + longHem / 6f, 92f, cx + wh + longHem / 5f, hemR, cx, hemR + 2f, cx - wh - longHem / 5f, hemL, cx - wh - 2f - longHem / 6f, 92f,
            )
            outlined(sp, body, fabric, ink)
            if (pose.strTier >= 2) {
                drawPath(sp.poly(cx - sh + 3f, sy + 4f, cx - 2f, sy + 6f, cx - 3f, sy + 22f, cx - sh + 5f, sy + 18f), shade)
                drawPath(sp.poly(cx + 2f, sy + 6f, cx + sh - 3f, sy + 4f, cx + sh - 5f, sy + 18f, cx + 3f, sy + 22f), shade)
            }
            drawLine(trim.copy(alpha = 0.8f), sp.p(cx, sy - 3f), sp.p(cx + 1f, hemR), 1f * sp.s)
            drawLine(trim, sp.p(cx - 8f, sy - 4f), sp.p(cx - 4f, sy + 6f), 1.2f * sp.s)
            drawLine(trim, sp.p(cx + 8f, sy - 4f), sp.p(cx + 4f, sy + 6f), 1.2f * sp.s)
            if (pose.disTier >= 1) drawLine(ink.outline, sp.p(cx - wh - 1f, 108f), sp.p(cx + wh + 1f, 108f), 2f * sp.s)
            if (pose.disTier >= 3) drawLine(ink.accent.copy(alpha = 0.8f), sp.p(cx - sh + 2f, sy + 10f), sp.p(cx + sh - 2f, sy + 10f), 1.4f * sp.s)
        }
    }
}

/** Placeholder art for the wardrobe catalogue (item id → drawer). Fabric tones are art constants. */
internal object WardrobeArt {
    private val chrome = Color(0xFF8C8AA0)
    private val chromeShade = Color(0xFF5E5C70)
    private val plum = Color(0xFF4A2348)
    private val plumShade = Color(0xFF391A37)
    private val coal = Color(0xFF16141C)
    private val olive = Color(0xFF2E3A2E)
    private val knit = Color(0xFF3B2A52)

    private fun headTop(pose: AvatarPose) = pose.cx + pose.headLean to pose.headY

    val items: Map<String, LayerDrawer> = mapOf(
        // ------------------------------------------------------------ HEAD
        "cap_street" to LayerDrawer { sp, pose, ink, _ ->
            val (cx, hy) = headTop(pose)
            with(ProceduralLayers) { outlined(sp, sp.poly(cx - 11f, hy - 6f, cx - 10f, hy - 15f, cx, hy - 19f, cx + 10f, hy - 15f, cx + 11f, hy - 6f), coal, ink) }
            drawPath(sp.poly(cx + 4f, hy - 7f, cx + 17f, hy - 6f, cx + 17f, hy - 4f, cx + 4f, hy - 5f), coal)
            drawLine(ink.accent, sp.p(cx - 11f, hy - 6f), sp.p(cx + 11f, hy - 6f), 1.2f * sp.s)
        },
        "beanie_knit" to LayerDrawer { sp, pose, ink, _ ->
            val (cx, hy) = headTop(pose)
            with(ProceduralLayers) { outlined(sp, sp.poly(cx - 11f, hy - 5f, cx - 10f, hy - 15f, cx - 3f, hy - 21f, cx + 3f, hy - 21f, cx + 10f, hy - 15f, cx + 11f, hy - 5f), knit, ink) }
            drawRect(ink.trim.copy(alpha = 0.6f), sp.p(cx - 11f, hy - 8f), sp.size(22f, 2f))
        },
        "headphones_neon" to LayerDrawer { sp, pose, ink, _ ->
            val (cx, hy) = headTop(pose)
            val arc = Path().apply {
                val a = sp.p(cx - 12f, hy); val t = sp.p(cx, hy - 24f); val b = sp.p(cx + 12f, hy)
                moveTo(a.x, a.y); quadraticTo(t.x, t.y, b.x, b.y)
            }
            drawPath(arc, ink.trim, style = Stroke(1.8f * sp.s))
            drawRect(coal, sp.p(cx - 14f, hy - 4f), sp.size(5f, 9f))
            drawRect(coal, sp.p(cx + 9f, hy - 4f), sp.size(5f, 9f))
            drawRect(ink.accent, sp.p(cx - 14f, hy - 1f), sp.size(1.5f, 3f))
            drawRect(ink.accent, sp.p(cx + 12.5f, hy - 1f), sp.size(1.5f, 3f))
        },
        "helmet_visor" to LayerDrawer { sp, pose, ink, _ ->
            val (cx, hy) = headTop(pose)
            with(ProceduralLayers) { outlined(sp, sp.poly(cx - 12f, hy + 2f, cx - 12f, hy - 13f, cx - 5f, hy - 20f, cx + 5f, hy - 20f, cx + 12f, hy - 13f, cx + 12f, hy + 2f), chromeShade, ink) }
            drawRect(ink.int.copy(alpha = 0.55f), sp.p(cx - 10f, hy - 5f), sp.size(20f, 6f))
            drawLine(ink.trim, sp.p(cx - 10f, hy - 5f), sp.p(cx + 10f, hy - 5f), 1f * sp.s)
        },
        "crown_neon" to LayerDrawer { sp, pose, _, _ ->
            val (cx, hy) = headTop(pose)
            val crown = sp.poly(cx - 9f, hy - 16f, cx - 9f, hy - 24f, cx - 4.5f, hy - 19f, cx, hy - 26f, cx + 4.5f, hy - 19f, cx + 9f, hy - 24f, cx + 9f, hy - 16f)
            drawPath(crown, Brush.verticalGradient(listOf(Color(0xFFFFE07A), Color(0xFFE0A400)), startY = sp.p(0f, hy - 26f).y, endY = sp.p(0f, hy - 16f).y))
        },
        // ------------------------------------------------------------ FACE
        "shades_black" to LayerDrawer { sp, pose, ink, _ ->
            val (cx, hy) = headTop(pose)
            drawRect(coal, sp.p(cx - 9f, hy - 3.5f), sp.size(8f, 4f))
            drawRect(coal, sp.p(cx + 1f, hy - 3.5f), sp.size(8f, 4f))
            drawLine(ink.outline, sp.p(cx - 9f, hy - 3.5f), sp.p(cx + 9f, hy - 3.5f), 0.8f * sp.s)
        },
        "visor_cyan" to LayerDrawer { sp, pose, ink, _ ->
            val (cx, hy) = headTop(pose)
            drawRect(ink.trim.copy(alpha = 0.45f), sp.p(cx - 10f, hy - 4f), sp.size(20f, 5f))
            drawLine(ink.trim, sp.p(cx - 10f, hy - 4f), sp.p(cx + 10f, hy - 4f), 1.2f * sp.s)
        },
        "mask_tech" to LayerDrawer { sp, pose, ink, _ ->
            val (cx, hy) = headTop(pose)
            with(ProceduralLayers) { outlined(sp, sp.poly(cx - 8f, hy + 2f, cx + 8f, hy + 2f, cx + 6f, hy + 9f, cx - 6f, hy + 9f), coal, ink, width = 0.8f) }
            drawLine(ink.accent, sp.p(cx - 4f, hy + 5f), sp.p(cx + 4f, hy + 5f), 1f * sp.s)
        },
        "hud_gold" to LayerDrawer { sp, pose, ink, _ ->
            val (cx, hy) = headTop(pose)
            drawRect(ink.gold.copy(alpha = 0.35f), sp.p(cx - 10f, hy - 4f), sp.size(20f, 5f))
            drawLine(ink.gold, sp.p(cx - 10f, hy - 4f), sp.p(cx + 10f, hy - 4f), 1.2f * sp.s)
            drawLine(ink.gold, sp.p(cx + 10f, hy - 4f), sp.p(cx + 15f, hy - 9f), 1f * sp.s)
        },
        // ------------------------------------------------------------ TORSO
        "hoodie_pink" to LayerDrawer { sp, pose, ink, _ ->
            Garments.jacket(this, sp, pose, ink, plum, plumShade, trim = ink.accent)
            drawPath(sp.poly(pose.cx - 10f, pose.shoulderY - 3f, pose.cx + 10f, pose.shoulderY - 3f, pose.cx + 6f, pose.shoulderY + 4f, pose.cx - 6f, pose.shoulderY + 4f), plumShade)
        },
        "vest_armor" to LayerDrawer { sp, pose, ink, _ ->
            Garments.jacket(this, sp, pose, ink, olive, AvatarArt.jacketShade, trim = ink.trim)
            drawRect(chromeShade, sp.p(pose.cx - 9f, pose.shoulderY + 8f), sp.size(18f, 16f))
            drawLine(ink.trim, sp.p(pose.cx - 9f, pose.shoulderY + 8f), sp.p(pose.cx + 9f, pose.shoulderY + 8f), 1f * sp.s)
        },
        "coat_long" to LayerDrawer { sp, pose, ink, _ -> Garments.jacket(this, sp, pose, ink, coal, AvatarArt.jacketShade, trim = ink.trim, longHem = 30f) },
        "jacket_chrome" to LayerDrawer { sp, pose, ink, _ -> Garments.jacket(this, sp, pose, ink, chrome, chromeShade, trim = ink.trim) },
        "jacket_phoenix" to LayerDrawer { sp, pose, ink, _ ->
            Garments.jacket(this, sp, pose, ink, AvatarArt.jacket, AvatarArt.jacketShade, trim = ink.gold)
            val cx = pose.cx; val sy = pose.shoulderY
            drawPath(sp.poly(cx - 2f, sy + 26f, cx - 10f, sy + 12f, cx - 3f, sy + 16f, cx, sy + 6f, cx + 3f, sy + 16f, cx + 10f, sy + 12f, cx + 2f, sy + 26f), Brush.verticalGradient(listOf(ink.gold, ink.accent), startY = sp.p(0f, sy + 6f).y, endY = sp.p(0f, sy + 26f).y))
        },
        // ------------------------------------------------------------ LEGS
        "joggers_black" to LayerDrawer { sp, pose, ink, _ -> Garments.pants(this, sp, pose, ink, coal, cargo = false, stripe = ink.accent) },
        "pants_tech_cyan" to LayerDrawer { sp, pose, ink, _ -> Garments.pants(this, sp, pose, ink, Color(0xFF1C2F3A), cargo = true, stripe = ink.trim) },
        // ------------------------------------------------------------ FEET
        "sneakers_neon" to LayerDrawer { sp, pose, ink, _ -> Garments.boots(this, sp, pose, ink, Color(0xFFE8E4F0), ink.accent, 2.2f) },
        "boots_mag" to LayerDrawer { sp, pose, ink, _ -> Garments.boots(this, sp, pose, ink, chromeShade, ink.trim, 3f) },
        // ------------------------------------------------------------ ACCESSORY
        "watch_smart" to LayerDrawer { sp, pose, ink, _ ->
            val rx = pose.cx - pose.shoulderHalf - pose.armWidth * 0.5f
            drawRect(coal, sp.p(rx - 3f, 112f), sp.size(6f, 4f))
            drawRect(ink.trim, sp.p(rx - 2f, 113f), sp.size(4f, 2f))
        },
        "chain_gold" to LayerDrawer { sp, pose, ink, _ ->
            val cx = pose.cx; val sy = pose.shoulderY
            val path = Path().apply {
                val a = sp.p(cx - 8f, sy - 3f); val b = sp.p(cx, sy + 14f); val c = sp.p(cx + 8f, sy - 3f)
                moveTo(a.x, a.y); quadraticTo(b.x, b.y, c.x, c.y)
            }
            drawPath(path, ink.gold, style = Stroke(1.6f * sp.s))
            drawCircle(ink.gold, 2f * sp.s, sp.p(cx, sy + 8f))
        },
        "bag_sling" to LayerDrawer { sp, pose, ink, _ ->
            val cx = pose.cx; val sy = pose.shoulderY
            drawLine(coal, sp.p(cx - pose.shoulderHalf + 2f, sy), sp.p(cx + pose.waistHalf, 104f), 2.4f * sp.s)
            with(ProceduralLayers) { outlined(sp, sp.poly(cx + 4f, 100f, cx + 16f, 100f, cx + 16f, 110f, cx + 4f, 110f), coal, ink, width = 0.8f) }
            drawLine(ink.accent, sp.p(cx + 6f, 104f), sp.p(cx + 14f, 104f), 1f * sp.s)
        },
        "drone_buddy" to LayerDrawer { sp, pose, ink, _ ->
            val c = sp.p(pose.cx + 28f, pose.headY - 14f)
            drawCircle(chromeShade, 4.5f * sp.s, c)
            drawCircle(ink.trim, 1.6f * sp.s, c)
            drawLine(ink.outline, Offset(c.x - 9f * sp.s, c.y - 4f * sp.s), Offset(c.x + 9f * sp.s, c.y - 4f * sp.s), 1f * sp.s)
        },
        // ------------------------------------------------------------ BACK (drawn behind the body)
        "backpack_tech" to LayerDrawer { sp, pose, ink, _ ->
            val cx = pose.cx; val sy = pose.shoulderY; val sh = pose.shoulderHalf
            with(ProceduralLayers) { outlined(sp, sp.poly(cx - sh - 4f, sy + 2f, cx + sh + 4f, sy + 2f, cx + sh + 5f, sy + 40f, cx - sh - 5f, sy + 40f), olive, ink) }
            drawLine(ink.trim, sp.p(cx - sh - 4f, sy + 20f), sp.p(cx - sh - 1f, sy + 20f), 1f * sp.s)
        },
        "cape_violet" to LayerDrawer { sp, pose, ink, _ ->
            val cx = pose.cx; val sy = pose.shoulderY; val sh = pose.shoulderHalf
            drawPath(sp.poly(cx - sh, sy, cx + sh, sy, cx + sh + 12f, 190f, cx - sh - 12f, 190f), Brush.verticalGradient(listOf(ink.wil.copy(alpha = 0.9f), Color(0xFF241238)), startY = sp.p(0f, sy).y, endY = sp.p(0f, 190f).y))
        },
        "wings_holo" to LayerDrawer { sp, pose, ink, _ ->
            val cx = pose.cx; val sy = pose.shoulderY
            for (side in listOf(-1f, 1f)) {
                drawPath(sp.poly(cx + side * 6f, sy + 6f, cx + side * 46f, sy - 26f, cx + side * 40f, sy + 10f, cx + side * 30f, sy + 30f), ink.trim.copy(alpha = 0.28f))
                drawPath(sp.poly(cx + side * 6f, sy + 6f, cx + side * 46f, sy - 26f, cx + side * 40f, sy + 10f, cx + side * 30f, sy + 30f), ink.trim, style = Stroke(0.8f * sp.s))
            }
        },
        // ------------------------------------------------------------ AURA
        "aura_cyan" to LayerDrawer { sp, pose, ink, _ -> aura(sp, pose, ink.trim, 0.32f) },
        "aura_sunset" to LayerDrawer { sp, pose, ink, _ ->
            val c = sp.p(pose.cx, 110f)
            drawCircle(Brush.radialGradient(listOf(ink.accent.copy(alpha = 0.45f), ink.gold.copy(alpha = 0.18f), Color.Transparent), center = c, radius = 80f * sp.s), 80f * sp.s, c)
        },
        "aura_gold" to LayerDrawer { sp, pose, ink, _ ->
            aura(sp, pose, ink.gold, 0.4f)
            drawCircle(ink.gold.copy(alpha = 0.5f), 56f * sp.s, sp.p(pose.cx, 112f), style = Stroke(0.8f * sp.s))
        },
        // ------------------------------------------------------------ BACKGROUND (full box)
        "bg_city" to LayerDrawer { sp, _, ink, _ ->
            drawRect(Color(0xFF120A22), sp.p(0f, 0f), sp.size(100f, 212f))
            val heights = listOf(70f, 110f, 90f, 130f, 80f, 120f, 95f)
            heights.forEachIndexed { i, h -> drawRect(Color(0xFF1E1236), sp.p(i * 14.5f, 212f - h), sp.size(13f, h)) }
            heights.forEachIndexed { i, h -> drawRect(ink.trim.copy(alpha = 0.35f), sp.p(i * 14.5f + 4f, 212f - h + 8f), sp.size(2f, 2f)) }
        },
        "bg_sunset" to LayerDrawer { sp, _, ink, _ ->
            drawRect(Brush.verticalGradient(listOf(Color(0xFF2A0E3F), ink.accent.copy(alpha = 0.7f), ink.gold.copy(alpha = 0.7f)), startY = sp.p(0f, 0f).y, endY = sp.p(0f, 212f).y), sp.p(0f, 0f), sp.size(100f, 212f))
            drawCircle(ink.gold.copy(alpha = 0.8f), 18f * sp.s, sp.p(50f, 150f))
        },
        "bg_grid" to LayerDrawer { sp, _, ink, _ ->
            drawRect(Color(0xFF0F0820), sp.p(0f, 0f), sp.size(100f, 212f))
            for (i in 0..10) drawLine(ink.trim.copy(alpha = 0.25f), sp.p(i * 10f, 120f), sp.p(i * 10f, 212f), 0.6f * sp.s)
            for (j in 0..9) drawLine(ink.trim.copy(alpha = 0.25f), sp.p(0f, 120f + j * 10f), sp.p(100f, 120f + j * 10f), 0.6f * sp.s)
        },
        "bg_legend" to LayerDrawer { sp, _, ink, _ ->
            drawRect(Color(0xFF140A1E), sp.p(0f, 0f), sp.size(100f, 212f))
            for (r in listOf(30f, 48f, 66f)) drawCircle(ink.gold.copy(alpha = 0.35f), r * sp.s, sp.p(50f, 100f), style = Stroke(1f * sp.s))
        },
    )

    private fun DrawScope.aura(sp: AvatarSpace, pose: AvatarPose, color: Color, alpha: Float) {
        val c = sp.p(pose.cx, 110f)
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center = c, radius = 72f * sp.s), 72f * sp.s, c)
    }
}
