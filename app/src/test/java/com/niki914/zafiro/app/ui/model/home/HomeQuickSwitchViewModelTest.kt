// 保护：快捷切换保持会话绑定优先，生成中禁止换模型，推理档位选择和清除都必须持久化。
package com.niki914.zafiro.app.ui.model.home

import com.niki914.zafiro.api.model.AgentState
import com.niki914.zafiro.api.model.ChatReasoningEffort
import com.niki914.zafiro.app.ui.model.MainDispatcherRule
import com.niki914.zafiro.repo.LlmConfigsDocument
import com.niki914.zafiro.repo.SavedLlmConfig
import com.niki914.zafiro.service.ServiceRegistry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class HomeQuickSwitchViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        ServiceRegistry.clearForTest()
    }

    @Test
    fun modelSelectionBindsTheConversationAndKeepsTheGlobalDefault() = runTest {
        val fixture = configuredFixture()
        fixture.store.createRecord("conv-1", "Hello")
        fixture.vm.sendIntent(HomeChatIntent.LoadConversation("conv-1"))
        fixture.vm.sendIntent(HomeChatIntent.OpenQuickSwitch)
        advanceUntilIdle()

        fixture.vm.sendIntent(HomeChatIntent.SelectConfig("c2"))
        advanceUntilIdle()
        val state = fixture.vm.uiStateFlow.value

        assertEquals(Triple("c2", "c2", false), Triple(state.boundConfigId, state.activeConfigId, state.isQuickSwitchVisible))
        assertEquals("c2" to "c2", fixture.agent.boundConfigId to fixture.store.boundConfigs["conv-1"])
        assertEquals("c1", state.globalActiveConfigId)
    }

    @Test
    fun generatingConversationRejectsModelChangesWithoutClosingQuickSwitch() = runTest {
        val fixture = configuredFixture()
        fixture.agent.publishStatus(AgentState.Generating(text = null))
        fixture.vm.sendIntent(HomeChatIntent.OpenQuickSwitch)
        advanceUntilIdle()

        fixture.vm.sendIntent(HomeChatIntent.SelectConfig("c2"))
        advanceUntilIdle()
        val state = fixture.vm.uiStateFlow.value

        assertEquals("c1", state.activeConfigId)
        assertEquals("", fixture.agent.boundConfigId)
        assertTrue(state.isQuickSwitchVisible && !state.canSwitchModel)
    }

    @Test
    fun unknownModelDoesNotReplaceTheActiveConfiguration() = runTest {
        val fixture = configuredFixture()
        fixture.vm.sendIntent(HomeChatIntent.OpenQuickSwitch)
        advanceUntilIdle()

        fixture.vm.sendIntent(HomeChatIntent.SelectConfig("deleted-config"))
        advanceUntilIdle()

        assertEquals("c1", fixture.vm.uiStateFlow.value.activeConfigId)
        assertEquals("", fixture.agent.boundConfigId)
        assertTrue(fixture.vm.uiStateFlow.value.isQuickSwitchVisible)
    }

    @Test
    fun reasoningSelectionPersistsAndClosesQuickSwitch() = runTest {
        val fixture = configuredFixture()
        fixture.vm.sendIntent(HomeChatIntent.OpenQuickSwitch)
        advanceUntilIdle()

        fixture.vm.sendIntent(HomeChatIntent.SelectReasoningEffort(ChatReasoningEffort.High))
        advanceUntilIdle()

        assertEquals(ChatReasoningEffort.High, fixture.vm.uiStateFlow.value.turnOptions.reasoningEffort)
        assertEquals(ChatReasoningEffort.High, fixture.store.savedTurnOptions.reasoningEffort)
        assertFalse(fixture.vm.uiStateFlow.value.isQuickSwitchVisible)
    }

    @Test
    fun followingModelSettingsClearsTheSavedReasoningOverride() = runTest {
        val fixture = configuredFixture()
        fixture.vm.sendIntent(HomeChatIntent.SelectReasoningEffort(ChatReasoningEffort.High))
        advanceUntilIdle()
        fixture.vm.sendIntent(HomeChatIntent.OpenQuickSwitch)
        fixture.vm.sendIntent(HomeChatIntent.SelectReasoningEffort(null))
        advanceUntilIdle()

        assertNull(fixture.vm.uiStateFlow.value.turnOptions.reasoningEffort)
        assertNull(fixture.store.savedTurnOptions.reasoningEffort)
        assertFalse(fixture.vm.uiStateFlow.value.isQuickSwitchVisible)
    }

    @Test
    fun nextTurnReasoningCanChangeWithoutRebindingTheGeneratingModel() = runTest {
        val fixture = configuredFixture()
        fixture.agent.publishStatus(AgentState.Generating(text = null))
        advanceUntilIdle()

        fixture.vm.sendIntent(HomeChatIntent.SelectReasoningEffort(ChatReasoningEffort.Low))
        advanceUntilIdle()

        assertEquals(ChatReasoningEffort.Low, fixture.store.savedTurnOptions.reasoningEffort)
        assertEquals("c1", fixture.vm.uiStateFlow.value.activeConfigId)
        assertTrue(fixture.vm.uiStateFlow.value.isGenerating)
    }

    private fun configuredFixture(): Fixture = fixture(
        configDependencies = HomeChatConfigDependencies(
            loadConfigs = {
                LlmConfigsDocument(
                    activeId = "c1",
                    configs = listOf("c1", "c2").map { id ->
                        SavedLlmConfig(
                            id = id,
                            name = id,
                            provider = "openai",
                            endpoint = "https://example.invalid/v1",
                            apiKey = "",
                            model = "model-$id",
                            protocol = "",
                            proxy = "",
                        )
                    },
                )
            },
        ),
    )
}
