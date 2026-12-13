package com.niki914.zafiro.app.ui.model.home

enum class ModelCatalogStatus { Loading, Loaded, Failed }

internal enum class ModelEntry { Loading, Retry, Setup, Choose, Ready }
internal enum class ComposerAction { Wait, Dictate, ResolveModel, Send, Stop, Stopping }
internal enum class StartContent { Hidden, Model, Shortcuts, Photos, Attachments, Resume }

/** 读取异常不代表用户没有配置；失效的会话绑定也不能静默切到另一个模型。 */
internal fun modelEntry(status: ModelCatalogStatus, hasModels: Boolean, selected: Boolean): ModelEntry =
    when {
        status == ModelCatalogStatus.Loading -> ModelEntry.Loading
        status == ModelCatalogStatus.Failed -> ModelEntry.Retry
        !hasModels -> ModelEntry.Setup
        !selected -> ModelEntry.Choose
        else -> ModelEntry.Ready
    }

internal fun composerAction(
    entry: ModelEntry,
    hasPayload: Boolean,
    generating: Boolean,
    stopping: Boolean,
    busy: Boolean,
): ComposerAction = when {
    stopping -> ComposerAction.Stopping
    generating -> ComposerAction.Stop
    busy -> ComposerAction.Wait
    !hasPayload -> ComposerAction.Dictate
    entry == ModelEntry.Loading -> ComposerAction.Wait
    entry != ModelEntry.Ready -> ComposerAction.ResolveModel
    else -> ComposerAction.Send
}

internal fun startContent(
    entry: ModelEntry,
    idle: Boolean,
    hasText: Boolean,
    hasImages: Boolean,
    hasFiles: Boolean,
): StartContent = when {
    !idle || entry == ModelEntry.Loading -> StartContent.Hidden
    entry != ModelEntry.Ready -> StartContent.Model
    hasText -> StartContent.Resume
    hasFiles -> StartContent.Attachments
    hasImages -> StartContent.Photos
    else -> StartContent.Shortcuts
}
