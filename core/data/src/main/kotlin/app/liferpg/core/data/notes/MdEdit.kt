package app.liferpg.core.data.notes

/** Text + selection, as the editor holds it. Pure so the toolbar logic is unit-tested. */
data class MdText(val text: String, val start: Int, val end: Int = start) {
    val selMin: Int get() = minOf(start, end)
    val selMax: Int get() = maxOf(start, end)
}

/** Formatting-toolbar operations (HANDOFF §8.14). Each toggles: applying twice restores the text. */
object MdEdit {

    enum class Inline(val marker: String) { BOLD("**"), ITALIC("*"), STRIKE("~~"), CODE("`") }

    enum class Prefix(val token: String) { BULLET("- "), NUMBERED("1. "), CHECK("- [ ] "), QUOTE("> ") }

    /** Wraps the selection (or the word at the caret, or inserts an empty pair) in [style]'s marker; unwraps if already wrapped. */
    fun inline(v: MdText, style: Inline): MdText {
        val m = style.marker
        var s = v.selMin
        var e = v.selMax
        val t = v.text
        // No selection: act on the word at the caret and leave the caret after it, so typing continues.
        val atCaret = s == e
        if (atCaret) {
            while (s > 0 && !t[s - 1].isWhitespace()) s--
            while (e < t.length && !t[e].isWhitespace()) e++
            if (s == e) return MdText(t.substring(0, s) + m + m + t.substring(s), s + m.length)
        }
        val inner = t.substring(s, e)
        fun result(text: String, a: Int, b: Int) = if (atCaret) MdText(text, b) else MdText(text, a, b)
        // already wrapped inside the selection
        if (inner.length >= 2 * m.length && inner.startsWith(m) && inner.endsWith(m) && !(style == Inline.ITALIC && inner.startsWith("**") && !inner.startsWith("***"))) {
            val un = inner.substring(m.length, inner.length - m.length)
            return result(t.substring(0, s) + un + t.substring(e), s, s + un.length)
        }
        // wrapped just outside the selection
        if (s >= m.length && e + m.length <= t.length && t.substring(s - m.length, s) == m && t.substring(e, e + m.length) == m) {
            return result(t.substring(0, s - m.length) + inner + t.substring(e + m.length), s - m.length, e - m.length)
        }
        val wrapped = t.substring(0, s) + m + inner + m + t.substring(e)
        return if (atCaret) MdText(wrapped, e + 2 * m.length) else MdText(wrapped, s + m.length, e + m.length)
    }

    private fun lineStart(t: String, pos: Int): Int = t.lastIndexOf('\n', (pos - 1).coerceAtLeast(-1)).let { if (pos == 0) 0 else it + 1 }

    /** Line start offsets covered by the selection. */
    private fun lines(v: MdText): List<Int> {
        val t = v.text
        val out = mutableListOf(lineStart(t, v.selMin))
        var i = t.indexOf('\n', out.first())
        while (i in 0 until v.selMax) { out += i + 1; i = t.indexOf('\n', i + 1) }
        return out
    }

    private val ANY_PREFIX = Regex("""^(\s*)(- \[[ xX]] |[-*+] |\d+[.)] |> )""")

    /** Toggles a list / checklist / quote prefix on every selected line (replacing a different list prefix). */
    fun prefix(v: MdText, p: Prefix): MdText {
        var t = v.text
        var start = v.start
        var end = v.end
        var n = 1
        for (ls0 in lines(v).reversed()) {
            val ls = ls0
            val le = t.indexOf('\n', ls).let { if (it < 0) t.length else it }
            val line = t.substring(ls, le)
            val m = ANY_PREFIX.find(line)
            val existing = m?.groupValues?.get(2)
            val same = existing != null && when (p) {
                Prefix.NUMBERED -> existing.matches(Regex("""\d+[.)] """))
                Prefix.BULLET -> existing.matches(Regex("""[-*+] """))
                Prefix.CHECK -> existing.startsWith("- [")
                Prefix.QUOTE -> existing == "> "
            }
            val indent = m?.groupValues?.get(1)?.length ?: (line.length - line.trimStart().length)
            val removeLen = existing?.length ?: 0
            val insert = if (same) "" else if (p == Prefix.NUMBERED) "${n}. " else p.token
            val at = ls + indent
            t = t.substring(0, at) + insert + t.substring(at + removeLen)
            val delta = insert.length - removeLen
            if (start >= at) start = (start + delta).coerceAtLeast(at)
            if (end >= at) end = (end + delta).coerceAtLeast(at)
            n++
        }
        // numbered lists were inserted bottom-up: renumber top-down
        if (p == Prefix.NUMBERED) {
            var k = 1
            val ls = lines(MdText(t, minOf(start, end), maxOf(start, end)))
            for (l in ls) {
                val le = t.indexOf('\n', l).let { if (it < 0) t.length else it }
                val line = t.substring(l, le)
                val m = Regex("""^(\s*)(\d+)([.)] )""").find(line) ?: continue
                val numStart = l + m.groupValues[1].length
                val old = m.groupValues[2]
                val new = k.toString()
                t = t.substring(0, numStart) + new + t.substring(numStart + old.length)
                val d = new.length - old.length
                if (start > numStart) start += d
                if (end > numStart) end += d
                k++
            }
        }
        return MdText(t, start, end)
    }

