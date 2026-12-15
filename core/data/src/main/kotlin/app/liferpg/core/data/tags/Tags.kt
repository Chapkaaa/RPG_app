package app.liferpg.core.data.tags

import app.liferpg.core.data.common.Ids
import app.liferpg.core.data.common.TimeProvider
import app.liferpg.core.data.db.TagDao
import app.liferpg.core.data.db.TagEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Shared coloured tags for habits and tasks (spec §6, §7). [color] is a TagColor key. */
data class Tag(val id: String, val name: String, val color: String)

/** Token-backed colours a tag may use; the UI maps keys to design tokens. */
enum class TagColor(val key: String) { PRIMARY("primary"), SECONDARY("secondary"), ACCENT("accent"), GOLD("gold"), SUCCESS("success"), VIOLET("violet"), WARNING("warning"), DANGER("danger") }

interface TagsRepository {
    val tags: Flow<List<Tag>>
    suspend fun create(name: String, color: String): Tag
    suspend fun update(tag: Tag)
    suspend fun delete(id: String)
}

@Singleton
class TagsRepositoryImpl @Inject constructor(private val dao: TagDao, private val time: TimeProvider) : TagsRepository {
    override val tags: Flow<List<Tag>> = dao.observeAll().map { rows -> rows.map { Tag(it.id, it.name, it.color) } }

    override suspend fun create(name: String, color: String): Tag {
        val now = time.nowMillis()
        val t = TagEntity(Ids.newId(now), name.trim(), color, now, now)
        dao.upsert(t)
        return Tag(t.id, t.name, t.color)
    }

    override suspend fun update(tag: Tag) {
        val now = time.nowMillis()
        val old = dao.allIncludingDeleted().firstOrNull { it.id == tag.id } ?: return
        dao.upsert(old.copy(name = tag.name.trim(), color = tag.color, updatedAt = now))
    }

    override suspend fun delete(id: String) {
        val now = time.nowMillis()
        val old = dao.allIncludingDeleted().firstOrNull { it.id == id } ?: return
        dao.upsert(old.copy(deletedAt = now, updatedAt = now))
    }
}
