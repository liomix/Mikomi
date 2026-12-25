package com.liomix.mikomi.core.model.video

/**
 * 已安装的视频源摘要：界面与播放层只认这一份，规则原文留在数据层，不外泄。
 *
 * 两类源的字段语义不同，按 [kind] 区分，不靠字段是否为空去猜：
 *
 * | 字段 | [VideoSourceKind.Plugin] | [VideoSourceKind.Api] |
 * |---|---|---|
 * | [engineId] | 内置出流器标识；未声明时走通用网页嗅探 | 不用，固定为空串 |
 * | [version] | 规则版本，内置源升级时判断是否覆盖 | 适配器版本，恒为 1 |
 * | [baseUrl] | 站点根地址，拼相对链接用 | 服务接口根地址，展示与健康检查用（实际请求由 network 装配） |
 * | json（仅数据层） | 规则正文 | 不用，固定为空串 |
 * | builtIn / edited（入库） | 可随包内置、可安装、可编辑 | 恒为内置且不可编辑：UI 只给启停与排序 |
 *
 * @param id 源在本地的稳定标识（也是规则缓存与 API 注册表的键）；改名不影响它
 * @param name 展示名，Plugin 可由用户修改
 * @param kind 源类型：决定走哪套网关实现
 * @param engineId 出流引擎标识，仅 Plugin 有效
 * @param version 版本号
 * @param baseUrl 根地址，语义见上表
 * @param enabled 是否参与搜索与出流
 */
data class VideoSource(
    val id: String,
    val name: String,
    val kind: VideoSourceKind = VideoSourceKind.Plugin,
    val engineId: String = "",
    val version: Int = 1,
    val baseUrl: String = "",
    val enabled: Boolean = true,
)

enum class VideoSourceKind {
    /** 插件源：规则 JSON 驱动搜索/选集，出流走内置 resolver 或网页嗅探 */
    Plugin,

    /** API / 聚合服务源：代码内置适配器，直接调服务接口 */
    Api,
}
