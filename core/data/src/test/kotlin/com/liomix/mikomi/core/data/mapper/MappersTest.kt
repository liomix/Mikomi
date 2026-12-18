package com.liomix.mikomi.core.data.mapper

import com.liomix.mikomi.core.database.entity.AnimeEntity
import com.liomix.mikomi.core.model.AnimeStatus
import org.junit.Assert.assertEquals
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

    private fun entity(status: String) = AnimeEntity(
        id = "id",
        title = "title",
        status = status,
    )
}
