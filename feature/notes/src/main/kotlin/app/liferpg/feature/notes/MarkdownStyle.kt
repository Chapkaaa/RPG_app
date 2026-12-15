package app.liferpg.feature.notes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.liferpg.core.data.notes.Markdown
import app.liferpg.core.design.theme.JetBrainsMono
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrColors

/**
 * Markdown rendering choice (DECISIONS.md, Phase 4):
 * - **Edit mode** keeps every character and only *styles* it (headings in the display font,
 *   `#tags` as chips, `[[links]]` underlined cyan, quotes muted with an accent bar, code on
 *   surface-2, markers dimmed). A [VisualTransformation] with an identity offset mapping, so the
 *   caret, selection and IME behave exactly as in plain text.
 * - **Read mode** (preview toggle) renders: markers hidden, bullets and checkboxes drawn, and
 *   wikilinks, links, tags and checkboxes are tappable [LinkAnnotation]s.
 */
class MdTheme(val c: LrColors, val display: FontFamily, val body: FontFamily) {
    fun heading(level: Int) = SpanStyle(
        fontFamily = display, fontWeight = FontWeight.Bold,
        fontSize = when (level) { 1 -> 24.sp; 2 -> 20.sp; 3 -> 17.sp; else -> 15.sp },
        color = c.text,
    )
    val marker = SpanStyle(color = c.textFaint)
    val code = SpanStyle(fontFamily = JetBrainsMono, fontSize = 13.sp, background = c.surface2, color = c.text)
    val wiki = SpanStyle(color = c.secondary, textDecoration = TextDecoration.Underline)
    val link = SpanStyle(color = c.secondary)
    val tag = SpanStyle(background = c.surface3, color = c.text, fontWeight = FontWeight.Medium)
    val quote = SpanStyle(color = c.textMuted)
    val check = SpanStyle(color = c.secondary, fontFamily = JetBrainsMono)
    val front = SpanStyle(color = c.textMuted, fontFamily = JetBrainsMono, fontSize = 12.sp)
}

@Composable
fun rememberMdTheme(): MdTheme {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    return remember(c, t) { MdTheme(c, t.h1.fontFamily ?: FontFamily.Default, t.body.fontFamily ?: FontFamily.Default) }
}

/** Edit-mode styling of the raw Markdown (identity mapping: no character is added or hidden). */
fun styleMarkdown(text: String, spans: List<Markdown.Span>, th: MdTheme): AnnotatedString = buildAnnotatedString {
    append(text)
    fun add(style: SpanStyle, s: Markdown.Span) { if (s.end > s.start && s.end <= text.length) addStyle(style, s.start, s.end) }
    spans.forEach { s ->
        when (s.kind) {
            Markdown.Kind.HEADING -> add(th.heading(s.level), s)
            Markdown.Kind.BOLD -> add(SpanStyle(fontWeight = FontWeight.Bold), s)
            Markdown.Kind.ITALIC -> add(SpanStyle(fontStyle = FontStyle.Italic), s)
            Markdown.Kind.STRIKE -> add(SpanStyle(textDecoration = TextDecoration.LineThrough, color = th.c.textMuted), s)
            Markdown.Kind.CODE, Markdown.Kind.CODE_BLOCK -> add(th.code, s)
            Markdown.Kind.QUOTE -> add(th.quote, s)
            Markdown.Kind.WIKILINK -> add(th.wiki, s)
            Markdown.Kind.LINK -> add(th.link, s)
            Markdown.Kind.TAG -> add(th.tag, s)
            Markdown.Kind.CHECK_OPEN, Markdown.Kind.CHECK_DONE, Markdown.Kind.LIST -> add(th.check, s)
            Markdown.Kind.HR -> add(th.marker, s)
            Markdown.Kind.FRONTMATTER -> add(th.front, s)
            Markdown.Kind.MARKER -> Unit
        }
    }
    // markers last so they stay dim inside styled ranges
    spans.filter { it.kind == Markdown.Kind.MARKER }.forEach { add(th.marker, it) }
}

class MarkdownTransformation(private val th: MdTheme, private val spansOf: (String) -> List<Markdown.Span>) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(styleMarkdown(text.text, spansOf(text.text), th), OffsetMapping.Identity)

    override fun equals(other: Any?): Boolean = other is MarkdownTransformation && other.th === th
    override fun hashCode(): Int = System.identityHashCode(th)
}

/** Quote accent bars (3 dp, accent) and code-block backgrounds behind the text (text is inset 8 dp by the decoration box). */
fun Modifier.markdownBlocks(layout: () -> TextLayoutResult?, spans: () -> List<Markdown.Span>, c: LrColors): Modifier = drawBehind {
    val l = layout() ?: return@drawBehind
    val len = l.layoutInput.text.length
    spans().forEach { s ->
        if (s.kind != Markdown.Kind.QUOTE && s.kind != Markdown.Kind.CODE_BLOCK) return@forEach
        if (s.start > len) return@forEach
        val first = l.getLineForOffset(s.start.coerceAtMost(len))
        val last = l.getLineForOffset(s.end.coerceIn(0, len))
        val top = l.getLineTop(first)
        val bottom = l.getLineBottom(last)
        if (s.kind == Markdown.Kind.QUOTE) {
            drawRect(c.accent, Offset(0f, top), Size(3.dp.toPx(), bottom - top))
        } else {
            drawRect(c.surface2, Offset(4.dp.toPx(), top), Size(size.width - 4.dp.toPx(), bottom - top))
        }
    }
}

