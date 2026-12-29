package com.liomix.mikomi.core.data.source.local.mapper

import com.liomix.mikomi.core.database.entity.AnimeCreditsEntity
import com.liomix.mikomi.core.model.AnimeCredit
import com.liomix.mikomi.core.model.AnimeCredits
import com.liomix.mikomi.core.model.CreditKind

/** 主创缓存行 → 领域模型；查询已按类别与类别内顺序排好，这里只按类别分组 */
fun AnimeCreditsEntity.toAnimeCredit(): AnimeCredit = AnimeCredit(
    id = id,
    name = name,
    subtitle = subtitle,
    role = role,
    avatarUrl = avatarUrl,
)

/** 某部番剧的全部缓存行 → 角色 / 主创两段 */
fun List<AnimeCreditsEntity>.toAnimeCredits(): AnimeCredits {
    val characters = ArrayList<AnimeCredit>()
    val staff = ArrayList<AnimeCredit>()
    forEach { entity ->
        val credit = entity.toAnimeCredit()
        when (entity.kind) {
            CreditKind.Character.name -> characters += credit
            CreditKind.Staff.name -> staff += credit
        }
    }
    return AnimeCredits(characters = characters, staff = staff)
}

/** 领域模型 → 主创缓存行；[position] 是该类别内的展示顺序 */
fun AnimeCredit.toAnimeCreditsEntity(
    animeId: String,
    kind: CreditKind,
    position: Int,
): AnimeCreditsEntity = AnimeCreditsEntity(
    animeId = animeId,
    kind = kind.name,
    id = id,
    name = name,
    subtitle = subtitle,
    role = role,
    avatarUrl = avatarUrl,
    position = position,
)
