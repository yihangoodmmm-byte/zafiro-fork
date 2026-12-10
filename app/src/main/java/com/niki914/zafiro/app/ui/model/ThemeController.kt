package com.niki914.zafiro.app.ui.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.niki914.logging.Logger
import com.niki914.zafiro.api.util.runCatchingCancellable
import com.niki914.zafiro.repo.XRepo

/** 深浅色模式。 */
enum class ThemeMode(val storageKey: String) {
    System("system"),
    Light("light"),
    Dark("dark");

    companion object {
        fun fromStorageKey(value: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == value } ?: System
    }
}

/** Application appearance preference. */
data class ThemePrefs(
    val mode: ThemeMode = ThemeMode.System,
) {
    fun resolveDarkTheme(systemDark: Boolean): Boolean = when (mode) {
        ThemeMode.System -> systemDark
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
}

/**
 * 全局主题状态单一来源：MainActivity 冷启动时 [load]，主题设置页经 [setMode]
 * 更新内存并落盘（调用方用组合作用域 launch），ZafiroApp 据此驱动 BaseTheme。
 *
 * TODO(appstate-reactive): 本对象是手搓的第五个模式 A（内存快照 + 写穿 + 手工 load），
 *  待 XRepo 响应式设置注册表稳定后收编为 ReactiveAppStateField，删除手工 load/prefs 双写。
 */
object ThemeController {
    var prefs by mutableStateOf(ThemePrefs())
        private set

    suspend fun load() {
        runCatchingCancellable {
            prefs = ThemePrefs(
                mode = ThemeMode.fromStorageKey(XRepo.themeMode()),
            )
        }.onFailure {
            Logger.w("niki914_zafiro_ThemeController", "load failed ${it.message}")
        }
    }

    suspend fun setMode(mode: ThemeMode) {
        prefs = prefs.copy(mode = mode)
        runCatchingCancellable { XRepo.setThemeMode(mode.storageKey) }
            .onFailure {
                Logger.w(
                    "niki914_zafiro_ThemeController",
                    "persist mode failed ${it.message}"
                )
            }
    }
}
