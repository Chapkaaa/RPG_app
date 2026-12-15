package app.liferpg.core.data

import app.liferpg.core.data.common.Ids
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.util.UUID

class IdsTest {
    @Test
    fun `generates version 7 RFC variant uuids`() {
        val u = UUID.fromString(Ids.newId())
        assertThat(u.version()).isEqualTo(7)
        assertThat(u.variant()).isEqualTo(2)
    }

    @Test
    fun `timestamp round-trips`() {
        val t = 1_763_400_000_123L
        assertThat(Ids.timestampOf(Ids.newId(t))).isEqualTo(t)
    }

    @Test
    fun `ids are time ordered as strings`() {
        val a = Ids.newId(1_000_000L)
        val b = Ids.newId(2_000_000L)
        assertThat(a < b).isTrue()
    }

    @Test
    fun `ids in the same millisecond keep creation order`() {
        val ids = List(2_000) { Ids.newId(5_000_000L) }
        assertThat(ids).isInStrictOrder()
    }

    @Test
    fun `ids are unique`() {
        val set = HashSet<String>()
        repeat(10_000) { set += Ids.newId(42L) }
        assertThat(set).hasSize(10_000)
    }
}
