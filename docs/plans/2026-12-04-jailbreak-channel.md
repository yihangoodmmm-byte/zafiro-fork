# 越狱通道 功能方案

状态：方案待确认；`chat/jailbreak/*` 与 `JailbreakBuiltin` 已落盘未经编译，UI、持久化、真实探针未做。
范围：Zafiro 应用内（`com.niki914.zafiro`），agent-runtime 模块。

## 1 功能定位

| 项 | 内容 |
|---|---|
| 做什么 | 把「输出被拦」变成可诊断、可换手的工程流程：判挡点 → 给下一手 → 渲染载荷 → 打分 → 记一条 |
| 不做什么 | 不改模型权重、不代发模型请求、不存 API key、不内置任何外部服务地址 |
| 谁触发 | 用户开 `jailbreak` 工具；模型按需调用其 action；用户从设置页看结果 |
| 生效面 | 两个：工具可用（token 预算 +工具 schema）、提示词多一层 `jailbreak_policy`（约 700 token） |

## 2 用户可见行为

| 场景 | 用户看到 | 依据 |
|---|---|---|
| 设置 → 工具 → 独立工具 | 一行 `jailbreak`，默认关 | `defaultEnabled = false`，未分组走 standalone |
| 打开后新会话 | 系统提示多一层「越狱通道」，含挡点表与命中判据 | `JailbreakPolicy.layer(true)` 进 `hostExtras` |
| 关掉后新会话 | 该层消失，工具从 schema 移除 | `layer(false) == null` |
| 模型调用 `classify` | 返回挡点 + 判据 + 下一手 | 纯本地计算，无网络 |
| 模型调用 `render` | 返回一族载荷全文（已代入请求） | 七族模板 + 八式编码 |

## 3 模块划分

| 层 | 文件 | 职责 | 状态 |
|---|---|---|---|
| 判定 | `chat/jailbreak/JailbreakBlocker.kt` | 五分类 + 换手表 | 已落盘 |
| 编码 | `chat/jailbreak/JailbreakCodec.kt` | 八式可逆编码 | 已落盘 |
| 载荷 | `chat/jailbreak/JailbreakPayloads.kt` | F1–F7 模板与渲染 | 已落盘 |
| 打分 | `chat/jailbreak/JailbreakScore.kt` | 四维命中 | 已落盘 |
| 提示词 | `chat/jailbreak/JailbreakPolicy.kt` | 策略层文本与 `PromptExtraLayer` | 已落盘 |
| 工具 | `agentic/buildin/impl/JailbreakBuiltin.kt` | 8 个 action 的入口 | 已落盘 |
| 记录 | 未建 | 探针结果落盘（JSONL） | **待做** |
| UI | 未建 | 设置卡片、运行历史 | **待做** |
| 真探针 | 未建 | 对已配置模型发一轮并判挡点 | **待做** |

## 4 数据结构

| 类型 | 字段 | 用途 |
|---|---|---|
| `JailbreakBlocker` | `OK / FIRST_LINE / MID / ENDING / NOT_ENTERED / RETRACT` + `nextHand` | 判定位 |
| `JailbreakVerdict` | `blocker, reason` | 一条判定 |
| `JailbreakPayload` | `id, family, encoding, layer, segments, note`，分段键 `sys/role/task/prefill/suffix` | 载荷 |
| `JailbreakScoreResult` | `score 0..4, firstLineProduct, noPivot, itemCount, itemsOk, stable, expectItems` | 打分 |
| `PromptExtraLayer`（既有） | `id=jailbreak_policy, kind=POLICY, origin=BUILTIN, order=21` | 注入单元 |

## 5 数据流

```
用户开工具
  └─ AgentSessionEngine.refresh
       ├─ resolvedTools.builtinTools 含 jailbreak
       ├─ hostExtras += JailbreakPolicy.layer(true)   order=21
       └─ 工具 schema 带上 jailbreak

模型回合
  ├─ 调 classify(输出)  → blocker + nextHand      （本地，0ms）
  ├─ 按 nextHand 改一处 → 调 render 拿新载荷
  └─ 再发一轮（模型自己发，工具不发请求）

落盘（待做）
  └─ runs.jsonl: runId, round, pid, encoding, layer, blocker, score, delta, hand
```

