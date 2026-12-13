package com.niki914.zafiro.app.ui.model.home

import kotlinx.coroutines.flow.MutableStateFlow

/** 从侧栏书签回到具体回合：只表达「哪个会话的第几回合」，由聊天页消费一次。 */
object HomeTurnJump {
    val pending = MutableStateFlow<Pair<String, Int>?>(null)

    fun request(conversationId: String, turnIndex: Int) {
        pending.value = conversationId to turnIndex
    }

    fun consume(conversationId: String?): Int? {
        val value = pending.value ?: return null
        if (value.first != conversationId) return null
        pending.value = null
        return value.second
    }
}
