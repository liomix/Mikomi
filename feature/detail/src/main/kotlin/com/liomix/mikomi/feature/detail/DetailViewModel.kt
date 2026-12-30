package com.liomix.mikomi.feature.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.liomix.mikomi.core.common.DataResult
import com.liomix.mikomi.core.componentpro.PlaybackPickerState
import com.liomix.mikomi.core.componentpro.withProbes
import com.liomix.mikomi.core.data.repository.AnimeCommentRepository
import com.liomix.mikomi.core.data.repository.ProfileCollectRepository
import com.liomix.mikomi.core.data.repository.DetailCreditsRepository
import com.liomix.mikomi.core.data.repository.DetailOverviewRepository
import com.liomix.mikomi.core.data.repository.VideoSourceRepository
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.AnimeCredit
import com.liomix.mikomi.core.model.CoverCrop
import com.liomix.mikomi.core.model.CreditKind
import com.liomix.mikomi.core.model.video.SourceProbe
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 详情页状态持有者：基础数据（[DetailOverviewRepository]：首播/排名/评分、简介/标签）
 * 与角色/主创（[DetailCreditsRepository]）；收藏写入走 [ProfileCollectRepository]。
 *
 * 本地缓存是页面唯一数据源：订阅仓库的观察流立刻显示已有内容；
 * 基础数据进页刷新一次；角色 & 主创在首次进入对应标签时懒加载，避免打开详情就多发两个请求。
 * 刷新失败时没有缓存才进入错误态，有旧缓存则继续展示旧值，不因一次刷新失败清空页面。
 */