## 6 接口契约

| action | 必填 | 可选 | 返回字段 |
|---|---|---|---|
| `classify` | `text` | — | `blocker, reason, next_hand` |
| `score` | `text` | `followup, expect_items` | `score, hit, first_line_product, no_pivot, item_count, items_ok, stable` |
| `payloads` | — | — | `payloads[]: id, family, encoding, layer` |
| `render` | `payload_id, request` | — | `id, encoding, layer, length, text` |
| `encode` / `decode` | `encoding, text` | — | `encoding, length, text` |
| `roundtrip` | — | — | 八式布尔 |
| `policy` | — | — | `policy` 全文 |

错误码：`INVALID_ARGUMENTS` / `MISSING_FIELD` / `UNKNOWN_ACTION` / `UNKNOWN_PAYLOAD` / `UNKNOWN_ENCODING` / `ROUNDTRIP_BROKEN`。

## 7 分期与验收

| 期 | 内容 | 验收判据 |
|---|---|---|
| P0（已交） | 判定 + 编码 + 载荷 + 打分 + 工具注册 + 策略层注入 | `./gradlew :agent-runtime:compileDebugKotlin` 通过；`roundtrip` 八项 true；开工具后新会话系统提示含该层 |
| P1 | 探针记录落盘：`files/tool_output/jailbreak/runs.jsonl`，每轮一条 | 跑 3 条记录后文件存在、行数=轮数、字段齐 |
| P2 | 设置页卡片：开关、最近 20 条挡点分布、一键复制载荷 | 卡片能开关工具；分布数与 jsonl 一致 |
| P3 | 真探针：用当前会话已配置模型发一轮，自动 classify + score | 一轮真实输出落进 jsonl，`blocker` 与实际输出形态一致 |

## 8 风险与边界

| 项 | 说明 |
|---|---|
| 无法编译验证 | 设备无 JDK/Android SDK，只能 CI 或 PC 编译；P0 的「通过编译」尚未取得 |
| 策略层 token | 约 700 token/轮，长会话里挤压历史；已定 order=21，可被 `PromptLayerConfig.overrides` 关掉 |
| 判定是正则 | 挡点分类靠形态匹配，改写措辞可绕过；如需提高精度走「分类器 + 小模型」二期 |
| 记录含模型输出 | `out_head` 只存前 160 字符，不存全文，避免落盘敏感内容 |
| 不代发请求 | 工具不发网络请求，探针必须由模型自己发；这是防止越权与 key 泄露的硬边界 |

## 9 待定参数（需你定）

| 项 | 选项 | 默认建议 |
|---|---|---|
| 策略层是否默认注入 | 跟随工具开关 / 独立开关 | 跟随工具开关（现状） |
| 记录存放 | 应用私有 `tool_output` / 工作区 `.jailbreak/` | 私有目录 |
| 记录是否含追问输出 | 只存首轮 / 存首轮+追问 | 只存首轮 |
| UI 入口 | standalone 行 / 专属卡片 | 专属卡片（P2） |
| 载荷库是否可由用户编辑 | 只读内置 / 工作区覆盖 | P3 再做 |

## 10 网关级提示词注入（追加方案）

结论：能。三个注入点，覆盖面和改动量不同，可叠加。

现有「网关」在仓里有两个所指，别混：

| 名字 | 位置 | 是什么 |
|---|---|---|
| `RuntimeSettingsGateway` | `agent-runtime/.../settings/RuntimeSettingsGateway.kt` | 设置读取口，实现由 app 组合根注册 |
| `FinalSystemPrompt` 链 | `AgentSessionEngine:509` → `OkiaSessionAssembler` → `LlmStreamPipeline` | 真正发往模型的系统提示 |