    /** Cycles the current line's heading: none → # → ## → ### → none. */
    fun heading(v: MdText): MdText {
        val t = v.text
        val ls = lineStart(t, v.selMin)
        val le = t.indexOf('\n', ls).let { if (it < 0) t.length else it }
        val line = t.substring(ls, le)
        val m = Regex("""^(#{1,6}) """).find(line)
        val level = m?.groupValues?.get(1)?.length ?: 0
        val newPrefix = when (level) { 0 -> "# "; 1 -> "## "; 2 -> "### "; else -> "" }
        val oldLen = m?.value?.length ?: 0
        val nt = t.substring(0, ls) + newPrefix + t.substring(ls + oldLen)
        val d = newPrefix.length - oldLen
        return MdText(nt, (v.start + d).coerceAtLeast(ls), (v.end + d).coerceAtLeast(ls))
    }

    /** Inserts a `---` divider on its own line at the caret. */
    fun divider(v: MdText): MdText {
        val t = v.text
        val at = v.selMax
        val before = if (at == 0 || t[at - 1] == '\n') "" else "\n"
        val after = if (at < t.length && t[at] == '\n') "\n" else "\n\n"
        val ins = "$before---$after"
        return MdText(t.substring(0, at) + ins + t.substring(at), at + ins.length)
    }

    /**
     * Wraps the selection (or the word at the caret) in `[[ ]]`, or inserts `[[]]` with the caret
     * inside on an empty spot; unwraps an existing wikilink.
     */
    fun wikilink(v: MdText): MdText {
        val t = v.text
        var s = v.selMin
        var e = v.selMax
        val atCaret = s == e
        if (atCaret) {
            while (s > 0 && !t[s - 1].isWhitespace() && t[s - 1] != '[') s--
            while (e < t.length && !t[e].isWhitespace() && t[e] != ']') e++
        }
        if (s >= 2 && e + 2 <= t.length && t.substring(s - 2, s) == "[[" && t.substring(e, e + 2) == "]]") {
            val nt = t.substring(0, s - 2) + t.substring(s, e) + t.substring(e + 2)
            return if (atCaret) MdText(nt, e - 2) else MdText(nt, s - 2, e - 2)
        }
        val nt = t.substring(0, s) + "[[" + t.substring(s, e) + "]]" + t.substring(e)
        return when {
            atCaret && s == e -> MdText(nt, s + 2)
            atCaret -> MdText(nt, e + 4)
            else -> MdText(nt, s + 2, e + 2)
        }
    }

    /** Inserts `#` at the caret (start of a tag), with a space before it if needed. */
    fun tag(v: MdText): MdText {
        val t = v.text
        val at = v.selMax
        val ins = if (at > 0 && !t[at - 1].isWhitespace()) " #" else "#"
        return MdText(t.substring(0, at) + ins + t.substring(at), at + ins.length)
    }

    /** Toggles `- [ ]` ↔ `- [x]` on the line that contains [pos] (tap on a checkbox in preview). */
    fun toggleCheck(text: String, pos: Int): String {
        val ls = lineStart(text, pos.coerceIn(0, text.length))
        val le = text.indexOf('\n', ls).let { if (it < 0) text.length else it }
        val line = text.substring(ls, le)
        val m = Regex("""^(\s*[-*+] \[)([ xX])(])""").find(line) ?: return text
        val at = ls + m.groupValues[1].length
        val now = if (m.groupValues[2] == " ") "x" else " "
        return text.substring(0, at) + now + text.substring(at + 1)
    }

    /**
     * Wikilink autocomplete: if the caret is inside an unfinished `[[query`, returns the query and
     * where it starts; [complete] then inserts `Title]]`.
     */
    fun linkQuery(v: MdText): Pair<String, Int>? {
        if (v.start != v.end) return null
        val t = v.text
        val ls = lineStart(t, v.start)
        val before = t.substring(ls, v.start)
        val open = before.lastIndexOf("[[")
        if (open < 0) return null
        val q = before.substring(open + 2)
        if (q.contains("]]") || q.contains('|')) return null
        return q to (ls + open + 2)
    }

    fun complete(v: MdText, queryStart: Int, title: String): MdText {
        val t = v.text
        val rest = t.substring(v.start)
        val closeExisting = rest.startsWith("]]")
        val ins = title + if (closeExisting) "" else "]]"
        val nt = t.substring(0, queryStart) + ins + rest
        val caret = queryStart + title.length + 2
        return MdText(nt, caret.coerceAtMost(nt.length))
    }

    /** The wikilink target under the caret (to offer "Open" while editing), or null. */
    fun linkAt(text: String, pos: Int): String? =
        Markdown.spans(text).firstOrNull { it.kind == Markdown.Kind.WIKILINK && pos > it.start && pos < it.end }?.value
}
