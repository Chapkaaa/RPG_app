package app.liferpg.core.data.tasks

import app.liferpg.game.Difficulty
import app.liferpg.game.GameClock
import app.liferpg.game.GameEvent
import app.liferpg.game.Stat
import app.liferpg.game.SubtaskCompleted
import app.liferpg.game.TaskCompleted
import java.time.LocalDate

/** Priority → difficulty → base XP (spec §7 "priority mapped to difficulty/XP"). */
enum class Priority(val difficulty: Difficulty) {
    LOW(Difficulty.TRIVIAL), NORMAL(Difficulty.EASY), HIGH(Difficulty.MEDIUM), URGENT(Difficulty.HARD)
}

enum class TaskStatus { TODO, DOING, DONE }

data class Task(
    val id: String,
    val listId: String,
    val parentId: String? = null,
    val title: String,
    val description: String = "",
    val dueDay: LocalDate? = null,
    /** Minutes after midnight (local), only with [dueDay]. */
    val dueMinutes: Int? = null,
    val priority: Priority = Priority.NORMAL,
    /** Primary stat (first of [stats]). */
    val stat: Stat = Stat.DIS,
    val tagIds: List<String> = emptyList(),
    val status: TaskStatus = TaskStatus.TODO,
    val completedAt: Long? = null,
    val completedDay: LocalDate? = null,
    val gameEventId: String? = null,
    val sortOrder: Int = 0,
    val createdAt: Long = 0,
    /** Every stat the task counts for, XP split equally; empty = just [stat]. */
    val stats: List<Stat> = emptyList(),
) {
    val done: Boolean get() = status == TaskStatus.DONE
    val allStats: List<Stat> get() = app.liferpg.game.statsOf(stat, stats)
}

data class TaskList(val id: String, val name: String, val color: String, val sortOrder: Int = 0)

/** Tabs in this order: All, Today, Upcoming, Done. */
enum class TaskView { ALL, TODAY, UPCOMING, DONE }
enum class TaskSort { DUE, PRIORITY, CREATED, TITLE }

data class TaskFilter(
    val view: TaskView = TaskView.ALL,
    val listId: String? = null,
    val stat: Stat? = null,
    val tagId: String? = null,
    val query: String = "",
    val sort: TaskSort = TaskSort.DUE,
)

/** A task with its (filtered-in) children, for the nested list. */
data class TaskNode(val task: Task, val depth: Int, val children: List<TaskNode>, val overdue: Boolean)

/** Pure task rules (spec §4.2 task XP + §7 views). */
object TaskRules {

    /** Late if completed after its due day (date-only) or after its due date-time. */
    fun isOverdue(t: Task, atMillis: Long, clock: GameClock): Boolean {
        val due = t.dueDay ?: return false
        val minutes = t.dueMinutes
        return if (minutes == null) {
            clock.dayOf(atMillis).isAfter(due)
        } else {
            atMillis > due.atTime(minutes / 60, minutes % 60).atZone(clock.zone).toInstant().toEpochMilli()
        }
    }

    fun children(id: String, all: List<Task>): List<Task> = all.filter { it.parentId == id }

    fun descendants(id: String, all: List<Task>): List<Task> {
        val out = ArrayList<Task>()
        val stack = ArrayDeque(children(id, all))
        val seen = HashSet<String>()
        while (stack.isNotEmpty()) {
            val t = stack.removeLast()
            if (!seen.add(t.id)) continue // cycle guard
            out += t
            stack.addAll(children(t.id, all))
        }
        return out
    }

    fun depthOf(t: Task, all: List<Task>): Int {
        var d = 0
        var p = t.parentId
        val byId = all.associateBy { it.id }
        while (p != null && d < 64) { d++; p = byId[p]?.parentId }
        return d
    }

    /** Parent bonus applies when the task has subtasks and every one of them (any depth) is done. */
    fun allSubtasksDone(t: Task, all: List<Task>): Boolean {
        val d = descendants(t.id, all)
        return d.isNotEmpty() && d.all { it.done }
    }