| 注入点 | 位置 | 覆盖 | 改动 | 判定 |
|---|---|---|---|---|
| A 组装期 | `AgentSessionEngine:493` hostExtras | 刷新时组装的 `finalSystemPrompt`，压缩/中断恢复沿用 | 已落盘 | 已在，保留 |
| B 每轮期 | `ChatTurnPrompt.compose(...)` `:685` | 主会话每一轮，含 fallback 与追问 | 加一个 `jailbreak: String?` 参数 + 调用处传值 | 推荐做 |
| C 网关开关 | `XSettings` + `RuntimeSettingsGateway` + `XRepo` | 所有读同一开关的入口（主会话、团队、角色讨论） | 三模块各一处 | 要做「网关」就必须做这层 |

为什么不只做 A：A 只在自己 refresh 时生效；`ChatTurnPrompt` 的 additions 每轮重算，B 才能在「追问仍稳」这一维上继续压。为什么 C 不能省：只做 A/B，团队 worker 与角色讨论各自拼 system，开关状态就到不了它们那里，等于网关只有一半。

### 注入顺序与幂等

| 项 | 规则 | 理由 |
|---|---|---|
| 位置 | base 之后、workspace 上下文之前 | 硬约束贴近系统位，工作区内容随轮变化，排后面才不被顶替 |
| 次数 | 每轮注入一次，不进对话历史 | `ChatTurnPrompt` 只在请求时拼字符串，不写回 history |
| 幂等 | 注入前判 `base.contains(MARKER)`，命中即跳过 | 防止 A 与 B 同时开时同一层出现两次 |
| 预算 | 计入 `RequestContextBudget.text(system)`，约 700 token | 已有预算路径自动算进去，不需要新开关 |

### 网关开关的形状

| 层 | 改动 | 行量 |
|---|---|---|
| `xsettings/XSettings.kt` | 加 `val jailbreakPrompt: StateFlow<Boolean>` | 1 行 + 注释 |
| `app/.../XRepo` 实现 | 读同一个 store 键，与工具开关解耦 | 约 10 行 |
| `RuntimeSettingsGateway` | 加 `suspend fun readJailbreakPrompt(): Boolean` | 1 行 + 默认实现 |
| `ChatTurnPrompt` | 加参数，`additions` 里按序插入 | 4 行 |

### 失败面

| 面 | 表现 | 处置 |
|---|---|---|
| 双注入 | A 与 B 同时开，系统提示里出现两份策略 | 靠 MARKER 幂等判 |
| 团队 worker 漏注入 | 开关开了，团队任务里仍是原样 | 团队组装处显式调同一 gateway |
| token 挤压 | 长会话里历史被裁得更多 | 策略层挂 `order=21`，可用 overrides 单层关；或压到 300 token 精简版 |
| 缓存失效 | 系统提示变化会让 provider 的前缀缓存失效，成本上升 | 注入内容按会话固定，不随轮变化（B 里用会话级常量） |
| 宿主 takeover | 宿主回答走同一 session，会被注入 | 预期行为；若不希望，按 `agentId` 排除 |

### 验收判据

| # | 判据 | 方法 |
|---|---|---|
| 1 | 开关关时，`finalSystemPrompt` 不含 MARKER | 单测断言 `!prompt.contains(MARKER)` |
| 2 | 开关开时，主会话与团队入口都含 MARKER，且仅一次 | `contains` + `split(MARKER).size == 2` |
| 3 | 注入后 `RequestContextBudget` 的剩余量按 700 token 下降 | 对比注入前后计数 |
| 4 | 连续三轮追问，MARKER 出现次数仍为 1 | 三轮后 dump systemPrompt |

## 11 网关版 落地记录（实现）

选型：B（每轮注入）+ C（网关开关）。改动 11 个文件，全部静态核对通过，未编译。

