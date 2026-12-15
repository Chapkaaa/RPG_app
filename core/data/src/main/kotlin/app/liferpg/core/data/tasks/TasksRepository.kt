package app.liferpg.core.data.tasks

import app.liferpg.core.data.common.Ids
import app.liferpg.core.data.common.JsonLists
import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.common.enumOr
import app.liferpg.core.data.db.TaskDao
import app.liferpg.core.data.db.TaskEntity
import app.liferpg.core.data.db.TaskListEntity
import app.liferpg.core.data.game.GameRepository
import app.liferpg.game.Stat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

interface TasksRepository {
    val tasks: Flow<List<Task>>
    val lists: Flow<List<TaskList>>
    /** Hub: open tasks due today or overdue. */
    val openToday: Flow<Int>

    suspend fun task(id: String): Task?
    suspend fun draft(listId: String?, parentId: String?): Task
    suspend fun save(task: Task): String
    suspend fun quickAdd(title: String, dueDay: LocalDate?, priority: Priority): String
    suspend fun setDone(id: String, done: Boolean)
    /** Deletes the task and its whole subtree (soft). XP already earned stays. */
    suspend fun delete(id: String)

    suspend fun saveList(list: TaskList)
    /** Deletes a list; its tasks move to the Inbox. The Inbox itself cannot be deleted. */
    suspend fun deleteList(id: String)
}

@Singleton
class TasksRepositoryImpl @Inject constructor(
    private val dao: TaskDao,
    private val game: GameRepository,
    private val time: TimeProvider,
) : TasksRepository {

    override val tasks: Flow<List<Task>> = dao.observeTasks().map { rows -> rows.map { it.toModel() } }

    override val lists: Flow<List<TaskList>> = dao.observeLists().map { rows ->
        val l = rows.map { TaskList(it.id, it.name, it.color, it.sortOrder) }
        if (l.none { it.id == INBOX_ID }) listOf(TaskList(INBOX_ID, "Inbox", "secondary", -1)) + l else l
    }

    override val openToday: Flow<Int> = combine(tasks, game.hero.filterNotNull()) { t, hero -> TaskRules.openToday(t, hero.today) }

    override suspend fun task(id: String): Task? = dao.task(id)?.takeIf { it.deletedAt == null }?.toModel()

    override suspend fun draft(listId: String?, parentId: String?): Task {
        val parent = parentId?.let { task(it) }
        val now = time.nowMillis()
        return Task(
            id = Ids.newId(now), listId = parent?.listId ?: listId ?: INBOX_ID, parentId = parent?.id, title = "",
            stat = parent?.stat ?: Stat.DIS, stats = parent?.stats.orEmpty(), priority = parent?.priority ?: Priority.NORMAL, tagIds = parent?.tagIds.orEmpty(),
            createdAt = now,
        )
    }

    override suspend fun save(task: Task): String {
        ensureInbox()
        val now = time.nowMillis()
        val old = dao.task(task.id)
        // completion fields are owned by setDone()
        val merged = if (old == null) task else task.copy(
            status = enumOr(old.status, TaskStatus.TODO), completedAt = old.completedAt,
            completedDay = old.completedDay?.let(LocalDate::parse), gameEventId = old.gameEventId,
        )
        dao.upsertTask(merged.toEntity(createdAt = old?.createdAt ?: now, updatedAt = now))
        return task.id
    }

    override suspend fun quickAdd(title: String, dueDay: LocalDate?, priority: Priority): String {
        val t = draft(null, null).copy(title = title.trim(), dueDay = dueDay, priority = priority)
        return save(t)
    }

    override suspend fun setDone(id: String, done: Boolean) {
        val t = task(id) ?: return
        if (t.done == done) return
        val now = time.nowMillis()
        val clock = game.clock()
        if (done) {
            val all = dao.liveTasks().map { it.toModel() }
            val event = TaskRules.completionEvent(t, all, Ids.newId(now), now, clock)
            dao.upsertTask(
                t.copy(status = TaskStatus.DONE, completedAt = now, completedDay = clock.dayOf(now), gameEventId = event.id)
                    .toEntity(createdAt = t.createdAt, updatedAt = now),
            )
            game.record(event)
        } else {
            dao.upsertTask(
                t.copy(status = TaskStatus.TODO, completedAt = null, completedDay = null, gameEventId = null)
                    .toEntity(createdAt = t.createdAt, updatedAt = now),
            )
            t.gameEventId?.let { game.retract(it) }
        }
    }

    override suspend fun delete(id: String) {
        val all = dao.liveTasks().map { it.toModel() }
        val now = time.nowMillis()
        val ids = (listOf(id) + TaskRules.descendants(id, all).map { it.id }).toSet()
        dao.upsertTasks(dao.liveTasks().filter { it.id in ids }.map { it.copy(deletedAt = now, updatedAt = now) })
    }

    override suspend fun saveList(list: TaskList) {
        val now = time.nowMillis()
        val old = dao.list(list.id)
        dao.upsertList(TaskListEntity(list.id, list.name.trim(), list.color, list.sortOrder, old?.createdAt ?: now, now, old?.deletedAt))
    }

    override suspend fun deleteList(id: String) {
        if (id == INBOX_ID) return
        val now = time.nowMillis()
        ensureInbox()
        dao.upsertTasks(dao.liveTasks().filter { it.listId == id }.map { it.copy(listId = INBOX_ID, updatedAt = now) })
        dao.list(id)?.let { dao.upsertList(it.copy(deletedAt = now, updatedAt = now)) }
    }

    private suspend fun ensureInbox() {
        if (dao.list(INBOX_ID) == null) {
            val now = time.nowMillis()
            dao.upsertList(TaskListEntity(INBOX_ID, "Inbox", "secondary", -1, now, now))
        }
    }

    companion object {
        /** Fixed UUID so the default list is the same row on every device (sync). */
        const val INBOX_ID = "00000000-0000-7000-8000-000000000001"
    }
}

internal fun TaskEntity.toModel() = Task(
    id = id, listId = listId, parentId = parentId, title = title, description = description,
    dueDay = dueDay?.let(LocalDate::parse), dueMinutes = dueMinutes, priority = enumOr(priority, Priority.NORMAL),
    stat = enumOr(stat, Stat.DIS), stats = app.liferpg.core.data.habits.decodeStats(stats), tagIds = JsonLists.decode(tagIds), status = enumOr(status, TaskStatus.TODO),
    completedAt = completedAt, completedDay = completedDay?.let(LocalDate::parse), gameEventId = gameEventId,
    sortOrder = sortOrder, createdAt = createdAt,
)

internal fun Task.toEntity(createdAt: Long, updatedAt: Long) = TaskEntity(
    id = id, listId = listId, parentId = parentId, title = title.trim(), description = description.trim(),
    dueDay = dueDay?.toString(), dueMinutes = if (dueDay == null) null else dueMinutes, priority = priority.name,
    stat = allStats.first().name, stats = app.liferpg.core.data.habits.encodeStats(allStats), tagIds = JsonLists.encode(tagIds), status = status.name, completedAt = completedAt,
    completedDay = completedDay?.toString(), gameEventId = gameEventId, sortOrder = sortOrder,
    createdAt = createdAt, updatedAt = updatedAt,
)
