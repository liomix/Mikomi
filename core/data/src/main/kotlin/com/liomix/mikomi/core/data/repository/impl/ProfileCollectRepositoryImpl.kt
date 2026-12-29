package com.liomix.mikomi.core.data.repository.impl

import com.liomix.mikomi.core.data.repository.ProfileCollectRepository
import com.liomix.mikomi.core.data.source.local.MikomiLocalSource
import com.liomix.mikomi.core.model.Anime
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/** 收藏仓库实现：Room 本地表直读直写，顺序由 DAO 查询保证（最近收藏在前） */
class ProfileCollectRepositoryImpl @Inject constructor(
    private val localSource: MikomiLocalSource,
) : ProfileCollectRepository {

    override val collections: Flow<List<Anime>> =
        localSource.observeCollected()

    override suspend fun setCollected(anime: Anime, collected: Boolean) {
        localSource.setCollected(anime, collected)
    }

    override suspend fun remove(animeIds: Collection<String>) {
        localSource.removeCollected(animeIds)
    }
}