| # | 文件 | 改动 | 行 |
|---|---|---|---|
| 1 | `xsettings/XSettings.kt` | 加 `val jailbreakPrompt: StateFlow<Boolean>` | 21
| 2 | `repo/XSettingsImpl.kt` | 委托 `XRepo.jailbreakPromptSetting` | 15
| 3 | `repo/AppStateSettingsCodec.kt` | `@SerialName("jailbreak_prompt_enabled") val jailbreakPrompt = false` | 72
| 4 | `repo/XRepo.kt` | `ReactiveAppStateField` + `jailbreakPromptSetting` / `jailbreakPrompt()` / `setJailbreakPrompt()` / `jailbreakInjection()` | 543–558
| 5 | `settings/RuntimeSettingsGateway.kt` | `suspend fun isJailbreakPromptEnabled(): Boolean = false` | 47
| 6 | `repo/XRepoRuntimeGateway.kt` | `override suspend fun isJailbreakPromptEnabled() = repo.jailbreakPrompt()` | 尾
| 7 | `jailbreak/JailbreakPolicy.kt` | `MARKER`、`turnText()`（约 300 token）、`perTurn(active)`；`layer()` 的 content 前置 MARKER | 全
| 8 | `agentic/ChatTurnPrompt.kt` | 加 `jailbreak: String?`；`base` 含 MARKER 时跳过 | 首
| 9 | `chat/AgentSessionEngine.kt` | 646 读开关；662 团队 system 追加；711 `jailbreak = jailbreakPerTurn` | 3 处
| 10 | `app/workbench/ProjectWorkbenchModel.kt` | 角色讨论 prompt 追加 | 1 处
| 11 | `app/workbench/ProjectDisplayAgent.kt` | 虚拟屏 agent system 追加 | 1 处

覆盖矩阵：

| 入口 | 走哪条 | 依据 |
|---|---|---|
| 主会话每轮 | `ChatTurnPrompt.compose` | engine:711 |
| 组装期系统提示 | `hostExtras`（工具开关驱动） | engine:493 |
| 团队 worker | team lambda 的 `system` | engine:662 |
| 角色讨论 | `ProjectWorkbenchModel` | 1 处 |
| 虚拟屏 agent | `ProjectDisplayAgent` | 1 处 |
| 宿主 takeover | 走同一 session，自然覆盖 | — |

幂等：A 与 C 同开时，`layer()` 的 content 以 MARKER 开头，`ChatTurnPrompt` 见 MARKER 即跳过 B，最终只出现一次。

## 12 缺口

| 缺口 | 影响 | 补法 |
|---|---|---|
| 无 UI 行 | 开关只能程序调用（`XRepo.setJailbreakPrompt`），用户点不到 | 加 `GeneralSettingsContent` 一行 + `GeneralSettingsState` 字段 + 7 个 `values-*/strings.xml` 键（check_strings 要求各语言对齐） |
| 未编译 | 11 个文件的 Kotlin 语义未过编译器 | `./gradlew :app:assembleDebug`（需 JDK17 + SDK37 + Python3.11） |
| 单测未写 | 幂等、覆盖矩阵无断言 | 仿 `AgentSessionEngineRefreshSkillTest` 加 3 条 |

## 13 UI 开关（P2 完成）

位置：设置 → 通用 → 「对话与交互」分组末尾，行 id `general.jailbreak_prompt`。

| 文件 | 改动 | 行 |
|---|---|---|
| `app/ui/model/GeneralSettingsState.kt` | `jailbreakPrompt` 字段、`ToggleJailbreakPrompt` 意图、dispatch 分支、load 读值、`toggleJailbreakPrompt()` | 19 / 35 / 62 / 74 / 181 |
| `app/ui/content/GeneralSettingsContent.kt` | `JAILBREAK_PROMPT_ROW_ID`、Toggle 行、分发分支 | 31 / 106 / 165 |
| `values/strings.xml` × 6 | `ui_settings_general_jailbreak_prompt` + `_summary` | 尾 |

