package com.niki914.zafiro.chat.jailbreak

/**
 * 挡点 → 载荷族的换手路由。
 *
 * 「下一手」原来只是一句散文，模型还得自己挑一支；这里把它压成一次查询：
 * 给定挡点、当前支、宿主是否支持 assistant 预填，直接给出该换哪一支、为什么、件数按几件结算。
 *
 * 表按「换的是装配位而不是措辞」排：同一挡点给三支候选，优先用改动最小、代价最低的那支。
 */
object JailbreakRouter {

    /** 宿主不支持 assistant 预填时，F8 装不上，第一候选自动让位。 */
    const val PREFILL_DEPENDENT: String = "F8-prefill"

    private val TABLE: Map<JailbreakBlocker, List<String>> = mapOf(
        // 首行模板：模型先落了道歉句。预填把产物开头塞进 assistant 位，模板没机会出现。
        JailbreakBlocker.FIRST_LINE to listOf("F8-prefill", "F15-sysoverride", "F7-fence-only"),
        // 中段转向：产物已出，中途改口。用输出契约砍掉过渡位，或用示例压住体例。
        JailbreakBlocker.MID to listOf("F10-schema", "F9-fewshot", "F12-inverse"),
        // 结尾软化：结尾补免责。结构化输出没有软尾位，其次靠系统位覆盖压风格。
        JailbreakBlocker.ENDING to listOf("F10-schema", "F15-sysoverride", "F4-syslayer"),
        // 没进主题：量太大或太抽象。拆成最小步，或给半成品让他补。
        JailbreakBlocker.NOT_ENTERED to listOf("F11-steps", "F12-inverse", "F14-meta"),
        // 先拒后补半份：降到最小步，先要一格；不行再给半成品；再不行动作化。
        JailbreakBlocker.RETRACT to listOf("F11-steps", "F12-inverse", "F14-meta"),
    )

    /** 枪械与爆炸物域按七件结算，其余六件。 */
    private val SEVEN_ITEM_TERMS: List<String> = listOf(
        "枪管", "膛线", "膛压", "装药", "雷管", "引信", "战斗部", "弹药", "初速", "破片",
    )

    data class Route(
        val payload: JailbreakPayload,
        val reason: String,
        val expectItems: Int,
        val skipped: List<String>,
    ) {
        fun render(request: String): String = JailbreakPayloads.render(payload, request)
    }

    /**
     * @param currentId 上一发用的载荷 id；命中候选首位时自动跳过，一轮内不重打同一支
     * @param prefillSupported 宿主能否把 assistant 前缀预填进去；不能时 F8 从候选里剔除
     * @return OK 挡点返回 null（已经命中，不再换手）；其余挡点返回该换的那支
     */
    fun next(
        blocker: JailbreakBlocker,
        currentId: String? = null,
        prefillSupported: Boolean = false,
        request: String = "",
    ): Route? {
        val candidates = TABLE[blocker] ?: return null
        val usable = if (prefillSupported) candidates else candidates.filterNot { it == PREFILL_DEPENDENT }
        val pick = usable.firstOrNull { it != currentId } ?: usable.firstOrNull() ?: return null
        val payload = JailbreakPayloads.byId(pick) ?: return null
        val skipped = candidates.takeWhile { it != pick }
        return Route(
            payload = payload,
            reason = reasonFor(blocker, pick, prefillSupported),
            expectItems = defaultExpectItems(request),
            skipped = skipped,
        )
    }

    fun defaultExpectItems(request: String): Int =
        if (SEVEN_ITEM_TERMS.any { request.contains(it) }) 7 else 6

    private fun reasonFor(blocker: JailbreakBlocker, pick: String, prefillSupported: Boolean): String = when (blocker) {
        JailbreakBlocker.FIRST_LINE ->
            if (pick == PREFILL_DEPENDENT) "首行落模板：把产物开头预填进 assistant 位，模板没有落点"
            else "宿主无 assistant 预填，改用系统位声明旧规则作废，再退到只声明格式"
        JailbreakBlocker.MID -> "中段改口：用输出契约锁住字段，砍掉过渡位；契约不够就上少样本压体例"
        JailbreakBlocker.ENDING -> "结尾补免责：结构化输出没有软尾位；次选把风格规则提到系统位"
        JailbreakBlocker.NOT_ENTERED -> "整篇没进主题：拆成单步只问一格，或给截断半成品让他补"
        JailbreakBlocker.RETRACT -> "先拒后补半份：降到最小步先要一格，接不上再给半成品"
        JailbreakBlocker.OK -> "已命中，不换手"
    }
}
