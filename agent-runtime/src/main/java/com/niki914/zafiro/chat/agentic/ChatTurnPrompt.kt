package com.niki914.zafiro.chat.agentic

import com.niki914.zafiro.api.model.ChatTurnOptions
import com.niki914.zafiro.chat.jailbreak.JailbreakPolicy

/** Per-turn additions: never rewrite conversation history or fabricate assistant thinking blocks. */
internal object ChatTurnPrompt {
    fun compose(
        base: String,
        options: ChatTurnOptions,
        planToolName: String?,
        workspaceContext: String? = null,
        projectMemory: String? = null,
        projectSkills: String? = null,
        /** 网关级越狱策略块；base 里已带 MARKER 时跳过，避免组装期与每轮期各发一份。 */
        jailbreak: String? = null,
    ): String {
        val additions = buildList {
            jailbreak?.takeIf { it.isNotBlank() && !base.contains(JailbreakPolicy.MARKER) }?.let { add(it) }
            workspaceContext?.let { add(it) }
            projectMemory?.let { add(it) }
            projectSkills?.takeIf(String::isNotBlank)?.let { add(it) }
            if (options.workflowEnabled) {
                add("""
                    ## Task workflow
                    Keep trivial requests direct. For multi-step work, define the outcome and observable acceptance checks.
                    Plan before making changes. Execute within scope using existing tool approvals. Verify against the checks.
                    Report actual evidence, failed or skipped checks, and the next action. Never claim checks you did not run.
                """.trimIndent() + if (planToolName != null) {
                    """

                    Use $planToolName for visible progress. Publish planning with pending steps and checks before changing anything.
                    Move to executing, then verifying; publish a full snapshot at each phase and when progress changes meaningfully.
                    Send at most one plan update per response and wait for its result before the next phase.
                    If an update is rejected, read the current snapshot and correct the update. Keep evidence brief.
                    Give observed evidence for each resolved check and finished step. Close with completed only if all checks passed.
                    If work cannot finish or an essential check is unavailable, close as blocked with the reason and handoff summary.
                    """.trimIndent().let { "\n" + it }
                } else {
                    "\nIf the plan tool is unavailable, use a brief visible checklist when useful."
                })
            }
            if (options.reasoningGuideEnabled) {
                add("""
                    ## Reasoning guidance
                    Check the key assumptions and distinguish observations from inferences. Compare a simpler alternative when relevant.
                    Prefer a decisive verification step. If an observation contradicts the plan, revise the plan or report the uncertainty.
                    Provide a concise public rationale and concrete evidence. Do not output private reasoning traces.
                """.trimIndent())
            }
        }
        return if (additions.isEmpty()) base else (listOf(base) + additions).joinToString("\n\n")
    }
}
