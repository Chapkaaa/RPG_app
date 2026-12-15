package app.liferpg.core.data.notes

/**
 * Plain-Markdown helpers shared by the index and the editor. Pure Kotlin, no Android: the note
 * files stay ordinary Obsidian-compatible Markdown (`[[wikilinks]]`, `#tags`, optional YAML
 * frontmatter) and nothing proprietary is ever written.
 */
object Markdown {

    // ------------------------------------------------------------------ frontmatter

    /** Index where the body starts (after a leading `---` … `---` YAML block), or 0. */
    fun bodyStart(text: String): Int {
        if (!text.startsWith("---")) return 0
        val firstNl = text.indexOf('\n')
        if (firstNl < 0 || text.substring(0, firstNl).trimEnd() != "---") return 0
        var i = firstNl + 1
        while (i <= text.length) {
            val nl = text.indexOf('\n', i).let { if (it < 0) text.length else it }
            val line = text.substring(i, nl).trimEnd()
            if (line == "---" || line == "...") return (nl + 1).coerceAtMost(text.length)
            if (nl >= text.length) break
            i = nl + 1
        }
        return 0
    }

    fun frontmatter(text: String): String? = bodyStart(text).takeIf { it > 0 }?.let { text.substring(0, it) }

    /** `tags:` from YAML frontmatter: `tags: [a, b]`, `tags: a, b` or a `- a` list. */
    fun frontmatterTags(text: String): List<String> {
        val fm = frontmatter(text) ?: return emptyList()
        val lines = fm.lines()
        val out = mutableListOf<String>()
        var i = 0
        while (i < lines.size) {
            val l = lines[i]
            val m = Regex("""^(tags|tag)\s*:\s*(.*)$""", RegexOption.IGNORE_CASE).matchEntire(l.trim())
            if (m != null) {
                val rest = m.groupValues[2].trim()
                if (rest.isNotEmpty()) {
                    rest.removePrefix("[").removeSuffix("]").split(',', ' ').map { it.trim().trim('"', '\'').removePrefix("#") }
                        .filter { it.isNotEmpty() }.forEach { out += it }
                } else {
                    var j = i + 1
                    while (j < lines.size && lines[j].trimStart().startsWith("- ")) {
                        out += lines[j].trimStart().removePrefix("- ").trim().trim('"', '\'').removePrefix("#")
                        j++
                    }
                    i = j - 1
                }
            }
            i++
        }
        return out.filter { it.isNotEmpty() }
    }

    // ------------------------------------------------------------------ tags, links, words

    private val TAG = Regex("""(?<![\p{L}\p{N}_&/#])#([\p{L}\p{N}_\-/]+)""")
    private val WIKI = Regex("""\[\[([^\[\]\n|#]+)(#[^\[\]\n|]*)?(\|[^\[\]\n]*)?]]""")
    private val MDLINK = Regex("""\[([^\[\]\n]*)]\(([^)\s]+)\)""")
    private val WORD = Regex("""[\p{L}\p{N}]+(?:['’\-][\p{L}\p{N}]+)*""")

