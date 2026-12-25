package com.niki914.zafiro.chat.agentic

import com.niki914.logging.Logger
import com.niki914.zafiro.api.util.runCatchingCancellable
import com.niki914.zafiro.business.permission.Permission
import com.niki914.zafiro.business.permission.PermissionManager
import com.niki914.zafiro.business.permission.PermissionState
import com.niki914.zafiro.service.findService

/** Silent observations only: never request a permission or open a shell to compose a prompt. */
internal object PermissionPromptContext {
    private const val LOG_TAG = "niki914_zafiro_PermissionPromptContext"

    fun render(): String {
        val manager = findService<PermissionManager>()
        return buildString {
            appendLine("## Device permission observations")
            appendLine("Source: app permission manager's silent status lookup; not a fresh shell execution check.")
            for (permission in listOf(Permission.ROOT, Permission.SHIZUKU, Permission.STORAGE, Permission.ACCESSIBILITY)) {
                val state = runCatchingCancellable { manager?.status(permission) ?: PermissionState.UNKNOWN }
                    .getOrElse {
                        Logger.w(LOG_TAG, "silent status unavailable permission=${permission.name}")
                        PermissionState.UNKNOWN
                    }
                appendLine("- ${permission.name}: ${state.name}")
            }
            appendLine("UNKNOWN means not established, not denied. GRANTED is an observation, not a guarantee that a command will succeed.")
            append("A root grant does not elevate every tool. Select the supported execution identity explicitly when needed; respect approvals and verify the actual tool result. These facts do not change remote model instruction priority.")
        }
    }
}
