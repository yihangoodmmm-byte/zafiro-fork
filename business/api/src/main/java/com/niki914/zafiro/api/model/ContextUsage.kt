package com.niki914.zafiro.api.model

/**
 * 当前会话的上下文占用：分子「已占用」与分母「上下文窗口」。
 *
 * - [usedTokens]：当前待发送上下文的估算，不是历史累计用量；
 * - [windowTokens]：生效配置声明的窗口大小，是配置项，不是模型自报。
 *
 * 存在的理由：这一对值既是 Composer 上下文环的两个数，也是后续长对话自动压缩的
 * 触发依据（[progress]）。留在表现层，压缩就无处取数。
 */
data class ContextUsage(
    val usedTokens: Long,
    val windowTokens: Long,
    val replyTokens: Int? = null,
    val configId: String? = null,
    val windowSource: String? = null,
    val sessionTotals: SessionTokenTotals? = null,
    val compactionThresholdTokens: Long = 80_000L,
) {
    /**
     * 占用比率，恒在 `0f..1f`。
     *
     * 窗口非法（≤0）时返回 0f：Float 的 NaN 参与比较恒为 false，
     * `coerceIn` 拦不住 `0f / 0` 得到的 NaN，所以先判分母。
     */
    val progress: Float
        get() = if (windowTokens > 0L) {
            (usedTokens.toFloat() / windowTokens).coerceIn(0f, 1f)
        } else {
            0f
        }
}
