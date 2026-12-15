package app.liferpg.core.data.notes

import app.liferpg.game.DailyNoteWritten
import app.liferpg.game.EconomyConfig
import app.liferpg.game.GameEngine
import app.liferpg.game.GameEvent
import app.liferpg.game.NoteCreated
import app.liferpg.game.Stat
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.time.LocalDate

/** In-memory [NoteFs]; [failAfter] makes the n-th mutating call throw (a "crash" mid-save). */
class MemFs(var failAfter: Int = Int.MAX_VALUE) : NoteFs {
    val files = linkedMapOf<String, Pair<String, Long>>()
    val dirs = mutableSetOf("")
    private var clock = 1_000L
    private var ops = 0

    private fun tick() { if (++ops > failAfter) throw IllegalStateException("crash") }

    /** The next [after] mutating calls succeed, the one after that throws. */
    fun armCrash(after: Int) { ops = 0; failAfter = after }
    private fun parent(p: String) = p.substringBeforeLast('/', "")

    override suspend fun walk(): List<FsEntry> =
        dirs.filter { it.isNotEmpty() }.map { FsEntry(it, true, 0, 0) } + files.map { (p, v) -> FsEntry(p, false, v.second, v.first.length.toLong()) }

    override suspend fun list(dir: String) = walk().filter { it.parent == dir }
    override suspend fun stat(path: String) = walk().firstOrNull { it.path == path }
    override suspend fun read(path: String) = files[path]?.first
    override suspend fun write(path: String, text: String) { tick(); require(parent(path) in dirs); files[path] = text to clock++ }
    override suspend fun mkdirs(dir: String) { var d = dir; while (d.isNotEmpty()) { dirs += d; d = parent(d) } }
    override suspend fun rename(path: String, newName: String): Boolean {
        tick()
        val np = if (parent(path).isEmpty()) newName else parent(path) + "/" + newName
        if (np in files || np in dirs) return false
        val v = files.remove(path) ?: return false
        files[np] = v
        return true
    }
    override suspend fun move(path: String, toDir: String): Boolean {
        tick()
        val np = if (toDir.isEmpty()) path.substringAfterLast('/') else toDir + "/" + path.substringAfterLast('/')
        if (np in files) return false
        val v = files.remove(path) ?: return false
        files[np] = v
        return true
    }
    override suspend fun delete(path: String): Boolean { tick(); return files.remove(path) != null }
    fun externalEdit(path: String, text: String) { files[path] = text to clock++ }
}

class MarkdownTest {
    private val note = """
        ---
        tags: [work, "плани"]
        aliases: x
        ---
        # Meeting with #team
        Talk about [[Project Alpha]] and [[Budget|money]], see [[Folder/Deep note#Part]].
        Not a tag: https://x.y/#anchor, `#code`, ##, #123, C#.
        - [ ] buy #milk
        ```
        #notatag [[NotALink]]
        ```
    """.trimIndent()

    @Test fun `tags from body and frontmatter, deduplicated, not in code or urls`() {
        assertThat(Markdown.tags(note)).containsExactly("work", "плани", "team", "milk").inOrder()
    }

    @Test fun `wikilinks with alias and heading, not in code`() {
        assertThat(Markdown.wikilinks(note).map { it.target }).containsExactly("Project Alpha", "Budget", "Folder/Deep note").inOrder()
        assertThat(Markdown.wikilinks(note)[1].alias).isEqualTo("money")
    }

    @Test fun `word count skips frontmatter and markdown symbols`() {
        assertThat(Markdown.words("---\ntags: a b c\n---\n# Hello world\n- [ ] one, two-three!\n> п'ять")).isEqualTo(5)
        assertThat(Markdown.words("")).isEqualTo(0)
    }

    @Test fun `snippet strips markers`() {
        assertThat(Markdown.snippet("---\na: 1\n---\n\n## Title here\nbody")).isEqualTo("Title here")
        assertThat(Markdown.snippet("- [x] done [[Link|alias]] **bold**")).isEqualTo("done Link bold")
        assertThat(Markdown.snippet("# Ideas\nRandom ideas", skip = "ideas")).isEqualTo("Random ideas")
    }

