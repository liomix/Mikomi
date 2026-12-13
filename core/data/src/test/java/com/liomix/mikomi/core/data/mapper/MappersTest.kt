package com.liomix.mikomi.core.data.mapper

import com.liomix.mikomi.core.database.entity.AnimeEntity
import com.liomix.mikomi.core.model.AnimeStatus
import com.liomix.mikomi.core.network.model.AnimeDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 映射层是唯一会静默出错的地方（字段改名、枚举漂移），
 * 因此这里优先覆盖它——纯函数、零依赖、毫秒级。
 */
class MappersTest {

    @Test
    fun `entity status text maps to domain enum`() {
        assertEquals(AnimeStatus.Airing, entity(status = "airing").toModel().status)
        assertEquals(AnimeStatus.Finished, entity(status = "finished").toModel().status)
        assertEquals(AnimeStatus.Upcoming, entity(status = "upcoming").toModel().status)
        assertEquals(AnimeStatus.Unknown, entity(status = "whatever").toModel().status)
    }

    @Test
    fun `dto normalises server status values`() {
        val dto = AnimeDto(id = "1", title = "葬送的芙莉莲", status = "COMPLETED")
        assertEquals("finished", dto.toEntity().status)
    }

    @Test
    fun `dto to entity keeps trending flag`() {
        val entity = AnimeDto(id = "2", title = "夏目友人帐").toEntity(isTrending = true)
        assertTrue(entity.isTrending)
    }

    private fun entity(status: String) = AnimeEntity(
        id = "id",
        title = "title",
        status = status,
    )
}
