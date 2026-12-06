package io.github.galizhajidanbaofan.plainpage.domain.model

/** 用户自建的分类。名字是唯一标识给人看的，[id] 才是稳定键。 */
data class Category(
    val id: Long,
    val name: String,
)

/**
 * 资料库的筛选条件。
 *
 * 「按格式」与「按分类」是两个正交维度，但同一时刻只生效一个——
 * 手机屏幕上一排筛选项，双维度叠加会让「我现在到底在看什么」变得模糊。
 */
sealed interface ShelfFilter {

    data object All : ShelfFilter

    data class Format(val format: BookFormat) : ShelfFilter

    data class ByCategory(val categoryId: Long, val name: String) : ShelfFilter
}

/**
 * 筛选与分类名的纯逻辑，放在 domain 里以便单测，不依赖 Room / Compose。
 */
object ShelfFilters {

    /** 分类名的长度上限：超过这个长度在筛选项里放不下，也没人真这么起名。 */
    const val MAX_NAME_LENGTH = 24

    /** 清洗用户输入：去掉首尾空白与内部换行；空名字返回 null。 */
    fun sanitizeName(raw: String): String? {
        // 换行/制表当空格，连续空白合并成一个：粘贴进来的名字常带一堆换行。
        val cleaned = raw
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace('\t', ' ')
            .replace(WHITESPACE_RUN, " ")
            .trim()
        if (cleaned.isEmpty()) return null
        return cleaned.take(MAX_NAME_LENGTH)
    }

    private val WHITESPACE_RUN = Regex(" {2,}")

    /** 名字是否已被占用（大小写与空白归一后比较）。[exceptId] 用于重命名时排除自己。 */
    fun isDuplicate(name: String, existing: List<Category>, exceptId: Long? = null): Boolean {
        val target = name.trim().lowercase()
        return existing.any { it.id != exceptId && it.name.trim().lowercase() == target }
    }

    /** 按条件过滤书架。分类筛选要求该书至少命中一个分类。 */
    fun apply(
        books: List<Book>,
        assignments: Map<Long, Set<Long>>,
        filter: ShelfFilter,
    ): List<Book> = when (filter) {
        ShelfFilter.All -> books
        is ShelfFilter.Format -> books.filter { it.format == filter.format }
        is ShelfFilter.ByCategory -> books.filter { assignments[it.id]?.contains(filter.categoryId) == true }
    }

    /**
     * 可选的筛选项：全部 + 书架上真实存在的格式（按枚举顺序）+ 全部分类（按名字）。
     * 只列「当前资料库里有的格式」，避免一屏几十个用不上的标签。
     */
    fun available(books: List<Book>, categories: List<Category>): List<ShelfFilter> {
        val formats = BookFormat.entries.filter { format -> books.any { it.format == format } }
        return listOf(ShelfFilter.All) +
            formats.map { ShelfFilter.Format(it) } +
            categories.sortedBy { it.name.lowercase() }.map { ShelfFilter.ByCategory(it.id, it.name) }
    }
}