/** What a tap in read mode hit. */
sealed interface MdTap {
    data class Wiki(val target: String) : MdTap
    data class Url(val url: String) : MdTap
    data class Tag(val tag: String) : MdTap
    /** A checkbox on the source line starting at [sourceOffset]. */
    data class Check(val sourceOffset: Int) : MdTap
}

/** Read-mode rendering: markers hidden, bullets/checkboxes drawn, links / tags / checkboxes tappable. */
fun renderMarkdown(text: String, th: MdTheme, onTap: (MdTap) -> Unit): AnnotatedString = buildAnnotatedString {
    val c = th.c
    var offset = Markdown.bodyStart(text)
    var inFence = false
    val lines = text.substring(offset).split('\n')
    lines.forEachIndexed { idx, raw ->
        val lineStart = offset
        offset += raw.length + 1
        val trimmed = raw.trimStart()
        if (trimmed.startsWith("```")) { inFence = !inFence; return@forEachIndexed }
        if (inFence) {
            withStyle(th.code) { append(raw) }
            if (idx < lines.lastIndex) append('\n')
            return@forEachIndexed
        }
        val h = Regex("""^(#{1,6})\s+(.*)$""").find(trimmed)
        val check = Regex("""^[-*+] \[([ xX])]\s?(.*)$""").find(trimmed)
        val bullet = Regex("""^[-*+]\s+(.*)$""").find(trimmed)
        val numbered = Regex("""^(\d+[.)])\s+(.*)$""").find(trimmed)
        val indent = " ".repeat((raw.length - trimmed.length).coerceAtMost(8))
        when {
            h != null -> withStyle(th.heading(h.groupValues[1].length)) { inline(h.groupValues[2], th, onTap) }
            Regex("""^(-{3,}|\*{3,}|_{3,})\s*$""").matches(trimmed) -> withStyle(th.marker) { append("──────────") }
            trimmed.startsWith(">") -> withStyle(th.quote) {
                withStyle(SpanStyle(color = c.accent, fontWeight = FontWeight.Bold)) { append("▍ ") }
                inline(trimmed.removePrefix(">").trimStart(), th, onTap)
            }
            check != null -> {
                val done = check.groupValues[1] != " "
                append(indent)
                withLink(LinkAnnotation.Clickable("check:$lineStart", TextLinkStyles(th.check)) { onTap(MdTap.Check(lineStart)) }) {
                    append(if (done) "☑" else "☐")
                }
                append("  ")
                if (done) withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = c.textMuted)) { inline(check.groupValues[2], th, onTap) }
                else inline(check.groupValues[2], th, onTap)
            }
            bullet != null -> { append(indent); withStyle(th.check) { append("•  ") }; inline(bullet.groupValues[1], th, onTap) }
            numbered != null -> { append(indent); withStyle(th.check) { append(numbered.groupValues[1] + "  ") }; inline(numbered.groupValues[2], th, onTap) }
            else -> inline(raw, th, onTap)
        }
        if (idx < lines.lastIndex) append('\n')
    }
}

private val INLINE = Regex(
    """\*\*(?<b>[^*\n]+?)\*\*|~~(?<s>[^~\n]+?)~~|(?<![*\w])\*(?<i>[^*\s][^*\n]*?)\*(?![*\w])|`(?<c>[^`\n]+)`|""" +
        """\[\[(?<w>[^\[\]\n|#]+)(?<wh>#[^\[\]\n|]*)?(?:\|(?<wa>[^\[\]\n]+))?]]|\[(?<lt>[^\[\]\n]*)]\((?<lu>[^)\s]+)\)|""" +
        """(?<![\p{L}\p{N}_&/#])#(?<t>[\p{L}\p{N}_\-/]*\p{L}[\p{L}\p{N}_\-/]*)""",
)

private fun AnnotatedString.Builder.inline(s: String, th: MdTheme, onTap: (MdTap) -> Unit) {
    var i = 0
    for (m in INLINE.findAll(s)) {
        append(s.substring(i, m.range.first))
        val g = m.groups
        when {
            g["b"] != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { inline(g["b"]!!.value, th, onTap) }
            g["s"] != null -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(g["s"]!!.value) }
            g["i"] != null -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(g["i"]!!.value) }
            g["c"] != null -> withStyle(th.code) { append(g["c"]!!.value) }
            g["w"] != null -> {
                val target = g["w"]!!.value.trim()
                withLink(LinkAnnotation.Clickable("wiki:$target", TextLinkStyles(th.wiki)) { onTap(MdTap.Wiki(target)) }) {
                    append(g["wa"]?.value ?: target)
                }
            }
            g["lu"] != null -> {
                val url = g["lu"]!!.value
                withLink(LinkAnnotation.Clickable("url:$url", TextLinkStyles(th.wiki)) { onTap(MdTap.Url(url)) }) {
                    append(g["lt"]?.value?.ifEmpty { url } ?: url)
                }
            }
            g["t"] != null -> {
                val tag = g["t"]!!.value
                withLink(LinkAnnotation.Clickable("tag:$tag", TextLinkStyles(th.tag)) { onTap(MdTap.Tag(tag)) }) { append("#$tag") }
            }
        }
        i = m.range.last + 1
    }
    append(s.substring(i))
}
