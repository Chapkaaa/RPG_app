package app.liferpg.core.data.notes

import app.liferpg.game.DailyNoteWritten
import java.time.LocalDate

/** Pure planning for the incremental index refresh and the notes game hooks (unit-tested). */
object NotesIndex {

    data class Indexed(val path: String, val stamp: FileStamp, val deleted: Boolean)

    data class Plan(
        /** Files that are new or whose modified time / size changed: read and re-index. */
        val read: List<FsEntry>,
        /** Indexed paths that no longer exist: mark deleted. */
        val gone: List<String>,
        /** Visible note folders. */
        val folders: List<FsEntry>,
    )

    /** Only `.md` files outside hidden folders are notes; `.tmp`/`.bak` leftovers and dotfiles are ignored. */
    fun visible(entries: List<FsEntry>): List<FsEntry> = entries.filter { e ->
        e.path.split('/').none { NoteNames.isHidden(it) } && (e.isDir || NoteNames.isNoteFile(e.name))
    }

    fun plan(entries: List<FsEntry>, index: List<Indexed>): Plan {
        val vis = visible(entries)
        val files = vis.filter { !it.isDir }
        val byPath = index.associateBy { it.path }
        val read = files.filter { f -> byPath[f.path]?.let { it.deleted || it.stamp != f.stamp() } ?: true }
        val present = files.map { it.path }.toSet()
        val gone = index.filter { !it.deleted && it.path !in present }.map { it.path }
        return Plan(read, gone, vis.filter { it.isDir })
    }

    /** `Daily/2026-11-18.md` → 2026-11-18 (any folder depth is not a daily note). */
    fun dailyDate(path: String): LocalDate? {
        val m = Regex("""^${DailyTemplate.FOLDER}/(\d{4}-\d{2}-\d{2})\.md$""").matchEntire(path) ?: return null
        return runCatching { LocalDate.parse(m.groupValues[1]) }.getOrNull()
    }

    /** Words of the template itself (weekday counted as one word), so they don't count toward the 50. */
    fun templateWords(template: String, date: LocalDate): Int =
        Markdown.words(template.replace("{{weekday}}", "w").replace("{{date}}", date.toString()).replace("{{title}}", date.toString()))

    fun userWords(text: String, template: String, date: LocalDate): Int =
        (Markdown.words(text) - templateWords(template, date)).coerceAtLeast(0)

    sealed interface DailyAction {
        data object None : DailyAction
        data class Record(val words: Int) : DailyAction
        data class Retract(val eventIds: List<String>) : DailyAction
    }

    /**
     * Today's daily note vs the ledger. The bonus exists while today's note has ≥ [minWords] of the
     * user's own words: shortening it below that (same day) withdraws it, writing more gives it back.
     * Closed days are never revisited.
     */
    fun daily(userWords: Int, minWords: Int, liveToday: List<DailyNoteWritten>): DailyAction = when {
        userWords >= minWords && liveToday.none { it.words >= minWords } -> DailyAction.Record(userWords)
        userWords < minWords && liveToday.isNotEmpty() -> DailyAction.Retract(liveToday.map { it.id })
        else -> DailyAction.None
    }
}
