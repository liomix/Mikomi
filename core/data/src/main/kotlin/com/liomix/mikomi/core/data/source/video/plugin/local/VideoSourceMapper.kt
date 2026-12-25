package com.liomix.mikomi.core.data.source.video.plugin.local

import com.liomix.mikomi.core.database.entity.VideoSourceEntity
import com.liomix.mikomi.core.model.video.VideoSource
import com.liomix.mikomi.core.model.video.VideoSourceKind

/** 数据库行 → 领域摘要；规则 json 不进入领域模型 */
internal fun VideoSourceEntity.toVideoSource(): VideoSource = VideoSource(
    id = id,
    name = name,
    kind = VideoSourceKind.entries.firstOrNull { it.name.equals(kind, ignoreCase = true) }
        ?: VideoSourceKind.Plugin,
    engineId = engineId,
    version = version,
    baseUrl = baseUrl,
    enabled = enabled,
)

/** 领域类型 → 入库的枚举名（实体列存 `Plugin` / `Api`） */
internal fun VideoSourceKind.toStorageName(): String = name

/** 快照里的一条源原文：摘要 + 规则 json（仅数据层内部流转） */
class StoredSource(
    val source: VideoSource,
    val json: String,
)