    /** Ranges that are code (fenced blocks and inline code): no tags or links inside. */
    fun codeRanges(text: String): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var i = 0
        var fenceStart = -1
        while (i < text.length) {
            val nl = text.indexOf('\n', i).let { if (it < 0) text.length else it }
            val line = text.substring(i, nl)
            if (line.trimStart().startsWith("```")) {
                if (fenceStart < 0) fenceStart = i else { out += fenceStart until nl; fenceStart = -1 }
            } else if (fenceStart < 0) {
                Regex("`[^`\n]+`").findAll(line).forEach { out += (i + it.range.first)..(i + it.range.last) }
            }
            i = nl + 1
        }
        if (fenceStart >= 0) out += fenceStart until text.length
        return out
    }

    private fun inCode(pos: Int, code: List<IntRange>) = code.any { pos in it }

    /** Inline `#tags` (not in code, not URL fragments, not pure numbers) plus frontmatter tags; first spelling wins. */
    fun tags(text: String): List<String> {
        val start = bodyStart(text)
        val code = codeRanges(text)
        val inline = TAG.findAll(text).filter { it.range.first >= start && !inCode(it.range.first, code) }
            .map { it.groupValues[1].trimEnd('/', '-') }
            .filter { t -> t.isNotEmpty() && t.any { it.isLetter() } }
        val seen = HashSet<String>()
        return (frontmatterTags(text) + inline).filter { seen.add(it.lowercase()) }
    }

    data class Link(val target: String, val alias: String?)

    /** `[[Target]]`, `[[Target|alias]]`, `[[Target#Heading]]` (target without `.md`). */
    fun wikilinks(text: String): List<Link> {
        val code = codeRanges(text)
        return WIKI.findAll(text).filter { !inCode(it.range.first, code) }.map {
            Link(it.groupValues[1].trim().removeSuffix(".md"), it.groupValues[3].removePrefix("|").takeIf { a -> a.isNotBlank() })
        }.filter { it.target.isNotEmpty() }.distinctBy { it.target.lowercase() }.toList()
    }

    /** Words in the body (frontmatter excluded); Markdown symbols are not words. */
    fun words(text: String): Int = WORD.findAll(text.substring(bodyStart(text))).count()

    /** First meaningful body line, stripped of Markdown markers, for list rows ([skip] = e.g. the title). */
    fun snippet(text: String, max: Int = 140, skip: String? = null): String {
        val body = text.substring(bodyStart(text))
        return body.lineSequence().map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("```") && it != "---" }
            .map { line ->
                line.replace(Regex("""^(#{1,6}\s+|>\s*|[-*+]\s+(\[[ xX]]\s+)?|\d+[.)]\s+)"""), "")
                    .replace(Regex("""\[\[([^\]|]+)(\|([^\]]+))?]]"""), "$1")
                    .replace(Regex("""[*_~`]"""), "")
                    .trim()
            }
            .firstOrNull { it.isNotEmpty() && !it.equals(skip, ignoreCase = true) }
            ?.take(max).orEmpty()
    }

    // ------------------------------------------------------------------ styling tokens

    enum class Kind { HEADING, BOLD, ITALIC, STRIKE, CODE, CODE_BLOCK, QUOTE, LIST, CHECK_OPEN, CHECK_DONE, HR, LINK, WIKILINK, TAG, MARKER, FRONTMATTER }

    /** A styled range [start, end) with an optional payload (heading level, link target, tag). */
    data class Span(val kind: Kind, val start: Int, val end: Int, val level: Int = 0, val value: String? = null)

    /**
     * Tokenises [text] for the editor's syntax styling. Ranges never change the text, so the
     * editor can style with an identity offset mapping. Order: block spans first, then inline.
     */
    fun spans(text: String): List<Span> {
        val out = mutableListOf<Span>()
        val fm = bodyStart(text)
        if (fm > 0) out += Span(Kind.FRONTMATTER, 0, fm)
        val code = codeRanges(text)
        var i = fm
        var inFence = false
        while (i < text.length) {
            val nl = text.indexOf('\n', i).let { if (it < 0) text.length else it }
            val line = text.substring(i, nl)
            val trimmed = line.trimStart()
            val indent = line.length - trimmed.length
            when {
                trimmed.startsWith("```") -> { out += Span(Kind.CODE_BLOCK, i, nl); inFence = !inFence }
                inFence -> out += Span(Kind.CODE_BLOCK, i, nl)
                else -> {
                    Regex("""^(#{1,6})\s""").find(trimmed)?.let { m ->
                        out += Span(Kind.HEADING, i, nl, level = m.groupValues[1].length)
                        out += Span(Kind.MARKER, i + indent, i + indent + m.value.length)
                    }
                    if (trimmed.startsWith(">")) {
                        out += Span(Kind.QUOTE, i, nl)
                        out += Span(Kind.MARKER, i + indent, i + indent + 1)
                    }
                    if (Regex("""^(-{3,}|\*{3,}|_{3,})\s*$""").matches(trimmed)) out += Span(Kind.HR, i, nl)
                    Regex("""^([-*+]|\d+[.)])\s(\[([ xX])]\s)?""").find(trimmed)?.let { m ->
                        if (!Regex("""^(-{3,}|\*{3,})""").containsMatchIn(trimmed)) {
                            val ms = i + indent
                            out += Span(Kind.LIST, ms, ms + m.groupValues[1].length)
                            if (m.groupValues[2].isNotEmpty()) {
                                val cs = ms + m.groupValues[1].length + 1
                                val done = m.groupValues[3].lowercase() == "x"
                                out += Span(if (done) Kind.CHECK_DONE else Kind.CHECK_OPEN, cs, cs + 3)
                                if (done) out += Span(Kind.STRIKE, cs + 4, nl)
                            }
                        }
                    }
                }
            }
            i = nl + 1
        }
        // inline
        fun inline(re: Regex, kind: Kind, markerLen: Int) {
            re.findAll(text).forEach { m ->
                if (m.range.first < fm || inCode(m.range.first, code)) return@forEach
                out += Span(kind, m.range.first, m.range.last + 1)
                out += Span(Kind.MARKER, m.range.first, m.range.first + markerLen)
                out += Span(Kind.MARKER, m.range.last + 1 - markerLen, m.range.last + 1)
            }
        }
        inline(Regex("""\*\*(?=\S)[^*\n]+?(?<=\S)\*\*"""), Kind.BOLD, 2)
        inline(Regex("""(?<![*\w])\*(?=[^*\s])[^*\n]+?(?<=[^*\s])\*(?![*\w])|(?<![_\w])_(?=\S)[^_\n]+?(?<=\S)_(?![_\w])"""), Kind.ITALIC, 1)
        inline(Regex("""~~(?=\S)[^~\n]+?(?<=\S)~~"""), Kind.STRIKE, 2)
        Regex("`[^`\n]+`").findAll(text).forEach { m ->
            if (m.range.first < fm || out.any { it.kind == Kind.CODE_BLOCK && m.range.first in it.start until it.end }) return@forEach
            out += Span(Kind.CODE, m.range.first, m.range.last + 1)
        }
        WIKI.findAll(text).forEach { m ->
            if (m.range.first < fm || inCode(m.range.first, code)) return@forEach
            out += Span(Kind.WIKILINK, m.range.first, m.range.last + 1, value = m.groupValues[1].trim().removeSuffix(".md"))
        }
        MDLINK.findAll(text).forEach { m ->
            if (m.range.first < fm || inCode(m.range.first, code) || (m.range.first > 0 && text[m.range.first - 1] == '!')) return@forEach
            out += Span(Kind.LINK, m.range.first, m.range.last + 1, value = m.groupValues[2])
        }
        TAG.findAll(text).forEach { m ->
            if (m.range.first < fm || inCode(m.range.first, code)) return@forEach
            val t = m.groupValues[1].trimEnd('/', '-')
            if (t.any { it.isLetter() }) out += Span(Kind.TAG, m.range.first, m.range.first + 1 + t.length, value = t)
        }
        return out
    }
}