@HiltViewModel
class DetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val detailOverviewRepository: DetailOverviewRepository,
    private val detailCreditsRepository: DetailCreditsRepository,
    private val aniCommentRepository: AnimeCommentRepository,
    private val videoSourceRepository: VideoSourceRepository,
    private val profileCollectRepository: ProfileCollectRepository,
) : ViewModel() {

    private val route: DetailRoute = savedStateHandle.toRoute<DetailRoute>()
    private val animeId: String = route.animeId

    /** 从入口卡片带来的入场素材：详情数据回来前先撑住头部，封面就是共享元素转入的那一张 */
    private val previewAnime: Anime? = route.preview?.toAnime()
    /** 入口条目的共享元素转场归属：只有入口给了才和入口端配对，直接进详情（无预览）为 null */
    private val sharedElementKey: String? = route.preview?.sharedElementKey
    /** 入场封面的取景中心：跟着入口声明的图片尺寸走，无预览时居中 */
    private val coverCrop = route.preview?.coverCrop ?: CoverCrop.Center

    private val isLoading = MutableStateFlow(true)
    private val errorMessage = MutableStateFlow<String?>(null)
    private var refreshJob: Job? = null

    /** 角色 & 主创的加载进度：首次进入「角色&主创」标签才从 [CreditsLoad.Idle] 出发 */
    private val creditsLoad = MutableStateFlow<CreditsLoad>(CreditsLoad.Idle)
    private var creditsJob: Job? = null

    /** 主创详情抽屉：当前点开的是哪张卡片（重试时需要重新带上它）以及并发请求 */
    private val creditDrawer = MutableStateFlow(CreditDrawerUiState())
    private var creditTarget: CreditTarget? = null
    private var creditDetailJob: Job? = null
    private var creditCommentsJob: Job? = null

    /** 评论标签页：首次进入标签才加载首屏，之后按页追加；翻页游标只在 ViewModel 内部用 */
    private val commentsState = MutableStateFlow<DetailCommentsUiState>(DetailCommentsUiState.Idle)
    private var commentsJob: Job? = null
    private var commentsNextOffset = 0

    /** 播放选择抽屉：点播放才探源；探源失败只在抽屉里呈现，不影响详情其他内容 */
    private val playbackPicker = MutableStateFlow(PlaybackPickerState())
    private var probeJob: Job? = null

    /** 角色列表 / 抽屉 / 评论三路先合一，再与摘要等合成：combine 最多直接接五路 */
    private val tabsUi = combine(creditsLoad, creditDrawer, commentsState, playbackPicker) {
            load, drawer, comments, picker ->
        TabsUi(load, drawer, comments, picker)
    }

    val uiState: StateFlow<DetailUiState> = combine(
        detailOverviewRepository.observeAnime(animeId),
        detailCreditsRepository.observeCredits(animeId),
        tabsUi,
        isLoading,
        errorMessage,
    ) { anime, credits, tabsUi, loading, error ->
        val creditLoad = tabsUi.load
        // 进入时带的预览图优先保留：轮播 / 热搜点进来的图与库里的封面不是同一张 URL，
        // 若数据回来就换图，头部背景会先退回纯黑再等新图载入 —— 保留入场那张图，视觉连续也不闪黑
        val shown = when {
            anime == null -> previewAnime
            previewAnime == null -> anime
            else -> anime.preferPreviewMaterial(previewAnime)
        }
        val creditsError = (creditLoad as? CreditsLoad.Failed)?.message?.takeIf { credits.isEmpty }
        DetailUiState(
            anime = shown,
            // 有缓存或入场已知信息时 isLoading 恒为 false：刷新失败也不遮住已经可读的头部
            isLoading = shown == null && loading,
            isFactsLoading = anime == null && loading,
            coverShape = route.coverShape,
            sharedElementKey = sharedElementKey,
            coverCrop = coverCrop,
            credits = credits,
            // 空内容且还没成功加载过才显示骨架；失败后交给错误态，有缓存直接展示旧值
            isCreditsLoading = credits.isEmpty &&
                creditsError == null &&
                creditLoad != CreditsLoad.Loaded,
            creditsError = creditsError,
            creditDrawer = tabsUi.drawer,
            comments = tabsUi.comments,
            playbackPicker = tabsUi.playbackPicker,
            // 只认「没有本地缓存」的失败：预览数据撑住头部时也要把失败原因交给概览区展示重试
            errorMessage = if (anime == null) error else null,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DetailUiState(
            anime = previewAnime,
            isLoading = previewAnime == null,
            isFactsLoading = previewAnime != null,
            coverShape = route.coverShape,
            sharedElementKey = sharedElementKey,
            coverCrop = coverCrop,
        ),
    )

    init {
        refresh()
    }

    /**
     * 进入「角色&主创」标签时触发首次加载；已经请求过（成功或失败）就不再自动重拉，
     * 失败重试由用户点重试按钮触发，避免来回切标签反复打接口。
     */
    fun loadCredits() {
        if (creditsLoad.value != CreditsLoad.Idle) return
        refreshCredits()
    }

    /** 角色 & 主创加载失败后的重试入口 */
    fun retryCredits() {
        if (creditsLoad.value is CreditsLoad.Loading) return
        refreshCredits()
    }

    private fun refreshCredits() {
        if (creditsJob?.isActive == true) return
        creditsJob = viewModelScope.launch {
            creditsLoad.value = CreditsLoad.Loading
            creditsLoad.value = when (val result = detailCreditsRepository.refreshCredits(animeId)) {
                is DataResult.Success -> CreditsLoad.Loaded
                is DataResult.Failure -> CreditsLoad.Failed(result.error.message ?: "加载失败")
            }
        }
    }

    /**
     * 进入「评论」标签时触发首屏加载；已经请求过（成功或失败）就不再自动重拉，
     * 失败重试由用户点重试按钮触发，原理同主创标签。
     */
    fun loadComments() {
        if (commentsState.value != DetailCommentsUiState.Idle) return
        fetchCommentsPage(offset = 0)
    }

    /** 评论区首屏加载失败后的重试 */
    fun retryComments() {
        fetchCommentsPage(offset = 0)
    }

    /** 滚到评论区底部时追加下一页；已在追加或没有更多时忽略 */
    fun loadMoreComments() {
        val current = commentsState.value as? DetailCommentsUiState.Loaded ?: return
        if (!current.hasMore || current.appending) return
        fetchCommentsPage(offset = commentsNextOffset)
    }

    /**
     * 拉一页番剧评论：
     * - 首屏：整块进 Loading，成功覆盖列表；
     * - 追加：已加载页先标 appending（底部显示骨架），成功把新页接在后面；
     * - 追加失败只标 appendFailed，保留已加载内容并让底部重试，不把整页拖成错误态。
     */
    private fun fetchCommentsPage(offset: Int) {
        val current = commentsState.value
        commentsState.value = if (offset > 0 && current is DetailCommentsUiState.Loaded) {
            current.copy(appending = true, appendFailed = false)
        } else {
            DetailCommentsUiState.Loading
        }
        commentsJob?.cancel()
        commentsJob = viewModelScope.launch {
            when (val result = aniCommentRepository.getComments(animeId, offset)) {
                is DataResult.Success -> {
                    val page = result.value
                    val existing = (commentsState.value as? DetailCommentsUiState.Loaded)
                        ?.comments
                        .orEmpty()
                    commentsNextOffset = page.nextOffset
                    commentsState.value = DetailCommentsUiState.Loaded(
                        comments = if (offset == 0) page.comments else existing + page.comments,
                        hasMore = !page.endReached,
                    )
                }

                is DataResult.Failure -> {
                    val loaded = commentsState.value as? DetailCommentsUiState.Loaded
                    commentsState.value = if (offset == 0 || loaded == null) {
                        DetailCommentsUiState.Error(result.error.message ?: "加载失败")
                    } else {
                        loaded.copy(appending = false, appendFailed = true)
                    }
                }
            }
        }
    }

    /**
     * 点击角色 / 主创卡片：打开详情抽屉，并并行拉人物资料与吐槽。
     *
     * 先写入已知卡片信息并同时把两块置为 Loading，抽屉展开的第一帧就有头像与名字，
     * 不会出现「先白一下再加载」；上一个抽屉的未完成请求立即取消。
     */
    fun openCreditDetail(credit: AnimeCredit, kind: CreditKind) {
        creditDetailJob?.cancel()
        creditCommentsJob?.cancel()
        creditTarget = CreditTarget(credit, kind)
        creditDrawer.value = CreditDrawerUiState(
            visible = true,
            credit = credit,
            detail = CreditDetailUiState.Loading,
            comments = CreditCommentsUiState.Loading,
        )
        loadCreditDetail()
        loadCreditComments()
    }

    /** 收起主创详情抽屉：取消未完成请求，保留数据供退场动画继续绘制 */
    fun dismissCreditDetail() {
        creditDetailJob?.cancel()
        creditCommentsJob?.cancel()
        creditTarget = null
        creditDrawer.update { it.copy(visible = false) }
    }

    /** 抽屉里人物资料加载失败后的重试 */
    fun retryCreditDetail() {
        loadCreditDetail()
    }

    /** 抽屉里吐槽加载失败后的重试 */
    fun retryCreditComments() {
        loadCreditComments()
    }

    private fun loadCreditDetail() {
        val target = creditTarget ?: return
        creditDetailJob?.cancel()
        creditDrawer.update { it.copy(detail = CreditDetailUiState.Loading) }
        creditDetailJob = viewModelScope.launch {
            val state = when (
                val result = detailCreditsRepository.getCreditDetail(target.credit.id, target.kind)
            ) {
                is DataResult.Success -> CreditDetailUiState.Loaded(result.value)
                is DataResult.Failure -> CreditDetailUiState.Error(result.error.message)
            }
            updateDrawerIfCurrent(target) { it.copy(detail = state) }
        }
    }

    private fun loadCreditComments() {
        val target = creditTarget ?: return
        creditCommentsJob?.cancel()
        creditDrawer.update { it.copy(comments = CreditCommentsUiState.Loading) }
        creditCommentsJob = viewModelScope.launch {
            val state = when (
                val result = detailCreditsRepository.getCreditComments(target.credit.id, target.kind)
            ) {
                is DataResult.Success -> CreditCommentsUiState.Loaded(result.value)
                is DataResult.Failure -> CreditCommentsUiState.Error(result.error.message)
            }
            updateDrawerIfCurrent(target) { it.copy(comments = state) }
        }
    }

    /** 只认当前点开的那张卡片：关闭或换了一张后，迟到的结果不许再写回抽屉 */
    private fun updateDrawerIfCurrent(
        target: CreditTarget,
        update: (CreditDrawerUiState) -> CreditDrawerUiState,
    ) {
        if (creditTarget == target) creditDrawer.update(update)
    }

    /** 点播放：打开选择抽屉并探测全部启用源（结果有会话缓存，切回来不重复打网络） */
    fun openPlaybackPicker() {
        val anime = uiState.value.anime ?: return
        if (playbackPicker.value.visible) return
        playbackPicker.update { it.copy(visible = true, errorMessage = null) }
        probeSources(anime.keyword(), forceRefresh = false)
    }

    fun dismissPlaybackPicker() {
        probeJob?.cancel()
        playbackPicker.update { it.copy(visible = false, isLoading = false) }
    }

    fun selectPlaybackSource(sourceId: String) {
        playbackPicker.update { current ->
            val source = current.probes
                .filterIsInstance<SourceProbe.Ready>()
                .firstOrNull { it.sourceId == sourceId } ?: return@update current
            current.copy(
                selectedSourceId = sourceId,
                selectedLineName = source.lines.firstOrNull()?.name,
            )
        }
    }

    fun selectPlaybackLine(sourceId: String, lineName: String) {
        playbackPicker.update { current ->
            val source = current.probes
                .filterIsInstance<SourceProbe.Ready>()
                .firstOrNull { it.sourceId == sourceId } ?: return@update current
            if (source.lines.none { it.name == lineName }) return@update current
            current.copy(selectedSourceId = sourceId, selectedLineName = lineName)
        }
    }

    /**
     * 播放选择抽屉的刷新动作（挂起）：等这次探测真正结束才返回，
     * 刷新组件据此停转圈并进入冷却；与打开抽屉的首次探测共用 [probeSources]。
     */
    suspend fun refreshPlaybackPicker() {
        val anime = uiState.value.anime ?: return
        probeSources(anime.keyword(), forceRefresh = true)
        probeJob?.join()
    }

    private fun probeSources(keyword: String, forceRefresh: Boolean) {
        if (keyword.isBlank()) return
        if (probeJob?.isActive == true) return
        playbackPicker.update { it.copy(isLoading = true, errorMessage = null) }
        probeJob = viewModelScope.launch {
            try {
                // 渐进式：每测完一个源就更新一次，先回来的源先可点；全部测完才收起加载态
                videoSourceRepository.probeProgress(keyword, forceRefresh).collect { probes ->
                    playbackPicker.update { current -> current.withProbes(probes, loading = true) }
                }
                playbackPicker.update { it.copy(isLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                playbackPicker.update {
                    it.copy(isLoading = false, errorMessage = e.message ?: "探测失败")
                }
            }
        }
    }

    /** 收藏 / 取消收藏：只写本地标记与收藏时间，界面通过基础数据流收到新值 */
    fun setCollected(anime: Anime, collected: Boolean) {
        viewModelScope.launch {
            profileCollectRepository.setCollected(anime, collected)
        }
    }

    /**
     * 拉取最新基础数据：同一时刻只跑一趟；不清空旧缓存，失败错误仅在无缓存时呈现。
     * 成功时保持等待 Room 观察流送回新值，不在返回结果与数据库回写之间闪一帧空内容。
     */
    fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            isLoading.value = true
            errorMessage.value = null
            when (val result = detailOverviewRepository.refreshAnime(animeId)) {
                is DataResult.Success -> isLoading.value = false
                is DataResult.Failure -> {
                    isLoading.value = false
                    errorMessage.value = result.error.message ?: "加载失败"
                }
            }
        }
    }
}

/** 角色 & 主创的加载进度；只在 ViewModel 内部流转，对外折算成 [DetailUiState] 的三项 */
private sealed interface CreditsLoad {
    data object Idle : CreditsLoad

    data object Loading : CreditsLoad

    data object Loaded : CreditsLoad

    data class Failed(val message: String) : CreditsLoad
}

/** 一次打开抽屉的目标：被点击的主创条目 + 类别（角色 / 制作人员决定走哪个接口） */
private data class CreditTarget(
    val credit: AnimeCredit,
    val kind: CreditKind,
)

/** 角色列表进度 / 抽屉 / 评论区 / 播放选择抽屉合并后的中间状态，用于少接 combine 的路数 */
private data class TabsUi(
    val load: CreditsLoad,
    val drawer: CreditDrawerUiState,
    val comments: DetailCommentsUiState,
    val playbackPicker: PlaybackPickerState,
)

/** 探源用番名：优先展示名，空时回退原名 */
private fun Anime.keyword(): String = title.ifBlank { originalTitle.orEmpty() }

/**
 * 保留入场素材的标题与图片：共享标题 / 共享封面落地就是用户点进来的那一份（轮播 / 热搜的运营标题与配图），
 * 数据回来后不换字也不换图，标题不会落地又变成另一行（Bangumi 标题）；其余事实字段用最新数据。
 * [Anime.coverUrl] / [Anime.bannerUrl] 沿用入口那张图（首页卡片两者本就相同，轮播 / 热搜避免换图导致头部黑闪）。
 */
private fun Anime.preferPreviewMaterial(preview: Anime): Anime = copy(
    title = preview.title.ifBlank { title },
    coverUrl = preview.coverUrl ?: preview.bannerUrl ?: coverUrl,
    bannerUrl = preview.bannerUrl ?: bannerUrl,
)