    /** The engine event for completing [t] at [atMillis]. Top-level → TaskCompleted, nested → SubtaskCompleted. */
    fun completionEvent(t: Task, all: List<Task>, id: String, atMillis: Long, clock: GameClock): GameEvent {
        val day = clock.dayOf(atMillis).toString()
        val overdue = isOverdue(t, atMillis, clock)
        val bonus = allSubtasksDone(t, all)
        val d = t.priority.difficulty
        return if (t.parentId == null) {
            TaskCompleted(id, atMillis, day, t.id, t.title, t.stat, d, overdue, bonus, stats = app.liferpg.game.eventStats(t.stat, t.stats))
        } else {
            SubtaskCompleted(id, atMillis, day, t.id, t.title, t.stat, d, overdue, bonus, stats = app.liferpg.game.eventStats(t.stat, t.stats))
        }
    }

    // ------------------------------------------------------------------ views

    private fun inView(t: Task, view: TaskView, today: LocalDate): Boolean = when (view) {
        TaskView.TODAY -> !t.done && t.dueDay != null && !t.dueDay.isAfter(today)
        TaskView.UPCOMING -> !t.done && t.dueDay != null && t.dueDay.isAfter(today)
        TaskView.ALL -> !t.done
        TaskView.DONE -> t.done
    }

    internal fun matches(t: Task, f: TaskFilter): Boolean {
        if (f.stat != null && f.stat !in t.allStats) return false
        if (f.tagId != null && f.tagId !in t.tagIds) return false
        val q = f.query.trim()
        if (q.isNotEmpty() && !t.title.contains(q, true) && !t.description.contains(q, true)) return false
        return true
    }

    /** By due date: today first, then overdue (oldest first), then later, then no date. */
    internal fun dueBucket(due: LocalDate?, today: LocalDate): Int = when {
        due == null -> 3
        due == today -> 0
        due.isBefore(today) -> 1
        else -> 2
    }

    /** [due] = the date a top-level task sorts by (its own, or its earliest open subtask's). */
    private fun comparator(sort: TaskSort, today: LocalDate, due: (Task) -> LocalDate?): Comparator<Task> = when (sort) {
        TaskSort.DUE -> compareBy<Task>({ dueBucket(due(it), today) }, { due(it) }, { it.dueMinutes ?: Int.MAX_VALUE }, { -it.priority.ordinal })
        TaskSort.PRIORITY -> compareBy<Task>({ -it.priority.ordinal }, { it.dueDay == null }, { it.dueDay })
        TaskSort.CREATED -> compareByDescending { it.createdAt }
        TaskSort.TITLE -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
    }.thenBy { it.sortOrder }.thenBy { it.id }

    /**
     * Top-level tasks of the chosen list whose subtree contains a task matching the view and the
     * filters; each is returned with its whole subtree (open views hide nothing below a match so
     * the parent bonus stays visible). Done view shows completed items flat.
     */
    fun tree(all: List<Task>, f: TaskFilter, today: LocalDate, nowMillis: Long, clock: GameClock): List<TaskNode> {
        val scoped = if (f.listId == null) all else all.filter { it.listId == f.listId }
        val byParent = scoped.groupBy { it.parentId }
        fun node(t: Task, depth: Int): TaskNode = TaskNode(
            t, depth,
            byParent[t.id].orEmpty().sortedWith(compareBy<Task>({ it.sortOrder }, { it.createdAt }, { it.id })).map { node(it, depth + 1) },
            !t.done && isOverdue(t, nowMillis, clock),
        )
        if (f.view == TaskView.DONE) {
            return scoped.filter { it.done && matches(it, f) }
                .sortedByDescending { it.completedAt ?: 0 }
                .map { TaskNode(it, 0, emptyList(), false) }
        }
        val roots = scoped.filter { it.parentId == null || scoped.none { p -> p.id == it.parentId } }
        val effectiveDue = HashMap<String, LocalDate?>()
        return roots.filter { r ->
            val subtree = listOf(r) + descendants(r.id, scoped)
            effectiveDue[r.id] = r.dueDay ?: subtree.filter { !it.done }.mapNotNull { it.dueDay }.minOrNull()
            !r.done && subtree.any { inView(it, f.view, today) && matches(it, f) }
        }.sortedWith(comparator(f.sort, today) { effectiveDue[it.id] ?: it.dueDay }).map { node(it, 0) }
    }

    /** "N open today" for the Hub: open tasks due today or overdue. */
    fun openToday(all: List<Task>, today: LocalDate): Int = all.count { !it.done && it.dueDay != null && !it.dueDay.isAfter(today) }
}