/** File names: title = filename (without `.md`). Keeps names valid for Android, Windows and Obsidian links. */
object NoteNames {
    const val EXT = ".md"
    private val BAD = Regex("""[\\/:*?"<>|#^\[\]\u0000-\u001f]""")

    fun sanitize(title: String, fallback: String): String =
        title.replace(BAD, " ").replace(Regex("\\s+"), " ").trim().trimEnd('.').take(120).ifEmpty { fallback }

    fun titleOf(fileName: String): String = fileName.removeSuffix(EXT)

    /** [base] or "base 2", "base 3" … not in [taken] (case-insensitive, without extension). */
    fun unique(base: String, taken: Collection<String>): String {
        val lower = taken.map { it.lowercase() }.toSet()
        if (base.lowercase() !in lower) return base
        var n = 2
        while ("$base $n".lowercase() in lower) n++
        return "$base $n"
    }

    fun isNoteFile(name: String): Boolean = name.endsWith(EXT, ignoreCase = true) && !name.startsWith(".")
    fun isHidden(name: String): Boolean = name.startsWith(".")
}

/** Daily-note template: `{{date}}` (yyyy-MM-dd), `{{weekday}}`, `{{title}}`. */
object DailyTemplate {
    const val DEFAULT = "# {{date}}, {{weekday}}\n\n"
    const val FOLDER = "Daily"

    fun render(template: String, date: java.time.LocalDate, weekday: String): String =
        template.replace("{{date}}", date.toString()).replace("{{weekday}}", weekday).replace("{{title}}", date.toString())

    /** Words the user wrote: body words minus the words the template put there. */
    fun userWords(text: String, rendered: String): Int = (Markdown.words(text) - Markdown.words(rendered)).coerceAtLeast(0)

    fun path(date: java.time.LocalDate): String = "$FOLDER/$date${NoteNames.EXT}"
}
