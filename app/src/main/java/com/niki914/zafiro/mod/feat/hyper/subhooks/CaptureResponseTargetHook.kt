package com.niki914.zafiro.mod.feat.hyper.subhooks

import com.niki914.logging.Logger
import com.niki914.zafiro.mod.feat.HookTarget
import com.niki914.zafiro.mod.feat.SubHook
import com.niki914.zafiro.mod.feat.hyper.XiaoaiConfigProvider
import de.robv.android.xposed.XC_MethodHook

/** 在宿主创建响应目标时捕获目标对象，供后续文字流分片注入。 */
class CaptureResponseTargetHook(
    private val onCaptured: (dialogId: String, target: Any) -> Unit = { _, _ -> }
) : SubHook() {

    private companion object {
        const val LOG_TAG = "niki914_zafiro_CaptureResponseTarget"
    }

    override val hookTarget: HookTarget?
        get() = XiaoaiConfigProvider.CaptureResponseTarget.hookTarget

    override fun beforeHook(param: XC_MethodHook.MethodHookParam) {
        val instruction = param.args.firstOrNull() ?: return
        val target = param.thisObject ?: return
        val dialogId = resolveDialogId(instruction, target)
        if (dialogId.isNullOrBlank()) {
            Logger.d(
                LOG_TAG,
                "capture skipped dialogId blank targetClass=${param.thisObject?.javaClass?.name}"
            )
            return
        }
        onCaptured(dialogId, target)
        Logger.i(
            LOG_TAG,
            "response target captured targetClass=${param.thisObject?.javaClass?.name} " +
                    "dialogId=$dialogId"
        )
    }
}
