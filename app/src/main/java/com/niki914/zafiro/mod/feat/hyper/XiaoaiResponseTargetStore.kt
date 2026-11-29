package com.niki914.zafiro.mod.feat.hyper

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Keeps an already-captured host target available to the matching dialog's collector. */
internal class XiaoaiResponseTargetStore {
    private data class CapturedTarget(val dialogId: String, val target: Any)

    private val captured = MutableStateFlow<CapturedTarget?>(null)

    fun capture(dialogId: String, target: Any) {
        captured.value = CapturedTarget(dialogId, target)
    }

    fun clear() {
        captured.value = null
    }

    fun current(dialogId: String): Any? = captured.value?.takeIf { it.dialogId == dialogId }?.target

    suspend fun await(dialogId: String, timeoutMillis: Long): Any? =
        withTimeoutOrNull(timeoutMillis) {
            captured.filterNotNull().first { it.dialogId == dialogId }.target
        }
}