    @Test fun `styling spans cover headings, quotes, checks, inline styles, links and tags`() {
        val t = "# Head\n> quote\n- [x] done\n**b** *i* ~~s~~ `c` [[W]] [l](http://a) #tag"
        val kinds = Markdown.spans(t).map { it.kind }.toSet()
        assertThat(kinds).containsAtLeast(
            Markdown.Kind.HEADING, Markdown.Kind.QUOTE, Markdown.Kind.CHECK_DONE, Markdown.Kind.BOLD, Markdown.Kind.ITALIC,
            Markdown.Kind.STRIKE, Markdown.Kind.CODE, Markdown.Kind.WIKILINK, Markdown.Kind.LINK, Markdown.Kind.TAG, Markdown.Kind.MARKER,
        )
        val w = Markdown.spans(t).first { it.kind == Markdown.Kind.WIKILINK }
        assertThat(t.substring(w.start, w.end)).isEqualTo("[[W]]")
        assertThat(Markdown.spans(t).first { it.kind == Markdown.Kind.HEADING }.level).isEqualTo(1)
    }

    @Test fun `file names are safe and unique`() {
        assertThat(NoteNames.sanitize("a/b:c*?#[x]", "U")).isEqualTo("a b c x")
        assertThat(NoteNames.sanitize("   ", "Untitled")).isEqualTo("Untitled")
        assertThat(NoteNames.unique("Note", listOf("note", "Note 2"))).isEqualTo("Note 3")
    }
}

class MdEditTest {
    @Test fun `bold toggles around selection and the word at the caret`() {
        val a = MdEdit.inline(MdText("hello world", 0, 5), MdEdit.Inline.BOLD)
        assertThat(a.text).isEqualTo("**hello** world")
        assertThat(MdEdit.inline(a, MdEdit.Inline.BOLD).text).isEqualTo("hello world")
        val caret = MdEdit.inline(MdText("hello world", 8), MdEdit.Inline.ITALIC)
        assertThat(caret).isEqualTo(MdText("hello *world*", 13)) // caret after the word: typing continues
        assertThat(MdEdit.inline(MdText("**bold**", 4), MdEdit.Inline.BOLD)).isEqualTo(MdText("bold", 4))
        val empty = MdEdit.inline(MdText("a ", 2), MdEdit.Inline.STRIKE)
        assertThat(empty).isEqualTo(MdText("a ~~~~", 4))
    }

    @Test fun `list prefixes toggle and replace each other on every selected line`() {
        val t = "one\ntwo\nthree"
        val b = MdEdit.prefix(MdText(t, 0, t.length), MdEdit.Prefix.BULLET)
        assertThat(b.text).isEqualTo("- one\n- two\n- three")
        val n = MdEdit.prefix(MdText(b.text, 0, b.text.length), MdEdit.Prefix.NUMBERED)
        assertThat(n.text).isEqualTo("1. one\n2. two\n3. three")
        val c = MdEdit.prefix(MdText("task", 4), MdEdit.Prefix.CHECK)
        assertThat(c).isEqualTo(MdText("- [ ] task", 10))
        assertThat(MdEdit.prefix(c, MdEdit.Prefix.CHECK).text).isEqualTo("task")
        assertThat(MdEdit.prefix(MdText("x", 0), MdEdit.Prefix.QUOTE).text).isEqualTo("> x")
    }

    @Test fun `heading cycles, divider and wikilink`() {
        var v = MdText("Title", 2)
        v = MdEdit.heading(v); assertThat(v.text).isEqualTo("# Title")
        v = MdEdit.heading(v); assertThat(v.text).isEqualTo("## Title")
        v = MdEdit.heading(MdEdit.heading(v)); assertThat(v.text).isEqualTo("Title")
        assertThat(MdEdit.divider(MdText("ab", 2)).text).isEqualTo("ab\n---\n\n")
        val w = MdEdit.wikilink(MdText("see Note", 4, 8))
        assertThat(w.text).isEqualTo("see [[Note]]")
        assertThat(MdEdit.wikilink(w).text).isEqualTo("see Note")
        assertThat(MdEdit.wikilink(MdText("see Note", 8))).isEqualTo(MdText("see [[Note]]", 12))
        assertThat(MdEdit.wikilink(MdText("see ", 4))).isEqualTo(MdText("see [[]]", 6))
        assertThat(MdEdit.tag(MdText("x", 1)).text).isEqualTo("x #")
    }

    @Test fun `checkbox toggles and wikilink autocomplete`() {
        assertThat(MdEdit.toggleCheck("a\n- [ ] b", 4)).isEqualTo("a\n- [x] b")
        assertThat(MdEdit.toggleCheck("- [x] b", 0)).isEqualTo("- [ ] b")
        val v = MdText("go to [[Pro", 11)
        val (q, at) = MdEdit.linkQuery(v)!!
        assertThat(q).isEqualTo("Pro")
        val done = MdEdit.complete(v, at, "Project Alpha")
        assertThat(done.text).isEqualTo("go to [[Project Alpha]]")
        assertThat(done.start).isEqualTo(done.text.length)
        assertThat(MdEdit.linkQuery(MdText("[[done]] x", 10))).isNull()
        assertThat(MdEdit.linkAt("x [[Note A]] y", 5)).isEqualTo("Note A")
    }
}

