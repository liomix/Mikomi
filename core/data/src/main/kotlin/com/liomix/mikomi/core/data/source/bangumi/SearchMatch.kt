package com.liomix.mikomi.core.data.source.bangumi

/**
 * 搜索关键词与标题的匹配规则（只用来过滤命中，不负责排序）。
 *
 * 1. 归一化：两边都只保留字母 / 数字 / 文字（汉字、假名、拉丁字母等）并统一小写；
 *    空格、中点「・」、标点、引号这些装饰不参与比较（`Re:ゼロ` 与 `re:zero` 等价）。
 * 2. 命中条件二选一：
 *    - 归一化后的关键词是标题的子串（中文 / 英文的常规命中走这里）；
 *    - 或关键词字符按顺序出现在标题里（有序子序列），兜住省略虚词的输入，
 *      如「进击巨人」命中「进击的巨人」；为避免一两个字乱配，子序列要求关键词至少 2 个有效字符。
 *
 * 标题侧可以传多个候选（展示标题、原名）：任一命中即算命中 ——
 * 中文输入命中中文名、日文输入命中原名，都不会被误滤掉。
 */
internal object SearchMatch {

    /** [keyword] 是否命中 [titles] 中任意一个标题 */
    fun matches(keyword: String, vararg titles: String?): Boolean {
        val needle = normalize(keyword)
        if (needle.isEmpty()) return true
        return titles.any { raw ->
            val title = normalize(raw)
            title.isNotEmpty() &&
                (title.contains(needle) || (needle.length >= 2 && isSubsequence(needle, title)))
        }
    }

    /**
     * [keyword] 是否作为**相邻**片段出现在 [titles] 任意一个标题里。
     *
     * 输入建议按这个口径：搜「锯人」只列标题里真有相邻「锯人」的条目，
     * 不让隔字乱配的候选项混进来。
     */
    fun contains(keyword: String, vararg titles: String?): Boolean {
        val needle = normalize(keyword)
        if (needle.isEmpty()) return true
        return titles.any { raw -> normalize(raw).contains(needle) }
    }

    /** 只留字母 / 数字 / 文字并转小写：装饰字符不影响对位 */
    private fun normalize(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        return buildString(raw.length) {
            for (ch in raw) {
                if (ch.isLetterOrDigit()) append(ch.lowercaseChar())
            }
        }
    }

    private fun isSubsequence(needle: String, title: String): Boolean {
        var matched = 0
        for (ch in title) {
            if (matched < needle.length && ch == needle[matched]) {
                matched++
                if (matched == needle.length) return true
            }
        }
        return false
    }
}
