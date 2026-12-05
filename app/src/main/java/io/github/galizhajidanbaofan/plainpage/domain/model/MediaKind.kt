package io.github.galizhajidanbaofan.plainpage.domain.model

/**
 * 媒体条目的种类。
 *
 * 这里只区分「要不要画面」：音频用整页信息卡 + 进度条，视频要一块 Surface 放画面。
 * 具体编码/容器由 Media3 在播放时判定，模型层不参与。
 */
enum class MediaKind {
    AUDIO,
    VIDEO,
}