class NoteStoreTest {
    @Test fun `atomic save replaces the file and leaves no leftovers`() = runBlocking {
        val fs = MemFs()
        val store = NoteStore(fs)
        store.save("a.md", "v1")
        store.save("a.md", "v2")
        assertThat(fs.files.keys).containsExactly("a.md")
        assertThat(fs.read("a.md")).isEqualTo("v2")
    }

    @Test fun `a crash at any step of a save never loses the old or the new version`() = runBlocking {
        for (crashAt in 0..6) {
            val fs = MemFs()
            NoteStore(fs).save("n.md", "old")
            fs.armCrash(crashAt)
            runCatching { NoteStore(fs).save("n.md", "new") }
            fs.failAfter = Int.MAX_VALUE
            NoteStore(fs).recover(fs.walk())
            val visible = fs.files.keys.filter { !it.startsWith(".") }
            assertThat(visible).containsExactly("n.md")
            assertThat(fs.read("n.md")).isAnyOf("old", "new")
            assertThat(fs.files.keys.filter { it.startsWith(".") }).isEmpty()
        }
    }

    @Test fun `external change since opening keeps both versions`() = runBlocking {
        val fs = MemFs()
        val store = NoteStore(fs)
        val stamp = store.save("Plan.md", "mine v1")
        fs.externalEdit("Plan.md", "edited in Obsidian")
        val r = store.saveChecked("Plan.md", "mine v2", stamp, "mine v1", "conflict 2026-11-18 1530")
        assertThat(r).isInstanceOf(NoteStore.SaveResult.Conflict::class.java)
        r as NoteStore.SaveResult.Conflict
        assertThat(r.path).isEqualTo("Plan (conflict 2026-11-18 1530).md")
        assertThat(fs.read("Plan.md")).isEqualTo("edited in Obsidian")
        assertThat(fs.read(r.path)).isEqualTo("mine v2")
    }

    @Test fun `our own earlier write whose result was lost is not a conflict`() = runBlocking {
        val fs = MemFs()
        val store = NoteStore(fs)
        val s0 = store.save("n.md", "H")
        // save #1 wrote "He" but the editor never got its result (cancelled), so it still holds s0 / "H"
        store.save("n.md", "He")
        val r = store.saveChecked("n.md", "Hello", s0, "H", "c", ownText = "He")
        assertThat(r).isInstanceOf(NoteStore.SaveResult.Saved::class.java)
        assertThat(fs.files.keys.filter { !it.startsWith(".") }).containsExactly("n.md")
        assertThat(fs.read("n.md")).isEqualTo("Hello")
    }

    @Test fun `a stale or wrong modified time alone is not a conflict`() = runBlocking {
        val fs = MemFs()
        val store = NoteStore(fs)
        store.save("a.md", "v1")
        // provider reports a different stamp than the one we hold, content unchanged
        val r = store.saveChecked("a.md", "v2", FileStamp(-1, -1), "v1", "c")
        assertThat(r).isInstanceOf(NoteStore.SaveResult.Saved::class.java)
        assertThat(fs.files.keys).containsExactly("a.md")
        assertThat(fs.read("a.md")).isEqualTo("v2")
    }

    @Test fun `unchanged file saves normally, deleted elsewhere is recreated`() = runBlocking {
        val fs = MemFs()
        val store = NoteStore(fs)
        val s1 = store.save("a.md", "1")
        val r = store.saveChecked("a.md", "2", s1, "1", "c")
        assertThat(r).isInstanceOf(NoteStore.SaveResult.Saved::class.java)
        fs.files.remove("a.md")
        assertThat(store.saveChecked("a.md", "3", (r as NoteStore.SaveResult.Saved).stamp, "2", "c")).isInstanceOf(NoteStore.SaveResult.Saved::class.java)
        assertThat(fs.read("a.md")).isEqualTo("3")
    }

