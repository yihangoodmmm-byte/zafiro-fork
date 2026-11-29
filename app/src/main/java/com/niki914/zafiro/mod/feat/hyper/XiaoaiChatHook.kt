package com.niki914.zafiro.mod.feat.hyper

import android.widget.Toast
import com.niki914.logging.Logger
import com.niki914.xposed.api.util.ContextProvider
import com.niki914.zafiro.app.BuildConfig
import com.niki914.zafiro.app.R
import com.niki914.zafiro.chat.ActiveTurnStore
import com.niki914.zafiro.mod.feat.AbstractAssistantHook
import com.niki914.zafiro.mod.feat.hyper.subhooks.BlockNativeInstructionByWhitelistHook
import com.niki914.zafiro.mod.feat.hyper.subhooks.BlockNativeTtsPlaybackHook
import com.niki914.zafiro.mod.feat.hyper.subhooks.CaptureInputHook
import com.niki914.zafiro.mod.feat.hyper.subhooks.CaptureResponseTargetHook
import com.niki914.zafiro.mod.feat.hyper.subhooks.RenderTextStreamCardHook
import com.niki914.zafiro.runtime.client.AssistantFrame
import com.niki914.zafiro.runtime.client.AssistantTextSource
import de.robv.android.xposed.callbacks.XC_LoadPackage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class XiaoaiChatHook(
    scope: CoroutineScope,
    textSource: AssistantTextSource,
) : AbstractAssistantHook(scope, textSource) {
    override val name: String = "XiaoaiChatHook"

    private companion object {
        const val LOG_TAG = "niki914_zafiro_XiaoaiChatHook"
        const val TARGET_READY_TIMEOUT_MILLIS = 4_000L
        const val TARGET_READY_TIMEOUT_MESSAGE = "Host response target unavailable"
    }

    private class TargetReadyTimeoutException : Exception(TARGET_READY_TIMEOUT_MESSAGE)

    private var renderTextStreamCardHook: RenderTextStreamCardHook? = null

    private val responseTargets = XiaoaiResponseTargetStore()

    override suspend fun onSessionReset() {
        super.onSessionReset()
        responseTargets.clear()
        renderTextStreamCardHook?.reset()
    }

    override fun installSessionHooks(lpparam: XC_LoadPackage.LoadPackageParam) {
        installFloatScreenDetachHooks(
            lpparam = lpparam,
            detachTarget = XiaoaiConfigProvider.FloatScreenDetach.detachTarget,
            resumeTarget = XiaoaiConfigProvider.FloatScreenDetach.resumeTarget
        )
    }

    override fun installResponseHooks(lpparam: XC_LoadPackage.LoadPackageParam) {
        CaptureResponseTargetHook(
            onCaptured = responseTargets::capture
        ).onHook(lpparam)

        BlockNativeInstructionByWhitelistHook().onHook(lpparam)

        BlockNativeTtsPlaybackHook().onHook(lpparam)

        renderTextStreamCardHook = RenderTextStreamCardHook()
            .also { it.onHook(lpparam) }
    }

    override fun installInputHooks(
        lpparam: XC_LoadPackage.LoadPackageParam,
        onInput: (roomId: String, query: String) -> Unit
    ) {
        CaptureInputHook(onInput = onInput).onHook(lpparam)
    }

    // Each frame requires a response target from the same host dialog.
    override suspend fun dispatchQueryToLLM(turnId: Long, roomId: String, query: String) {
        val startedAtMs = System.currentTimeMillis()
        var firstFrameLogged = false
        Logger.i(
            LOG_TAG,
            "dispatch start turnId=$turnId roomId=$roomId queryLength=${query.length}"
        )

        try {
            textSource.submit(query).collect { frame ->
                if (!ActiveTurnStore.isActiveInjection(turnId)) {
                    throw CancellationException("Host turn is no longer active")
                }
                if (!firstFrameLogged) {
                    firstFrameLogged = true
                    Logger.i(
                        LOG_TAG,
                        "dispatch first frame turnId=$turnId " +
                                "elapsedMs=${System.currentTimeMillis() - startedAtMs}"
                    )
                }
                if (frame.isFinal) {
                    val len = when (frame) {
                        is AssistantFrame.Update -> frame.content.length
                        is AssistantFrame.Error -> frame.message.length
                    }
                    Logger.i(
                        LOG_TAG,
                        "dispatch final frame turnId=$turnId " +
                                "elapsedMs=${System.currentTimeMillis() - startedAtMs} " +
                                "textLength=$len"
                    )
                }
                if (responseTargets.await(roomId, TARGET_READY_TIMEOUT_MILLIS) == null) {
                    throw TargetReadyTimeoutException()
                }
                renderStreamCard(turnId, roomId, frame)
            }
            Logger.i(
                LOG_TAG,
                "dispatch completed turnId=$turnId " +
                        "elapsedMs=${System.currentTimeMillis() - startedAtMs}"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: TargetReadyTimeoutException) {
            Logger.e(
                LOG_TAG,
                "dispatch target unavailable turnId=$turnId " +
                        "timeoutMs=$TARGET_READY_TIMEOUT_MILLIS " +
                        "elapsedMs=${System.currentTimeMillis() - startedAtMs}"
            )
            reportTargetUnavailable(turnId)
        } catch (e: Exception) {
            Logger.e(
                LOG_TAG,
                "dispatch failed turnId=$turnId errorType=${e::class.simpleName} " +
                        "message=${e.message} elapsedMs=${System.currentTimeMillis() - startedAtMs}"
            )
            if (!ActiveTurnStore.isActiveInjection(turnId)) return
            if (responseTargets.await(roomId, TARGET_READY_TIMEOUT_MILLIS) != null) {
                renderStreamCard(
                    turnId, roomId,
                    AssistantFrame.Error(e.message ?: "Service unavailable"),
                )
            } else {
                Logger.e(
                    LOG_TAG,
                    "dispatch error could not render because host target is unavailable " +
                            "turnId=$turnId"
                )
                reportTargetUnavailable(turnId)
            }
        }
    }

    private suspend fun reportTargetUnavailable(turnId: Long) {
        if (!ActiveTurnStore.isActiveInjection(turnId)) return
        withContext(Dispatchers.Main) {
            try {
                val context = ContextProvider.awaitIfAvailable() ?: return@withContext
                val moduleContext = context.createPackageContext(BuildConfig.APPLICATION_ID, 0)
                Toast.makeText(
                    context,
                    moduleContext.getString(R.string.ui_host_response_target_unavailable),
                    Toast.LENGTH_LONG,
                ).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(LOG_TAG, "host target failure notice unavailable", e)
            }
        }
        if (ActiveTurnStore.isActiveInjection(turnId)) textSource.cancel()
    }

    override suspend fun renderStreamCard(
        turnId: Long,
        roomId: String,
        chunk: String,
        isFirst: Boolean,
        isFinal: Boolean
    ) {
        if (!ActiveTurnStore.isActiveInjection(turnId)) {
            Logger.d(LOG_TAG, "render skipped inactive turnId=$turnId")
            return
        }

        renderTextStreamCardHook?.render(
            turnId = turnId,
            dialogId = roomId,
            target = responseTargets.current(roomId),
            chunk = chunk,
            isFirst = isFirst,
            isFinal = isFinal
        )
    }
}
