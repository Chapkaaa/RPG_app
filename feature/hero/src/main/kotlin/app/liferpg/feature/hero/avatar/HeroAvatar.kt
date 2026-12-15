package app.liferpg.feature.hero.avatar

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.game.Mood
import app.liferpg.game.Stat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Layered hero (spec §4.4). For every slot: `assets/avatar/<slot>/<itemId>.png` if present,
 * otherwise the procedural placeholder for that item id. Stat tiers add overlays the same way
 * (`assets/avatar/tier/<stat>_<tier>.png`). Mood changes pose, face and — when exhausted — the
 * whole hero turns grey. [phase] (0..1 idle loop) drives breathing and blinking in draw scope.
 */
@Composable
fun HeroAvatar(
    spec: AvatarSpec,
    phase: () -> Float,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val c = LifeRpgTheme.colors
    val ink = AvatarInk(trim = c.secondary, accent = c.primary, gold = c.goldFill, wil = c.statWil, int = c.statInt, outline = c.secondary)
    val pose = AvatarPose.of(spec)
    val assets by rememberAvatarAssets(spec)
    val grey = spec.mood == Mood.EXHAUSTED

    Canvas(
        modifier
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)
            .graphicsLayer {
                scaleY = 1f + BREATH * (sin(2 * PI * phase()).toFloat() + 1f) / 2f
                transformOrigin = TransformOrigin(0.5f, 1f)
                alpha = if (grey) 0.75f else 1f
            },
    ) {
        val p = phase()
        val blink = p in 0.94f..0.975f
        val space = AvatarSpace(this)
        if (grey) {
            drawIntoCanvas { canvas ->
                canvas.saveLayer(Rect(0f, 0f, size.width, size.height), Paint().apply { colorFilter = GreyFilter })
                drawLayers(spec, pose, ink, blink, space, assets)
                canvas.restore()
            }
        } else {
            drawLayers(spec, pose, ink, blink, space, assets)
        }
    }
}

private const val BREATH = 0.012f
private val GreyFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

private fun DrawScope.drawLayers(
    spec: AvatarSpec, pose: AvatarPose, ink: AvatarInk, blink: Boolean, space: AvatarSpace, assets: Map<String, ImageBitmap>,
) {
    fun slot(slot: AvatarSlot) {
        val id = spec.items[slot] ?: return
        val bmp = assets["${slot.folder}/$id"]
        if (bmp != null) drawAsset(bmp, space) else ProceduralLayers.items[id]?.run { draw(space, pose, ink, blink) }
    }
    fun tier(stat: Stat, drawer: LayerDrawer) {
        val t = spec.tier(stat)
        val bmp = if (t > 0) assets["tier/${stat.name.lowercase()}_$t"] else null
        if (bmp != null) drawAsset(bmp, space) else drawer.run { draw(space, pose, ink, blink) }
    }
    slot(AvatarSlot.BACKGROUND)
    tier(Stat.WIL, ProceduralLayers.wilAura)
    slot(AvatarSlot.AURA)
    slot(AvatarSlot.BACK)
    slot(AvatarSlot.BODY)
    slot(AvatarSlot.LEGS)
    slot(AvatarSlot.FEET)
    slot(AvatarSlot.TORSO)
    tier(Stat.STR, ProceduralLayers.strOverlay)
    slot(AvatarSlot.HAIR)
    slot(AvatarSlot.HEAD)
    slot(AvatarSlot.FACE)
    tier(Stat.INT, ProceduralLayers.intOverlay)
    slot(AvatarSlot.ACCESSORY)
    tier(Stat.WLT, ProceduralLayers.wltOverlay)
}

/** Assets are authored on the same 100 × 212 grid, so they map onto the same box. */
private fun DrawScope.drawAsset(bmp: ImageBitmap, space: AvatarSpace) {
    val topLeft = space.p(0f, 0f)
    val size = space.size(100f, 212f)
    drawImage(
        bmp,
        dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
    )
}

/** Loads only the asset files that exist for the current spec, off the main thread. */
@Composable
private fun rememberAvatarAssets(spec: AvatarSpec) = run {
    val context = LocalContext.current
    produceState(emptyMap<String, ImageBitmap>(), spec.items, spec.tiers) {
        value = withContext(Dispatchers.IO) { loadAssets(context, spec) }
    }
}

private fun loadAssets(context: Context, spec: AvatarSpec): Map<String, ImageBitmap> {
    val am = context.assets
    val keys = spec.items.map { (slot, id) -> "${slot.folder}/$id" } +
        spec.tiers.filterValues { it > 0 }.map { (stat, t) -> "tier/${stat.name.lowercase()}_$t" }
    val available = keys.map { it.substringBefore('/') }.distinct()
        .associateWith { folder -> runCatching { am.list("avatar/$folder")?.toSet() }.getOrNull().orEmpty() }
    return keys.mapNotNull { key ->
        val folder = key.substringBefore('/')
        val file = key.substringAfter('/') + ".png"
        if (file !in available.getValue(folder)) return@mapNotNull null
        runCatching { am.open("avatar/$key.png").use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()?.let { key to it }
    }.toMap()
}

/**
 * Draws the avatar into a bitmap without composition (home-screen widget thumbnail). Same layers
 * and asset overrides as [HeroAvatar]; no breathing or blink (widgets never animate).
 */
fun renderAvatarBitmap(context: Context, spec: AvatarSpec, widthPx: Int, heightPx: Int, colors: app.liferpg.core.design.theme.LrColors): android.graphics.Bitmap {
    val image = androidx.compose.ui.graphics.ImageBitmap(widthPx, heightPx)
    val canvas = androidx.compose.ui.graphics.Canvas(image)
    val ink = AvatarInk(trim = colors.secondary, accent = colors.primary, gold = colors.goldFill, wil = colors.statWil, int = colors.statInt, outline = colors.secondary)
    val pose = AvatarPose.of(spec)
    val assets = loadAssets(context, spec)
    val density = androidx.compose.ui.unit.Density(context.resources.displayMetrics.density)
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
        density, androidx.compose.ui.unit.LayoutDirection.Ltr, canvas, androidx.compose.ui.geometry.Size(widthPx.toFloat(), heightPx.toFloat()),
    ) {
        val space = AvatarSpace(this)
        if (spec.mood == Mood.EXHAUSTED) {
            drawIntoCanvas { c ->
                c.saveLayer(Rect(0f, 0f, size.width, size.height), Paint().apply { colorFilter = GreyFilter })
                drawLayers(spec, pose, ink, false, space, assets)
                c.restore()
            }
        } else {
            drawLayers(spec, pose, ink, false, space, assets)
        }
    }
    return image.asAndroidBitmap()
}