    @Test fun `recovery finishes an interrupted first save and trash keeps files`() = runBlocking {
        val fs = MemFs()
        fs.write(".new.md.tmp", "draft")
        NoteStore(fs).recover(fs.walk())
        assertThat(fs.read("new.md")).isEqualTo("draft")
        fs.write("x.md", "keep")
        fs.mkdirs(NoteStore.TRASH)
        fs.write(".trash/x.md", "older")
        assertThat(NoteStore(fs).trash("x.md")).isTrue()
        assertThat(fs.read(".trash/x 2.md")).isEqualTo("keep")
    }
}

class NotesIndexTest {
    @Test fun `incremental plan reads only new or changed notes and drops gone ones`() {
        val entries = listOf(
            FsEntry("Daily", true, 0, 0), FsEntry("Daily/2026-11-18.md", false, 10, 5), FsEntry("a.md", false, 7, 3),
            FsEntry("b.md", false, 9, 1), FsEntry(".obsidian", true, 0, 0), FsEntry(".a.md.tmp", false, 1, 1), FsEntry("img.png", false, 1, 1),
        )
        val index = listOf(
            NotesIndex.Indexed("a.md", FileStamp(7, 3), false),
            NotesIndex.Indexed("b.md", FileStamp(8, 1), false),
            NotesIndex.Indexed("old.md", FileStamp(1, 1), false),
        )
        val p = NotesIndex.plan(entries, index)
        assertThat(p.read.map { it.path }).containsExactly("Daily/2026-11-18.md", "b.md")
        assertThat(p.gone).containsExactly("old.md")
        assertThat(p.folders.map { it.path }).containsExactly("Daily")
        assertThat(NotesIndex.dailyDate("Daily/2026-11-18.md")).isEqualTo(LocalDate.of(2026, 11, 18))
        assertThat(NotesIndex.dailyDate("Work/Daily/2026-11-18.md")).isNull()
    }
}

/** The notes game hooks (§4.2) end to end on the engine. */
class NotesGameTest {
    private val cfg = EconomyConfig()
    private val day = LocalDate.of(2026, 11, 18)
    private val engine = GameEngine(cfg, day.minusDays(30))
    private val template = "# {{date}}, {{weekday}}\n\n"
    private var n = 0
    private fun intXp(events: List<GameEvent>) = engine.replay(events).state.statXp.getValue(Stat.INT)
    private fun created(d: LocalDate = day) = NoteCreated("c${n++}", 1_000L + n, d.toString(), "note$n", "Note $n")
    private fun daily(words: Int, d: LocalDate = day) = DailyNoteWritten("d${n++}", 1_000L + n, d.toString(), "daily", words)
    private fun text(words: Int) = DailyTemplate.render(template, day, "Wednesday") + List(words) { "word$it" }.joinToString(" ")

    @Test fun `new note +5 INT, daily note +10 INT once, notes capped at 30 INT per day`() {
        assertThat(intXp(listOf(created()))).isEqualTo(5)
        assertThat(intXp(listOf(daily(60), daily(80)))).isEqualTo(10)
        val many = List(8) { created() } + daily(60)
        assertThat(intXp(many)).isEqualTo(cfg.notesDailyCapXp)
        assertThat(intXp(many + created(day.plusDays(1)))).isEqualTo(cfg.notesDailyCapXp + 5)
    }

    @Test fun `only the user's own words count, 50 is the threshold`() {
        assertThat(NotesIndex.userWords(text(49), template, day)).isEqualTo(49)
        assertThat(NotesIndex.daily(49, cfg.dailyNoteMinWords, emptyList())).isEqualTo(NotesIndex.DailyAction.None)
        assertThat(NotesIndex.daily(NotesIndex.userWords(text(50), template, day), cfg.dailyNoteMinWords, emptyList()))
            .isEqualTo(NotesIndex.DailyAction.Record(50))
    }

    @Test fun `shortening the daily note below 50 words withdraws the bonus and writing more restores it`() {
        val ledger = mutableListOf<GameEvent>()
        fun sync(words: Int) {
            when (val a = NotesIndex.daily(words, cfg.dailyNoteMinWords, ledger.filterIsInstance<DailyNoteWritten>())) {
                is NotesIndex.DailyAction.Record -> ledger += daily(a.words)
                is NotesIndex.DailyAction.Retract -> ledger.removeAll { it.id in a.eventIds }
                NotesIndex.DailyAction.None -> Unit
            }
        }
        sync(70); assertThat(intXp(ledger)).isEqualTo(10)
        sync(90); assertThat(ledger).hasSize(1)
        sync(20); assertThat(intXp(ledger)).isEqualTo(0)
        sync(55); assertThat(intXp(ledger)).isEqualTo(10)
    }
}
