// 保护：重建 Home ViewModel 时，已有活跃会话的工作区必须恢复并随发送传入 Agent。
package com.niki914.zafiro.app.ui.model.home

import com.niki914.zafiro.api.model.Conversation
import com.niki914.zafiro.api.model.ConversationId
import com.niki914.zafiro.api.model.FileRef
import com.niki914.zafiro.app.ui.model.MainDispatcherRule
import com.niki914.zafiro.business.files.FileAttachResult
import com.niki914.zafiro.business.files.FilesService
import com.niki914.zafiro.business.files.WorkspaceAccess
import com.niki914.zafiro.service.ServiceRegistry
import com.niki914.zafiro.service.installService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class HomeWorkspaceRestoreTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        ServiceRegistry.clearForTest()
    }

    @Test
    fun existingActiveConversationRestoresItsWorkspaceInsteadOfTheUnsentDraftWorkspace() = runTest {
        val store = FakeHomeConversationStore()
        store.createRecord("active", "Existing conversation")
        store.saveWorkspace("active", "/projects/active")
        store.saveWorkspace("", "/projects/draft")
        installService<FilesService>(object : FilesService {
            override fun resolve(uri: String): FileRef? = null
            override suspend fun attach(uri: String): FileAttachResult = error("not an attachment")
            override suspend fun workspaceAccess(path: String) = WorkspaceAccess.Available
        })
        val fixture = fixture(store, initialConversation = Conversation(id = ConversationId("active")))
        advanceUntilIdle()
        assertEquals("/projects/active", fixture.vm.uiStateFlow.value.workspacePath)

        fixture.vm.sendIntent(HomeChatIntent.InputChanged("Inspect this project"))
        fixture.vm.sendIntent(HomeChatIntent.Send)
        advanceUntilIdle()
        assertEquals("/projects/active", fixture.agent.sentTurnOptions.single().workspacePath)
        assertEquals("/projects/draft", store.loadWorkspace(""))
    }
}
