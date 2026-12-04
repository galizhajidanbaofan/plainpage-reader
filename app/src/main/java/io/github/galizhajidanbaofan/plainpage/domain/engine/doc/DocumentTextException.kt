package io.github.galizhajidanbaofan.plainpage.domain.engine.doc

/** DOCX / Markdown / HTML / ODT / RTF 抽取阶段的失败原因，由 [DocumentTextEngine] 翻译成 [io.github.galizhajidanbaofan.plainpage.domain.engine.ReaderException]。 */
internal class DocumentTextException(
    val kind: Kind,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {

    enum class Kind {
        /** 文件损坏 / 不是它声称的格式。 */
        CORRUPTED,

        /** 文件里没有可读文字（空文档、纯图文档）。 */
        EMPTY,

        /** 超过 [DocumentLimits] 的限制。 */
        TOO_LARGE,
    }
}
