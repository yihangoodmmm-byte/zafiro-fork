// 保护：首页错误分流、已有草稿以及生成期间的停止入口不会被其他操作抢占。
package com.niki914.zafiro.app.ui.model.home

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeEntryTest {
    @Test
    fun readFailureOffersRetryInsteadOfReconfiguring() {
        val failed = modelEntry(ModelCatalogStatus.Failed, hasModels = false, selected = false)
        assertEquals(ModelEntry.Retry, failed)
        assertEquals(ComposerAction.ResolveModel, composerAction(failed, true, false, false, false))
    }

    @Test
    fun readInProgressCannotSendOrOpenSetup() {
        val pending = modelEntry(ModelCatalogStatus.Loading, hasModels = false, selected = false)
        assertEquals(StartContent.Hidden, startContent(pending, true, false, false, false))
        assertEquals(ComposerAction.Wait, composerAction(pending, true, false, false, false))
    }

    @Test
    fun staleSelectionOpensExistingModelsInsteadOfSendingToAnotherModel() {
        val stale = modelEntry(ModelCatalogStatus.Loaded, hasModels = true, selected = false)
        assertEquals(ModelEntry.Choose, stale)
        assertEquals(ComposerAction.ResolveModel, composerAction(stale, true, false, false, false))
    }

    @Test
    fun emptyCatalogOffersSetupBeforeDraftCanBeSent() {
        val empty = modelEntry(ModelCatalogStatus.Loaded, hasModels = false, selected = false)
        assertEquals(ModelEntry.Setup, empty)
        assertEquals(StartContent.Model, startContent(empty, true, true, true, false))
    }

    @Test
    fun stopWinsOverModelErrorAndWorkspaceBusy() {
        assertEquals(ComposerAction.Stop, composerAction(ModelEntry.Retry, true, true, false, true))
        assertEquals(ComposerAction.Stopping, composerAction(ModelEntry.Ready, true, true, true, false))
    }

    @Test
    fun mixedAttachmentsDoNotOfferAnImageOnlySummary() {
        assertEquals(StartContent.Photos, startContent(ModelEntry.Ready, true, false, true, false))
        assertEquals(StartContent.Attachments, startContent(ModelEntry.Ready, true, false, true, true))
    }

    @Test
    fun draftSuppressesTemplatesEvenWithAttachments() {
        assertEquals(StartContent.Resume, startContent(ModelEntry.Ready, true, true, true, true))
        assertEquals(StartContent.Hidden, startContent(ModelEntry.Ready, false, true, true, false))
    }

    @Test
    fun dictationIsNotOfferedInPlaceOfSendForAnAttachment() {
        assertEquals(ComposerAction.Dictate, composerAction(ModelEntry.Ready, false, false, false, false))
        assertEquals(ComposerAction.Send, composerAction(ModelEntry.Ready, true, false, false, false))
        assertEquals(ComposerAction.Wait, composerAction(ModelEntry.Ready, true, false, false, true))
    }
}
