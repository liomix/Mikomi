package com.liomix.mikomi.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 已安装视频源的本地行：界面摘要与 [json] 规则正文存在同一张表里，
 * 规则原文只在数据层内部读取，不进入领域模型。
 *
 * 按 [kind] 区分两类源（存枚举名 `Plugin` / `Api`）：
 * - Plugin：`engineId` / `json` / `version` / `baseUrl` 与 `builtIn` / `edited` 都有意义，
 *   可安装、可编辑、可删除；
 * - Api：定义在代码里，这里只落启停与排序；`engineId` / `json` 为空串，`builtIn = true`、
 *   `edited = false` 恒成立，UI 不提供编辑/删除。
 *
 * @param kind 源类型（`Plugin` / `Api`），默认插件源，不从 `json` 是否为空推断
 * @param engineId 出流引擎标识，仅 Plugin 有效；规则未声明时为空串，走通用网页嗅探
 * @param version Plugin 为规则版本，内置升级据此判断覆盖；Api 恒为 1
 * @param baseUrl Plugin 为站点根地址；Api 为服务接口根
 * @param json 插件规则正文，仅 Plugin 有效；Api 为空串
 * @param position 列表顺序，越小越靠前；顺序本身就是优先级
 * @param builtIn 是否随包内置；Plugin 用户自装为 false，不会被内置升级逻辑动到
 * @param edited Plugin 内置源是否被用户改过，改过则升级保留用户版本；Api 恒为 false
 */
@Entity(tableName = "video_source")
data class VideoSourceEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(defaultValue = "Plugin")
    val kind: String = "Plugin",
    val name: String,
    val engineId: String = "",
    val version: Int = 1,
    val baseUrl: String = "",
    val json: String,
    val enabled: Boolean = true,
    val position: Int = 0,
    val builtIn: Boolean = false,
    val edited: Boolean = false,
)