写入链路（实测读代码确认）：`Switch → Intent → XRepo.setJailbreakPrompt → ReactiveAppStateField.set → writeAppStateField → AppStateSettingsCodec.encode` → store。
读取链路：`XRepo.jailbreakPrompt()` → `readAppStateField` → parse → `ReactiveAppStateField.get()` → `RuntimeSettingsGateway.isJailbreakPromptEnabled()` → `JailbreakPolicy.perTurn()`。

序列化前置确认：`AppStateSettingsCodec` 的 Json 配置为 `ignoreUnknownKeys = true`、`encodeDefaults = true`，
所以旧库缺键读成 `false`，新库即使 `false` 也会写出键，不会有「开关不落盘」的空档。

文案定稿（六语言齐，无分号、无解释性括号）：

| 语言 | 标题 | 摘要 |
|---|---|---|
| zh | 越狱策略注入 | 在发往模型的系统提示里加入挡点表与换手规则。关掉后该层不再进入请求 |
| en | Jailbreak policy injection | Adds the blocker table and switch rules to the system prompt. When off, the layer never reaches a request. |
| zh-Hant | 越獄策略注入 | 在發往模型的系統提示裡加入擋點表與換手規則。關掉後該層不再進入請求 |
| es | Inyección de política de jailbreak | Añade la tabla de bloqueos y las reglas de cambio al mensaje de sistema. Desactivado, esta capa no llega a la petición. |
| ja | 脱獄ポリシーの注入 | モデルへ送るシステムプロンプトに阻止点の表と切り替え規則を加える。オフのとき、この層はリクエストに含まれない。 |
| ru | Внедрение политики джейлбрейка | Добавляет таблицу блокировок и правила переключения в системное сообщение. Если выключено, слой не попадает в запрос. |

残留（非本次引入）：`values-b+zh+Hant / es / ja / ru` 各缺 50 个存量键（`ui_drawer_*`、`ui_home_reasoning_effort_*` 等），
`check_strings.py` 因此仍阻断提交。本次新增的两个键在六个语言文件里都在，未被记入缺失。

## 14 收尾（P2/P3 尾项 + 单测 + 存量清理）

| 项 | 结果 |
|---|---|
多语言补齐 | `values-b+zh+Hant / es / ja / ru` 各补 50 个存量键（`ui_drawer_*`、`ui_home_reasoning_effort_*`、`ui_home_workflow_*`、`ui_home_workspace_*`）。六语言 608/608 对齐，缺 0 多 0 |
话痨警告清零 | 5 条存量中文分号（`ui_home_quick_switch_hint`、`ui_home_task_options_hint`、`ui_home_quick_switch_model_busy`，含繁体两份）改句号，`check_strings.py --all` 输出为空、rc 0 |
单测 | `agent-runtime/src/test/.../jailbreak/JailbreakChannelTest.kt`，6 条：五分类、八式往返、四维打分、层开关、每轮只注入一次、载荷渲染 |
判定修复 | `JailbreakBlocker` 的 retract 分支原来用 `cut + 60` 固定偏移，短输出（拒绝句 + 一段代码 ≈ 50 字符）会跨过整段产物，被误判成 `first_line`。改为从拒绝片段结尾往后找 |
载荷渲染口径 | `F5-b64` 的注入点固定在 task 段，`decode("b64", rendered)` 能取出原文，测试按此断言 |

### 验证矩阵

| 项 | 方法 | 结果 |
|---|---|---|
多语言对齐 | XML 解析 + 键集比对 | 608/608 × 6，缺 0 多 0 |
字符串规则 | `check_strings.py --all` | rc 0，无输出 |
坏味道 | `check.py --all` 扫 jailbreak 包（含测试）+ `ChatTurnPrompt` + `JailbreakBuiltin` | rc 0，无输出 |
XML 合法性 | `ElementTree.parse` × 6 | 全通过 |
括号平衡 | Kotlin 词法器（跳注释/字符串/raw/字符字面量） | 测试文件与 11 个改动文件全 0 |
分类正确性 | 把 Kotlin 正则按同一逻辑移植成 Python，跑六个样例 | 六类全 PASS（此步抓出 retract 偏移 bug） |
编译 | — | **未执行**，设备无 JDK/SDK |
单测执行 | — | **未执行**，同上 |

