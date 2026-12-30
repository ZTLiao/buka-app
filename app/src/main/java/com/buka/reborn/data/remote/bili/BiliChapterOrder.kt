package com.buka.reborn.data.remote.bili

/**
 * 还原移动站阅读脚本 `0k7t7iag.js` 中 `JIEQI_READER_RULES` 的正文规则。
 *
 * 去混淆后的脚本逻辑（以 `ReadParams.chapterid` 为种子）：
 *  1. seed = chapterId * 872 + 255；
 *  2. 取 #acontent 中全部非空 <p> 的下标，前 20 个固定不动；
 *  3. 若总数 > 20，对第 21 个及以后的下标做 Fisher-Yates 洗牌：
 *       seed = (seed * 9302 + 49397) % 233280
 *       j    = floor(seed / 233280 * (k + 1))
 *       swap(tail[k], tail[j])
 *  4. 把原第 i 个段落放进 order[i] 指向的位置，重建 DOM；
 *  5. 给每段打上 data-k<hash(seed, i)> 属性；若段落总数 >= 20，
 *     再克隆 20 段并插入随机位置，用 `position:absolute;transform:scale(0)` 隐藏。
 *
 * 服务端 HTML 是洗牌后的次序，这里按逆置换还原阅读顺序；
 * 克隆干扰段落带 data-k<hash(seed, i + n)> 属性，由解析器剔除。
 */
internal object BiliChapterOrder {
    private const val KEEP_HEAD = 20
    private const val MOD = 233280L
    private const val CLONE_COUNT = 20

    fun seedFor(chapterId: String): Long? =
        chapterId.toLongOrNull()?.let { it * 872L + 255L }

    /** 还原服务端洗牌后的段落顺序，返回与浏览器显示一致的顺序 */
    fun restore(paragraphs: List<String>, chapterId: String): List<String> {
        val seed0 = seedFor(chapterId) ?: return paragraphs
        val n = paragraphs.size
        if (n <= KEEP_HEAD) return paragraphs

        var seed = seed0
        val tail = (KEEP_HEAD until n).toMutableList()
        for (k in tail.lastIndex downTo 1) {
            seed = (seed * 9302L + 49397L) % MOD
            val j = (seed.toDouble() / MOD * (k + 1)).toInt().coerceIn(0, k)
            val tmp = tail[k]
            tail[k] = tail[j]
            tail[j] = tmp
        }
        val order = (0 until KEEP_HEAD).toList() + tail
        val out = MutableList(n) { "" }
        for (i in 0 until n) out[order[i]] = paragraphs[i]
        return out
    }

    /**
     * 脚本中的 32 位属性哈希：((seed ^ (i + 193)) * 2654435761) 混淆后取无符号 32 位。
     * 注意 JS 用 IEEE754 double 做乘法，超过 2^53 会丢失低位，这里必须用 Double 复现。
     */
    fun dataKey(seed: Long, index: Int): String {
        val mixed = (seed.toInt() xor (index + 193)).toDouble() * 2654435761.0
        val h = mixed.toLong().toInt()
        val unsigned = (h xor (h ushr 16)).toLong() and 0xFFFFFFFFL
        return "k$unsigned"
    }

    /**
     * 隐藏克隆干扰段落的 data-k 属性集合。
     * [domParagraphCount] 为已执行脚本 DOM 中的 <p> 总数（含 20 个隐藏克隆），
     * 脚本克隆时使用 hash(seed, i + n)，其中 n 是原始非空段落数。
     */
    fun hiddenCloneKeys(chapterId: String, domParagraphCount: Int): Set<String> {
        val seed = seedFor(chapterId) ?: return emptySet()
        val n = domParagraphCount - CLONE_COUNT
        if (n < CLONE_COUNT) return emptySet()
        return (0 until CLONE_COUNT).mapTo(HashSet()) { i ->
            dataKey(seed, i + n)
        }
    }
}
