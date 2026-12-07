package io.github.galizhajidanbaofan.plainpage.data.settings

import android.content.Context
import io.github.galizhajidanbaofan.plainpage.ui.AppearanceState
import io.github.galizhajidanbaofan.plainpage.ui.ReadingFont
import io.github.galizhajidanbaofan.plainpage.ui.ReadingMode
import io.github.galizhajidanbaofan.plainpage.ui.ShelfLayout
import io.github.galizhajidanbaofan.plainpage.ui.theme.ReadingTheme
import io.github.galizhajidanbaofan.plainpage.ui.theme.ReadingTypography
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Properties

/**
 * 外观设置的落盘。
 *
 * 为什么不用 DataStore：外观只有 9 个标量，一个 `Properties` 文件足够，
 * 还能省掉一个依赖与会话期的异步加载（首帧就要拿主题，不能先闪一下默认配色）。
 * 库表、进度这些真需要事务的东西照旧走 Room。
 *
 * 读写都放在 IO 线程；文件按「先写临时文件再原子改名」的方式替换，
 * 进程被杀在半路时不会留下半截文件。
 */
class AppearanceStore(context: Context) {

    private val dir: File = File(context.filesDir, "settings")
    private val file: File = File(dir, "appearance.properties")

    /** 同步读一次，只在组合首帧调用；文件不存在或损坏时回落到默认值。 */
    fun load(): AppearanceState {
        val props = Properties()
        val loaded = runCatching {
            if (!file.exists()) return AppearanceState()
            file.inputStream().use(props::load)
        }.isSuccess
        if (!loaded) return AppearanceState()
        return AppearanceState(
            theme = props.enumOf("theme", ReadingTheme.entries) ?: ReadingTheme.LIGHT,
            shelfLayout = props.enumOf("shelfLayout", ShelfLayout.entries) ?: ShelfLayout.LIST,
            readingMode = props.enumOf("readingMode", ReadingMode.entries) ?: ReadingMode.PAGED,
            font = props.enumOf("font", ReadingFont.entries) ?: ReadingFont.SYSTEM,
            // 越界值当作坏数据回落到默认档，而不是夹到「最大字号」——配置文件坏了不该把正文放大到 23sp。
            fontSizeIndex = props.indexIn("fontSizeIndex", ReadingTypography.fontSizes.size, 1),
            lineSpacingIndex = props.indexIn("lineSpacingIndex", ReadingTypography.lineFactors.size, 1),
            pageMarginIndex = props.indexIn("pageMarginIndex", ReadingTypography.pageMargins.size, 1),
            justify = props.booleanOf("justify") ?: true,
            glass = props.booleanOf("glass") ?: true,
        )
    }

    suspend fun save(state: AppearanceState) = withContext(Dispatchers.IO) {
        runCatching {
            if (!dir.exists() && !dir.mkdirs()) return@runCatching
            val props = Properties().apply {
                setProperty("theme", state.theme.name)
                setProperty("shelfLayout", state.shelfLayout.name)
                setProperty("readingMode", state.readingMode.name)
                setProperty("font", state.font.name)
                setProperty("fontSizeIndex", state.fontSizeIndex.toString())
                setProperty("lineSpacingIndex", state.lineSpacingIndex.toString())
                setProperty("pageMarginIndex", state.pageMarginIndex.toString())
                setProperty("justify", state.justify.toString())
                setProperty("glass", state.glass.toString())
            }
            val temp = File(dir, "appearance.properties.tmp")
            temp.outputStream().use { out -> props.store(out, null) }
            if (!temp.renameTo(file)) {
                file.delete()
                temp.renameTo(file)
            }
        }
    }

    private fun <T : Enum<T>> Properties.enumOf(key: String, values: List<T>): T? =
        getProperty(key)?.let { name -> values.firstOrNull { it.name == name } }

    private fun Properties.intOf(key: String): Int? = getProperty(key)?.toIntOrNull()

    /** 档位索引：缺失或越界都回落到 [fallback]，只有落在合法区间才采用。 */
    private fun Properties.indexIn(key: String, size: Int, fallback: Int): Int {
        val value = intOf(key) ?: return fallback
        return if (value in 0 until size) value else fallback
    }

    private fun Properties.booleanOf(key: String): Boolean? =
        getProperty(key)?.toBooleanStrictOrNull()
}