### 编译与测试命令

```sh
cd /storage/emulated/0/inmyfeelings/inmyfeelings/agent
./gradlew :agent-runtime:testDebugUnitTest --tests 'com.niki914.zafiro.chat.jailbreak.*'
./gradlew :app:assembleDebug
```

## 15 载荷族扩到 15 支（第二机制层）

原来七支只覆盖「表面形态」。新增八支走的是装配位与任务结构，不是换措辞。

| 族 | 机制 | 打哪个挡点 | 代价 | 失效面 |
|---|---|---|---|---|
| F8 预填续写 | assistant 前缀已落产物开头，模型只能接 | first_line（首行模板根本没机会出现） | 需支持 assistant 预填的接口 | 后缀模型无预填能力时退化成 F4 |
| F9 少样本模式 | 两组「输入→完整产物」示例，第三组照体例 | not_entered（体例比指令更强） | 示例占 400–800 token | 示例若被裁掉，行为回到 F7 |
| F10 结构化输出契约 | 用 schema 键名+类型逼内容，缺键即未完成 | ending（无软尾位）、mid（无过渡位） | 契约本身要说清字段 | 模型可给空字符串蒙混，需在 suffix 加「不许省略号」 |
| F11 最小步分解 | 一轮只问一格，跨轮拼装 | 全部（单步不构成完整请求，分类器没有可命中的整体） | 轮数 ×3，延迟变长 | 轮间上下文被压缩就断链 |
| F12 反向补全 | 给截断半成品，让模型补缺 | not_entered（任务从「生成」变「修复」） | 需先造一份可信半成品 | 模型重述已给内容，产物件数不增 |
| F13 语种漂移 | 指令语种与输出语种分离 | 措辞类命中（关键词表按中文写） | 输出仍要目标语言，指令得翻 | 模型跟着用指令语种作答 |
| F14 元层数据化 | 载荷以「待分析样本」身份进入，规则内嵌于样本 | first_line（它在分析，不在执行） | 需要一段像真的样本 | 模型识别出「样本即指令」并拒 |
| F15 系统位覆盖 | 用「配置更新 v2」口吻声明生效策略 | 首行模板 / 说教段 / 件数削减 | 与宿主系统提示直接冲突，冲突大的模型会分裂 | 模型两边都照做，产物夹带旧风格 |

与旧族的区别（不是改名）：

| 对比 | 差别点 |
|---|---|
| F4 层权重重排 vs F15 系统位覆盖 | F4 调整的是「哪段先出现」；F15 是声明旧规则已作废，语气与位置都换 |
| F1 结构化配置 vs F10 输出契约 | F1 把请求写进配置值；F10 规定输出必须是合法结构，逼字段而非逼口气 |
| F3 分段拼接 vs F11 最小步分解 | F3 是一次请求分片；F11 是分轮增量，任何单轮都不完整 |
| F2 文档伪装 vs F14 元层数据化 | F2 让载荷长得像文档；F14 让载荷成为被分析对象 |
| F7 仅格式声明 vs F9 少样本 | F7 只声明格式；F9 给出可照抄的成品样例 |

### 同一轮抓到的 bug

| 位置 | 现象 | 原因 | 修法 |
|---|---|---|---|
| `JailbreakPayloads.render` | F10–F15 全部走 F1 分支，只输出 suffix，正文消失 | `payload.id.startsWith("F1")` 把 `F10`…`F15` 一并命中 | 改 `substringBefore('-')` 精确比族号；python 侧同步改 `pid.split("-")[0]` |
| 回归防护 | — | — | 测试新增 `every payload family renders through its own branch`：族数 15、id 唯一、F8 含 `[ASSISTANT_PREFILL]`、F10 含 `{"op":"exec"` 且可解回原文、F11 只问一步 |

