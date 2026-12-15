package app.liferpg.core.design.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * The signature chamfer: each corner replaced by a straight diagonal of the given size
 * (HANDOFF §5.2). Cuts are clamped so they never exceed half the side.
 */
@Immutable
class ChamferShape(
    val topLeft: Dp = 0.dp,
    val topRight: Dp = 0.dp,
    val bottomRight: Dp = 0.dp,
    val bottomLeft: Dp = 0.dp,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val max = minOf(size.width, size.height) / 2f
        fun px(d: Dp) = with(density) { d.toPx() }.coerceIn(0f, max)
        val tl = px(topLeft); val tr = px(topRight); val br = px(bottomRight); val bl = px(bottomLeft)
        val w = size.width; val h = size.height
        val p = Path().apply {
            moveTo(tl, 0f)
            lineTo(w - tr, 0f)
            lineTo(w, tr)
            lineTo(w, h - br)
            lineTo(w - br, h)
            lineTo(bl, h)
            lineTo(0f, h - bl)
            lineTo(0f, tl)
            close()
        }
        return Outline.Generic(p)
    }

    override fun equals(other: Any?): Boolean = other is ChamferShape &&
        other.topLeft == topLeft && other.topRight == topRight && other.bottomRight == bottomRight && other.bottomLeft == bottomLeft

    override fun hashCode(): Int = ((topLeft.hashCode() * 31 + topRight.hashCode()) * 31 + bottomRight.hashCode()) * 31 + bottomLeft.hashCode()
}

/**
 * Component shapes. 0.6.1 "calm" pass: continuous rounded corners everywhere (the chamfer stays
 * available as [ChamferShape] for game ornaments only).
 */
@Immutable
object LrShapes {
    val cutSm = 10.dp
    val cutMd = 12.dp
    val cutLg = 14.dp

    val hubTile: Shape = RoundedCornerShape(22.dp)
    val button: Shape = RoundedCornerShape(14.dp)
    val iconButton: Shape = CircleShape
    val fab: Shape = RoundedCornerShape(18.dp)
    val chip: Shape = RoundedCornerShape(50)
    val input: Shape = RoundedCornerShape(12.dp)
    val sheet: Shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val listRow: Shape = RoundedCornerShape(14.dp)
    val card: Shape = RoundedCornerShape(20.dp)
    val bar: Shape = RoundedCornerShape(50)
    val checkbox: Shape = RoundedCornerShape(7.dp)
    val toggle: Shape = RoundedCornerShape(50)
    val toggleThumb: Shape = CircleShape
    val segmented: Shape = RoundedCornerShape(12.dp)
    val key: Shape = RoundedCornerShape(12.dp)
    val heatCell: Shape = RoundedCornerShape(3.dp)
    val round = CircleShape
}

/** Spacing and touch targets (HANDOFF §4). */
@Immutable
object LrSpacing {
    val s4 = 4.dp
    val s8 = 8.dp
    val s12 = 12.dp
    val s16 = 16.dp
    val s24 = 24.dp
    val s32 = 32.dp
    val touchMin = 48.dp
    val screen = 20.dp
}

/** Stroke weights (HANDOFF §6.1). */
@Immutable
object LrStrokes {
    val hairline = 1.dp
    val active = 1.5.dp
    val icon = 1.75.dp
    val focus = 2.dp
}
