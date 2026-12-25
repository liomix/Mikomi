package com.liomix.mikomi.core.model.video

/**
 * 出流的最终结论。播放层只认它，不再去问源「要不要网页」。
 *
 * 分成两种是现实：能拿到直链就自己播（进度、倍速全归我们管），
 * 拿不到只能把页面交给 WebView 让站点播放器自己播；区别在于谁掌握控制权，所以类型上分开。
 */
sealed interface VideoStreamPlan {

    /** 这次决策走过的步骤，按执行顺序记录，用于排查「画面为什么出不来」 */
    val steps: List<PlanStep>

    /** 拿到了可直接播放的流 */
    data class Native(
        val stream: VideoStream,
        override val steps: List<PlanStep> = emptyList(),
    ) : VideoStreamPlan

    /**
     * 只能渲染播放页。
     *
     * @param pageUrl 要加载的播放页（这一集的地址，不是源首页）
     * @param userAgent 加载这一页要用的 UA（由仓库按规则解析好，页面层不参与）
     * @param reason 为什么落到网页渲染
     */
    data class Web(
        val pageUrl: String,
        val userAgent: String,
        val reason: String,
        override val steps: List<PlanStep> = emptyList(),
    ) : VideoStreamPlan
}

/**
 * 一次出流决策里的一步（脱敏：只留步骤名、结果、耗时和主机名，不含完整地址参数、Cookie 与头值）。
 */
data class PlanStep(
    val name: String,
    val result: PlanStepResult,
    val durationMs: Long,
    /** 涉及的主机名；没有发请求的步骤为空 */
    val host: String? = null,
)

enum class PlanStepResult {
    /** 这一步给出了可用结论 */
    Matched,

    /** 执行了但没有拿到结果，交给下一步 */
    Missed,

    /** 条件不成立，没有执行 */
    Skipped,

    /** 执行时出错（网络或解析），仍继续尝试后续步骤 */
    Failed,
}