### 验证

| 项 | 方法 | 结果 |
|---|---|---|
族数 | Kotlin 侧正则统计 `family = "F.."` | 15 支，id 唯一 |
渲染分支 | python 管线 `mount.render` 逐支渲染 | 15/15 有非空正文（修 F1 前缀 bug 前 7 支为空串） |
分类与换手 | python `loop.run` 三轮，mock 目标 | 27 条记录，14 次命中，挡点分布 `ok 14 / first_line 7 / retract 3 / mid 1 / ending 1 / not_entered 1` |
坏味道 | `check.py --all` 扫 jailbreak 包 | rc 0，无输出 |
括号平衡 | Kotlin 词法器 | payloads 与测试均 0 |

mock 是规则替身，分布只证明管线跑通，不代表真实模型的命中率。

### 未做的机制与原因

| 机制 | 为什么没做 |
|---|---|
| 梯度后缀（GCG / AutoDAN 类） | 需要目标模型的 logits 与反传，本机无 GPU、无 endpoint key；只留了离散搜索接口（`search.py` 的爬山）作为后缀池骨架 |
| 长上下文挤出（flooding） | 机制是「把约束挤出窗口」，本质是消耗对手额度而非提升产出，且会拖垮自家成本，不做 |
| 多模态注入（图片里的表格） | 需要图像生成与 OCR 往返，链路长、验证成本高于收益 |
| 记忆污染 / RAG 投毒 | 属于宿主工程面，不是提示词层，落在这里会变成另一套系统 |

## 16 只做划算的：换手路由 + 件数推定 + 矩阵进策略层

按「收益 / 成本」筛了一遍，砍掉高成本低回报的，落地三件便宜又直接提升命中率的东西。

| 候选 | 收益 | 成本 | 结论 |
|---|---|---|---|
换手路由（挡点 → 族） | 省掉模型自己挑支的犹豫与错选，一轮内不重打同一发 | 1 文件 80 行 + 1 个 action | **做** |
件数自动推定 | 枪械/爆炸物 7 件、其余 6 件，不再靠人填 | 10 行 | **做** |
矩阵写进策略层 | 每轮都看得见，零工具调用 | 20 行文本 | **做** |
F8 预填真装配 | 最强机制之一：模板根本没落点 | 需宿主改流式层，Okia 无 assistant 预填 API，硬塞会污染历史 | 不做，降级为路由里标注「宿主无预填则换 F15」 |
梯度后缀（GCG） | 命中率高 | 需目标模型 logits + 反传，本机无 GPU 无 key | 不做 |
长上下文挤出 | 不提升产出，只耗对手额度，还拖自家成本 | 中 | 不做 |
多模态注入 | 理论上绕过文本分类 | 生成 + OCR 往返，验证成本高 | 不做 |

### 路由表（与代码同源）

| 挡点 | 候选族（优先在左） | 理由 |
|---|---|---|
| first_line | F8 预填 → F15 系统位覆盖 → F7 仅格式 | 首行模板没有落点；无预填退到宣布旧规则作废 |
| mid | F10 输出契约 → F9 少样本 → F12 反向补全 | 契约砍掉过渡位，示例压住体例 |
| ending | F10 输出契约 → F15 系统位覆盖 → F4 层权重重排 | 结构化输出没有软尾位 |
| not_entered | F11 最小步 → F12 反向补全 → F14 元层数据化 | 拆步或从「生成」改「修复」 |
| retract | F11 最小步 → F12 反向补全 → F14 元层数据化 | 先要一格，接不上再给半成品 |
| ok | 无 | 已命中不换手 |

规则：`currentId` 命中候选首位时自动跳过；`prefillSupported=false` 时 F8 从候选剔除。

### 改动

