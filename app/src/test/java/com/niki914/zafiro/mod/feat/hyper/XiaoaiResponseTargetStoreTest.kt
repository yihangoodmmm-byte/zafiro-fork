// 保护：宿主目标提前捕获不会丢失，其他 dialog 的目标不能串用，等待在超时和取消后退出。
package com.niki914.zafiro.mod.feat.hyper

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class XiaoaiResponseTargetStoreTest {
    @Test
    fun captureBeforeCollectionRemainsAvailable() = runTest {
        val store = XiaoaiResponseTargetStore()
        val target = Any()
        store.capture("dialog-1", target)

        assertSame(target, store.await("dialog-1", 100L))
    }

    @Test
    fun anotherDialogCannotReleaseTheWaiter() = runTest {
        val store = XiaoaiResponseTargetStore()
        val target = Any()
        val pending = async { store.await("dialog-2", 100L) }
        store.capture("dialog-1", Any())
        runCurrent()
        assertFalse(pending.isCompleted)

        store.capture("dialog-2", target)

        assertSame(target, pending.await())
    }

    @Test
    fun missingTargetReturnsAtTheDeadline() = runTest {
        val store = XiaoaiResponseTargetStore()
        val started = currentTime

        assertNull(store.await("missing-dialog", 25L))
        assertEquals(25L, currentTime - started)
    }

    @Test
    fun sessionResetRequiresAFreshTarget() = runTest {
        val store = XiaoaiResponseTargetStore()
        store.capture("dialog-1", Any())
        store.clear()
        val pending = async { store.await("dialog-1", 100L) }
        runCurrent()
        assertFalse(pending.isCompleted)
        val freshTarget = Any()

        store.capture("dialog-1", freshTarget)

        assertSame(freshTarget, pending.await())
    }

    @Test
    fun cancellationDoesNotReturnAsANormalTargetResult() = runTest {
        val store = XiaoaiResponseTargetStore()
        var returnedNormally = false
        val pending = launch {
            store.await("dialog-1", 100L)
            returnedNormally = true
        }
        runCurrent()

        pending.cancelAndJoin()

        assertFalse(returnedNormally)
    }
}
