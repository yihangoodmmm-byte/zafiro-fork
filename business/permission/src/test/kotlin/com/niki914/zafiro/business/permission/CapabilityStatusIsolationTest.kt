package com.niki914.zafiro.business.permission

import kotlin.test.Test
import kotlin.test.assertEquals

// Protects root/Shizuku observations from grants reported by a different execution channel.
class CapabilityStatusIsolationTest {
    private fun engine(root: PermissionState, shizuku: PermissionState) = PermissionEngine(
        currentApi = 34,
        handlers = listOf(
            FakeChannelHandler(Channel.ROOT_SHELL, fixedStatus = root),
            FakeChannelHandler(Channel.SHIZUKU, fixedStatus = shizuku),
        ).associateBy { it.channel },
    )

    @Test
    fun `Shizuku grant cannot turn root denial into a grant`() {
        val result = engine(PermissionState.DENIED_BY_USER, PermissionState.GRANTED)
        assertEquals(PermissionState.DENIED_BY_USER, result.status(Permission.ROOT))
    }

    @Test
    fun `root grant cannot turn Shizuku denial into a grant`() {
        val result = engine(PermissionState.GRANTED, PermissionState.DENIED_BY_USER)
        assertEquals(PermissionState.DENIED_BY_USER, result.status(Permission.SHIZUKU))
    }

    @Test
    fun `unknown root observation remains unknown when Shizuku is unavailable`() {
        val result = engine(PermissionState.UNKNOWN, PermissionState.UNAVAILABLE)
        assertEquals(PermissionState.UNKNOWN, result.status(Permission.ROOT))
    }
}