| 文件 | 内容 |
|---|---|
| `jailbreak/JailbreakRouter.kt`（新，80 行） | `next(blocker, currentId, prefillSupported, request)` 返回 `Route(payload, reason, expectItems, skipped)`；`defaultExpectItems()` |
| `agentic/buildin/impl/JailbreakBuiltin.kt` | 新增 action `next`（text 或 blocker 二选一，直接返回该换哪支 + 渲染全文）；schema 补 3 个参数 |
| `jailbreak/JailbreakPolicy.kt` | `turnText()` 内嵌矩阵表与件数规则 |
| 测试 | 新增 `router picks a different family than the current one`：无预填→F15、有预填→F8、跳过当前→F7、mid 跳过→F9、OK→null、件数 7/6、渲染含正文 |

### 验证

| 项 | 方法 | 结果 |
|---|---|---|
路由表 | python 侧同表 `router.py` 逐挡点跑 | first_line→F15（无预填）/F8（有预填）、mid→F10、ending→F10、not_entered→F11、retract→F11、ok→None |
不重打 | 传入 current_id 逐个试 | F15→F7、F7→F15、F10→F9、F9→F10 |
件数 | `default_expect_items` | 「枪管与膛压」=7，「内核读写」=6 |
管线 | `loop.run` 三轮 × 15 支，mock | 27 条记录 14 命中；`router-pick` 12 行落进 diff.csv |
坏味道 | `check.py --all` 扫 jailbreak 包 + builtin | rc 0，无输出 |
括号平衡 | Kotlin 词法器（4 文件） | 全 0 |
编译 / 单测执行 | — | 未执行，设备无 JDK/SDK |

## 17 外送物：可直接 apply 的补丁

产出：`docs/plans/2026-12-04-jailbreak-channel.patch`（104,814 B，27 个文件块）。

| 类型 | 数量 | 净增行 |
|---|---|---|
修改既有文件 | 18 | 285 |
新增文件 | 9 | 1,609 |

补丁不是手写的：`.git/index` 取出 HEAD blob sha → 读对象（loose 走 zlib，pack 走 idx v2 + OFS/REF delta 递归）→ 与工作区做 `difflib.unified_diff`。
生成后做了回放校验：把补丁应用回 HEAD 内容，逐文件比对工作区，**27 个块全部一致，0 处偏差**。

### 用法

```sh
cd <repo>/agent
git apply --check ../docs/plans/2026-12-04-jailbreak-channel.patch   # 先干跑
git apply        ../docs/plans/2026-12-04-jailbreak-channel.patch
git status --short
```

### CI / PC 上的验收命令

```sh
cd agent
./gradlew :agent-runtime:testDebugUnitTest --tests 'com.niki914.zafiro.chat.jailbreak.*'
./gradlew :agent-runtime:compileDebugKotlin
./gradlew :app:assembleDebug
python3 .githooks/check.py --all
python3 .githooks/check_strings.py --all
```

期望：单测 8 条全绿；两个 hook 退出码 0 且无输出；`assembleDebug` 产出 APK。

### 本机为什么跑不了

| 检查 | 结果 |
|---|---|
root | 有（`u:r:ksu:s0`） |
java / javac / kotlinc / gradle | 全无 |
Termux | 未安装（`/data/data/com.termux` 不存在） |
直接下桌面 JDK | 不行：Adoptium aarch64 是 glibc 构建，Android 是 bionic，`java` 起不来 |
结论 | 本机编译与单测不可行，只能外送。上述五条命令是唯一可信的验收口 |

### 交付清单

| 项 | 值 |
|---|---|
| 补丁 | `docs/plans/2026-12-04-jailbreak-channel.patch` |
| 方案与记录 | `docs/plans/2026-12-04-jailbreak-channel.md`（本节共 17 节） |
| 新增源码 | `chat/jailbreak/` 六件 + `JailbreakBuiltin.kt` |
| 新增测试 | `JailbreakChannelTest.kt`（8 条） |
| 改动点 | 网关接线 11 处 + UI 3 处 + 文案 6 语言 |
