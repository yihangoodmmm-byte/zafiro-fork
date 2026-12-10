package com.niki914.zafiro.repo

import com.niki914.store.StoreDescriptorRegistry
import com.niki914.zafiro.chat.agentic.buildin.BuiltinToolRegistry
import com.niki914.zafiro.settings.model.RuntimeBuiltinToolSetting as BuiltinToolSetting
import com.niki914.zafiro.settings.model.RuntimeToolValidation as ToolValidation

class BuiltinToolApi internal constructor(
    private val repo: XRepo,
    private val registry: BuiltinToolRegistry = BuiltinToolRegistry.default(),
) {
    suspend fun list(): List<BuiltinToolSetting> {
        val flags = ToolSettingsCodec.parseBuiltinEnabled(
            repo.readJson(StoreDescriptorRegistry.TOOLS_BUILTIN_ID)
        )
        return registry.all()
            .sortedBy { it.name }
            .map { tool ->
                BuiltinToolSetting(
                    name = tool.name,
                    description = tool.description,
                    enabled = flags.enabledFlagFor(tool.name, tool.defaultEnabled),
                )
            }
    }

    suspend fun enabled(): List<BuiltinToolSetting> {
        return list().filter { it.enabled }
    }

    suspend fun setEnabled(name: String, enabled: Boolean): ToolValidation? {
        if (registry.find(name) == null) {
            return ToolValidation("name", "Builtin tool is not registered.")
        }
        repo.updateJson(StoreDescriptorRegistry.TOOLS_BUILTIN_ID) { json ->
            val flags = parseKnownFlags(json).toMutableMap()
            flags[name] = enabled
            ToolSettingsCodec.encodeBuiltinEnabled(flags)
        }
        return null
    }

    // 写穿：组内成员在同一闭包内一次原子写，失败无部分提交。新成员无 flag → 回退 defaultEnabled。
    suspend fun setGroupEnabled(groupId: String, enabled: Boolean): ToolValidation? {
        val group = BuiltinToolGroups.find(groupId)
            ?: return ToolValidation("groupId", "Unknown builtin tool group.")
        repo.updateJson(StoreDescriptorRegistry.TOOLS_BUILTIN_ID) { json ->
            val flags = parseKnownFlags(json).toMutableMap()
            group.members.forEach { member -> flags[member] = enabled }
            ToolSettingsCodec.encodeBuiltinEnabled(flags)
        }
        return null
    }

    // 读端忽略未知工具名，写端丢弃孤儿 flag（下架/改名卫生），文件不累积旧键。
    private fun parseKnownFlags(json: String): Map<String, Boolean> {
        return ToolSettingsCodec.parseBuiltinEnabled(json)
            .filterKeys { name -> registry.find(name) != null }
    }

    private fun Map<String, Boolean>.enabledFlagFor(
        toolName: String,
        defaultEnabled: Boolean
    ): Boolean {
        return this[toolName] ?: defaultEnabled
    }
}
