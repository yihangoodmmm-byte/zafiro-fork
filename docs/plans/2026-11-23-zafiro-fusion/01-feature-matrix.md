# 功能移植矩阵

本表是总范围台账。全部条目当前状态均为“规划”，没有任何条目可因存在源文件而标记完成。

**方式说明：** 移植=保留算法/语义并更换 Zafiro 接线；合并=扩展现有能力；重建=目标架构重新实现；适配=通过明确协议调用原实现。

## A. DSH 平台与设备控制

| ID | 功能 | 来源符号/子系统 | Zafiro 目标 | 阶段 | 方法 | 必须交付的结果 |
|---|---|---|---|---|---|---|
| D01 | 统一设备能力发现 | DeviceControlService / nativecontrol/NativePlatformFacts | platform/control | P1/P2 | 重写适配 | 能力列表带来源、代次、unknown/degraded；工具与设置同源 |
| D02 | 真实屏 UI 树与节点操作 | DeviceControlService / NativeA11yExecution | platform/control | P2 | 合并现有实现 | 观察、详情、点击、长按、输入、滚动、系统动作全部经统一调度 |
| D03 | 真实屏截图与局部截图 | NativeShizukuCapture / NativeImageResult | platform/control + artifact store | P2 | 移植平台原语 | 图片字节、尺寸、旋转与目标一致；不返回无权读取的私有路径 |
| D04 | Shizuku 生命周期与能力探针 | ShizukuTransport / ShizukuBindState / UserService | 既有 permission + control | P2 | 合并 | 断连撤回能力、连接代次隔离、限时失败；不复制第二套授权中心 |
| D05 | Root 独立授权与维护 | RootAccess / RootExecutionFence / OwnershipRepairCore | permission + runtime maintenance | P2/P8 | 选择性移植 | 明确 UID 与授权；维护与执行互斥；回执不伪造终止 |
| D06 | 屏幕范围与执行点校验 | ScreenScope / ShellOps / ControlProtocol | platform/control policy | P2 | 移植语义 | 虚拟/真实/全部范围作用于所有入口；不依赖提示词实现授权 |
| D07 | 虚拟屏创建与销毁 | VdisplayController / VirtualDisplayProbe | platform/control/display | P2 | 解耦后移植 | 创建、释放、分配代次、会话属主、容量；销毁不回落 display 0 |
| D08 | 虚拟屏启动应用与输入 | ShizukuUserService / VdisplayController | platform/control/display | P2 | 适配 | 应用真实落在目标屏；文本/按键/手势与截图同目标 |
| D09 | 虚拟屏实时查看与人工接管 | VdisplayHost / NativeVdisplayExecution | workbench/display | P2/P6 | Compose 宿主重建 | Surface 租约、横竖屏、隐藏与恢复；人工接管期间 Agent 停派发 |
| D10 | 多屏资源注册与空闲回收 | screenRegistry / display owner / idle reclaim | tasks resource leases | P1/P2 | 扩展 | 首批 1 虚拟屏；N 屏需额外容量/厂商验证，不把提高常量当实现 |
| D11 | 控制审计与结果未知 | ControlAudit / NativeControlCore lifecycle | operation journal | P1/P2 | 契约重建 | received/dispatch/result 区分；unknown 不重放；关联 task/turn/op |
| D12 | Rust 控制内核 | native/phone-control-core | native/control-core | P0/P2 | 技术验证后移植 | 先核实生产接线和 JNI/真实动作；不能依 README 旧结论直接切换 |

## B. DSH AI 浏览器

| ID | 功能 | 来源符号/子系统 | Zafiro 目标 | 阶段 | 方法 | 必须交付的结果 |
|---|---|---|---|---|---|---|
| B01 | 浏览器能力档位 | BrowserIsolationTier / WebViewShim / facts.ts | platform/browser | P3 | 适配 | feature 实测；档位反映功能与隔离粒度，缺失原因可见 |
| B02 | 多标签与会话归属 | BrowserHost / BrowserTabReuse | BrowserService | P3 | 解耦 | 创建/列表/选择/关闭；模型执行 tab 与人工展示 tab 分离 |
| B03 | DOM/ARIA 观察与引用 | BrowserHost snapshot/action scripts | BrowserService + tool adapters | P3 | 提取脚本与重构 | refs 绑定 session/tab/pageGeneration；失效引用在动作前拒绝 |
| B04 | 点击/输入/按键/滚动 | BrowserHost browserInput | BrowserActionDispatcher | P3 | 移植语义 | 文本替换/追加、禁用元素、隐藏元素、DOM 变更失败均可测 |
| B05 | 导航与历史 | browserOpen / back / forward / reload | BrowserService | P3 | 适配 | 导航变更递增代次；重定向/下载/弹窗由策略管理 |
| B06 | 页面文本/等待/截图 | getText / wait / browserShot | BrowserObservationService | P3 | 移植 | 有界文本、真实超时、图像工件可用、截图缓存有配额 |
| B07 | 视口与身份档 | BrowserTabResources / UserAgentMetadata | BrowserProfiles | P3 | 适配 | 几何/触摸/截图同坐标；UA 串与 UA-CH 的支持分别报告 |
| B08 | Cookie/Storage 隔离 | BrowserHostProfile / BrowserProcessService | BrowserIsolationPolicy | P0/P3 | 分能力实现 | 多 Profile 与共享后缀进程不同档；不碰默认控制台认证数据 |
| B09 | 网页请求与桥边界 | BrowserHostNavigationPolicy / OriginGuard | BrowserPolicy | P3 | 移植并参数化 | 外网内容无原生桥；本地服务来源有精确许可；不靠 CSS 隐藏权限 |
| B10 | 原生浏览器工作台 | DSH sidebar browser | workbench/browser Compose | P3/P6 | 重建 UI | 可见页面与工具目标均有标识；可暂停/接管/恢复；支持平板 |

## C. DSH Bionic/Node/Linux 与终端

| ID | 功能 | 来源符号/子系统 | Zafiro 目标 | 阶段 | 方法 | 必须交付的结果 |
|---|---|---|---|---|---|---|
| R01 | 运行环境目录与资产清单 | EngineManager / snapshot-config | RuntimeAssetService | P0/P4 | 拆分移植 | 包名无硬编码，ABI/API/摘要/大小/版本可追溯 |
| R02 | 内嵌 Termux/Bionic 工具链 | dsh-shell-termux / source-build | libterm-backend-termux | P4 | 重新构建与打包 | 真实执行 bash/node/git/python 等已声明工具；不依赖另装 App |
| R03 | PTY 与交互终端 | ConsolePty / ConsoleSession / console-pty | libterm PTY adapter + terminal UI | P4 | 复用现有接口 | 输入输出/信号/resize/UTF-8/EOF；前后台状态连续 |
| R04 | 异步作业与输出游标 | subprocess/tool jobs / console batching | TaskService JobService | P1/P4 | 统一重建 | 长任务不被工具超时误杀；exitCode/signal/output cursor 正确 |
| R05 | 环境事实与配方 | android_toolchain_status / android_env_recipe | RuntimeService + settings | P4 | 重写适配 | 输出包列表/路径/身份，不导出密钥，不把默认值当事实 |
| R06 | Debian 资产下载解压 | LinuxAssetPrepare / Extractor / RootfsBlocks | RuntimeInstaller | P5 | 移植算法与构建 | 续传、摘要、空间、取消、异常归档、断电恢复可测 |
| R07 | glibc loader 与 Android 兼容 | bionilux / LinuxRootfsVerifier / ldconfig helper | native/runtime helpers | P0/P5 | 高风险验证 | Zafiro 包内 rootfs prepare 与缓存生成成功；Bad system call 有证据定位 |
| R08 | Linux 执行与持久会话 | linux-environment / linux-terminal | libterm-backend-linux | P5 | 重写控制面 | cwd/export 持久、环境可辨、身份不混、作业取消可证 |
| R09 | JDK/SDK/Gradle 等开发链 | Linux runtime package recipes | environment profiles | P5 | 按版本固定 | 在 glibc 环境真实构建项目并生成可读取工件；平台二进制兼容实测 |
| R10 | 环境安装/升级/卸载事务 | SnapshotTransaction / bootstrap rollback | RuntimeInstaller + recovery | P4/P5/P8 | 移植语义 | staging/active/previous 清晰；旧环境在健康确认前保留；不覆盖会话 |
| R11 | 运行时进程监督与启动诊断 | EngineService / EngineStartFlow / Probe | RuntimeSupervisor | P4/P6 | 拆分 | 只处理自己拥有的进程；启动失败分类、退避、熔断、显式重试 |
| R12 | 运行时缓存与存储管理 | runtime-cache / ShotCachePolicy | StorageMaintenance | P4/P8 | 适配 | 白名单清理与预估；用户文件/密钥/活动作业不在自动清理面 |

## D. DSH Harness、插件与模型生态

| ID | 功能 | 来源符号/子系统 | Zafiro 目标 | 阶段 | 方法 | 必须交付的结果 |
|---|---|---|---|---|---|---|
| H01 | 完整 Harness 进程与版本链 | engine-overlay / source-build / EngineManager | integrations/harness | P7 | 固定版本嵌入 | 正式来源与构建可复现；与当前安装 DSH 目录不共享写入 |
| H02 | 原生会话入口与事件投影 | DSH session/event APIs | HarnessSessionAdapter | P7 | 协议适配 | 顺序、工具配对、附件、分支、停止、断线恢复不丢语义 |
| H03 | 受信任完整引擎工作台 | dsh-host-web-compat / client-ui-responsive | HarnessConsoleHost | P7 | 嵌入受信任 WebView | 独立 origin/profile、认证、返回与附件；不替换原生首页 |
| H04 | Zafiro 能力代理插件 | dsh-android-* tools/bridge | zafiro-harness-platform adapter | P7 | 重写桥接 | Harness 调用统一 Kotlin 能力，避免双注册和独立设备状态 |
| H05 | 插件安装/启停/详情/配置 | PluginMounts / PluginManagement / marketplace | ExtensionService + native UI | P7/P8 | 重建原生管理 | 版本/依赖/配置 schema/只读原因可见；更新失败旧版可用 |
| H06 | DSH 插件生态兼容 | Cordis + pinned DSH services | 完整 Harness 内 | P7 | 真实宿主运行 | 逐插件测试声明版本与真实功能；不承诺任意上游版本兼容 |
| H07 | 轻量 Node 扩展 | Node runtime + plugin lifecycle ideas | Zafiro extension host | P7 | 独立 API | 小型 JSON-RPC 协议；能力最小化；不冒充 DSH plugin ABI |
| H08 | 订阅模型/OAuth/账号 | vendor/dsh-plugin-subscriptions | provider integration + credential vault | P11 | 适配或宿主代理 | 真实登录/刷新/登出/账号选择/错误与额度；不复制现有凭据 |
| H09 | 模型能力与推理档 | provider catalog / capabilities | existing model settings | P7/P11 | 合并 | 模型来源/上下文/视觉/工具/effort 来自真实能力，无名称猜测 |
| H10 | 生成图像/视频/X 搜索 | subscriptions provider tools | artifact/provider adapters | P11 | 协议适配 | 真实账号任务与工件引用、异步取消、源图编辑不丢引用 |
| H11 | Skills/插件索引管理 | dshmarketplace / Zafiro SkillApi | existing skills + ExtensionService | P7 | 扩展 | 列表/导入/启停/依赖/来源；目录存在不等于安装 |
| H12 | 消息级撤回与配置保存点 | vendor/dsh-undo-savepoint | SavepointService | P8 | 重用纯核或重建 | 文件变更冲突检测、配置与插件回退、导出脱敏；不假称可撤销外部操作 |

## E. DSH 交互、恢复与应用管理

| ID | 功能 | 来源符号/子系统 | Zafiro 目标 | 阶段 | 方法 | 必须交付的结果 |
|---|---|---|---|---|---|---|
| U01 | 工作区/文件/工件 | DSH files panels + existing FilesService | business/workspace + workbench | P1/P3/P6 | 原生重建 | 文件/目录/预览/编辑/下载/工件与会话绑定 |
| U02 | 外部文件/分享来件 | FileIncoming / FileExternalBridge | FilesService incoming queue | P6 | 合并 | ACTION_SEND/VIEW、多附件、大小边界、会话定向、取消不重复发送 |
| U03 | 悬浮输入/历史/工具/回答 | OverlayV2 / Composer / Panel | existing floatingball MVI | P6 | 选择性移植 | 同一任务状态、草稿隔离、IME、旋转、取件与停止 |
| U04 | 通知回复/审批/报告 | NotifyCenter / NotifyStore / SuppressQueue | existing notification services | P6 | 合并 | 首个有效答复结算，晚到回复失效；后台报告不刷屏 |
| U05 | 后台恢复与开机策略 | WatchdogV2 / BootReceiver | TaskRecovery + runtime supervisor | P6 | 重写服务策略 | 按 Android 版本/权限恢复；强停/系统限制有状态，不无限拉起 |
| U06 | 安全模式与故障扩展隔离 | UndoGate / PluginOfflinePanel | RecoveryService | P8 | 独立于 Node 实现 | 引擎坏仍能开原生管理、禁用可疑扩展、恢复已知健康版本 |
| U07 | 原生修复入口 | RepairActivity / RepairModelClient | Zafiro recovery mode | P8 | 合并现有 Agent 能力 | 离线确定性修复不依赖模型；可选原生修复对话不依赖 Harness |
| U08 | 诊断包与日志脱敏 | LogShare / Sanitizer / BootPhaseTrace | DiagnosticsService | P8 | 移植算法 | 失败码/阶段/版本/日志白名单；无密钥/Cookie/私有会话泄漏 |
| U09 | APK 更新与资产校验 | UpdateChecker / ApkArtifactCheck | UpdateService | P8/P12 | 适配 | Zafiro 版本与证书/ABI/摘要；网络失败不报最新；安装器独立结果 |
| U10 | 启动管理与个性化 | SplashPolicy / AppLanguage / management | native settings | P11 | 选择性重建 | 可选启动媒体、主题、动画与默认环境；不遮住恢复入口 |

## F. 其他源码的完整增量

| ID | 功能 | 来源符号/子系统 | Zafiro 目标 | 阶段 | 方法 | 必须交付的结果 |
|---|---|---|---|---|---|---|
| F01 | 持久自动化 | DroidBridge automation_engine/scheduler | business/automation | P9 | 契约移植 | RRULE/间隔/事件；序列/分支/重复/等待；运行可取消 |
| F02 | 任务控制与执行状态 | DroidBridge task_control | TaskService | P1/P9 | 合并 | 任务列表/查看/取消，自动化和 Agent 一致 |
| F03 | MCP 外部服务与隧道 | DroidBridge MCP/tunnel + Zafiro McpService | existing MCP + tunnel adapter | P9 | 扩展 | 真实协议兼容；外部客户端与本机工具相同权限；隧道服务需当前可用性验证 |
| F04 | 文件与网络诊断 | DroidBridge filesystem/network | Workspace/Diagnostics tools | P9 | 选择性适配 | DNS/TCP/TLS、文件操作有界；Root 网络功能单列显式能力和设备测试 |
| F05 | 外部 Android/iOS 设备 | mobile-mcp AndroidRobot / Robot / iOS | RemoteDeviceAdapter | P9 | 协议适配 | Android ADB 通道；iOS 通过远端受支持宿主，不声称 Android 本机能跑 Xcode |
| F06 | 设备租约/视觉专用 Agent | OpenGUI independent plugin | TaskService + VisualExecutor | P9/P10 | 迁移语义 | 同一设备串行租约、人工让出、停止、截图链路一致 |
| F07 | 视觉任务图/结果验证 | OpenGUI graph + mobile-use hierarchy | native planner/executor/verifier | P10 | 分层重建 | 计划/观察/操作/验证/有限反思/完成；不并存四套 AgentLoop |
| F08 | 反思与轨迹评测 | mobile-use reflectors/benchmark | EvaluationHarness | P10/P12 | 离线评测适配 | 固定任务/模型版本/工具预算/成功标准，记录真实调用与轨迹 |
| F09 | 原生动作计划与联系人 | OpenDroid AgentLoop/ActionDispatcher | Planner + AndroidActionCatalog | P10 | 选择性移植 | 动作契约、参数补齐、结果核验；敏感值不混进全局记忆 |
| F10 | 端侧模型管理 | OpenDroid LiteRT-LM registry/download | LocalModelService | P10 | 适配验证 | 下载/续传/摘要/导入/加载；真实设备内存与推理验证 |
| F11 | 角色与角色工作区 | MobileClaw Role/AgentRuntime | business/roles | P10 | 数据映射与重建 | 角色模型/提示词/工具/记忆/文件边界持久 |
| F12 | 团队与多 Agent 协作 | MobileClaw roles/groups + Zafiro AgentManager | TeamTaskCoordinator | P10 | 扩展现有多实例 | 共享任务板/依赖/并发预算；子任务结果可追溯 |
| F13 | 群聊与游戏 | MobileClaw GroupGameDirector/Runtime/Visibility | roles/group-games | P10 | 解耦移植 | 发言/投票/隐藏行动/出局/阶段推进；各角色只读可见上下文 |
| F14 | MiniAPP | MobileClaw app_manager/Javet plans | features/miniapps | P11 | 真实依赖核对后实现 | 创建/编辑/运行/更新/日志/能力授权/导出/卸载；不把计划中的 Javet 当成已有实现 |
| F15 | 原生 AI Page | MobileClaw AiPageRuntime | native schema renderer | P11 | Schema 驱动重建 | 声明组件与窄动作；不加载未经签名的任意 DEX 作为默认路线 |
| F16 | Skill 与专业 Agent 资源 | agents / skills / superpowers | curated content catalog | P7/P10 | 选择与适配 | 内容清单、运行依赖、工具映射、版本与许可证；不全量注入上下文 |


## G. DSH 编程与知识工作

| ID | 功能 | 来源符号/子系统 | Zafiro 目标 | 阶段 | 方法 | 必须交付的结果 |
|---|---|---|---|---|---|---|
| G01 | 计划模式与执行确认 | dsh-plan-mode / dsh-tool-todo | agent-runtime/planning | P7 | 适配 | 计划产物可审阅、可修改、执行前校验差异 |
| G02 | 长期目标与轮次驱动 | dsh-goal / dsh-goal-round-driver / dsh-tool-goal | business/tasks/goal | P7 | 适配 | 目标跨轮持续、可暂停、可完成、超轮次有终态 |
| G03 | 会话检索与历史查询 | dsh-session-query / dsh-experimental-session-search / dsh-tool-session-query | business/workspace/search | P7 | 重建原生检索 | 跨会话全文/时间/标签检索，结果带来源与片段 |
| G04 | 会话标题自动生成 | dsh-session-title 系列 | app/conversation | P7 | 适配 | 标题来自真实内容，可手动覆盖，失败回退首句 |
| G05 | 会话统计与 token 记账 | dsh-session-stats / dsh-session-telemetry | business/usage | P7 | 适配 | 按会话/模型/工具统计，未知不记 0 |
| G06 | 子代理派生与并行 | dsh-subagent / spawn / fork / tool-subagent-control | business/agent/subagent | P7 | 适配 | 子任务独立上下文、可取消、结果回传有引用 |
| G07 | 跨 CLI 子代理 | dsh-subagent-codex / dsh-subagent-claude-code / acp | integrations/subagent | P9 | 适配 | 真实 CLI 存在才启用，平台二进制不支持时明确拒绝 |
| G08 | 程序化工具调用 | dsh-ptc-runtime / ptc-runtime-node / tool-executor-ptc | agent-runtime/code-mode | P7 | 适配 | 批量调用、局部错误隔离、取消透传 |
| G09 | 持久 shell 会话 | dsh-tool-bash-persistent / tool-pwsh-persistent | libterm 增强 | P4 | 合并 | 跨调用保留 cwd/env，进程组可取消 |
| G10 | 后台作业与输出游标 | dsh-tool-jobs / dsh-client-ui-jobs | business/tasks/jobs | P4 | 适配 | 长任务转后台、增量读取、退出码 |
| G11 | 文件搜索与补丁编辑 | dsh-tool-fs / fs-search / str-replace-editor / fs-patch | agent-runtime/tools/fs | P7 | 合并 | 精确替换、失败不改文件、搜索有界 |
| G12 | LSP 代码智能 | dsh-tool-lsp | integrations/lsp | P9 | 新增设计 | 诊断/定义/引用；无语言服务器时明确不可用 |
| G13 | Office 文档读写 | dsh-tool-office / MobileClaw office_document_builder | agent-runtime/tools/office | P9 | 合并 | 真实生成 docx/xlsx/pptx/pdf，可打开验证 |
| G14 | 交付物展示与文件引用 | dsh-tool-present / deliverable-file-references | app/deliverables | P9 | 重建 | 交付物卡片、可打开、可定位来源 |
| G15 | 工作树隔离开发 | dsh-experimental-worktree / tool-worktree | business/workspace/worktree | P9 | 适配 | 每任务独立工作树，合并冲突可见 |
| G16 | Hooks 兼容 | dsh-hook-protocol / hooks-claude-code / hooks-codex | integrations/hooks | P9 | 适配 | 前置/后置钩子、超时、失败策略显式 |
| G17 | 命令系统 | dsh-commands / cmdline / command-* | app/commands | P7 | 重建 | 斜杠命令注册、参数提示、可发现 |
| G18 | 压缩策略与剪枝 | dsh-compaction / basic / tool-result-pruner | agent-runtime/compaction | P7 | 合并 | 压缩有阈值、可回看原文、不丢工具配对 |
| G19 | 图像卸载与多模态压缩 | dsh-compaction-image-offload | agent-runtime/compaction | P7 | 适配 | 大图落工件、上下文只留引用 |
| G20 | 自动评审 | dsh-experimental-auto-review | business/review | P10 | 适配 | 评审意见可执行、可忽略、不阻断默认流程 |
| G21 | 轨迹与时间线 | dsh-client-ui-trajectory / session-turn-outline | app/timeline | P9 | 重建 | 按轮次查看思考、工具、产物 |
| G22 | 实时共享会话 | dsh-experimental-liveshare / protocol | integrations/liveshare | P11 | 新增设计 | 双端同步有冲突规则；默认关闭 |
| G23 | 语音输入与转写 | dsh-experimental-speech-to-text / sensevoice / voice-input | app/voice | P11 | 适配 | 真实转写、可编辑、安静环境误识别可改 |
| G24 | 思考链展示与翻译 | dsh-experimental-cot-translation / translator | app/chat | P11 | 适配 | 原文与译文分离，不篡改模型输出 |

## M. 移动端 OS 与生活能力

| ID | 功能 | 来源符号/子系统 | Zafiro 目标 | 阶段 | 方法 | 必须交付的结果 |
|---|---|---|---|---|---|---|
| M01 | 联系人消歧 | OpenDroid VERIFY_CONTACT / ActionAutoMapper | platform/control/contacts | P9 | 移植 | 多候选要求选择，不默认取第一个 |
| M02 | 通讯动作 | OpenDroid MAKE_CALL/SEND_SMS/SEND_EMAIL/SEND_WHATSAPP/SEND_TELEGRAM | platform/control/comms | P9 | 适配 | 真实发送或明确不可用，发送结果不可伪造 |
| M03 | 日程与提醒 | OpenDroid CalendarActions 系列 | platform/control/calendar | P9 | 适配 | 真实写入系统日历/闹钟，权限缺失明确 |
| M04 | 通知读取与自动回复 | OpenDroid NotificationActions / NotificationIntelligence | business/notification/intel | P9 | 适配 | 通知内容本地处理，自动回复需显式规则 |
| M05 | 媒体与音量控制 | OpenDroid MediaActions | platform/control/media | P9 | 适配 | 真实播放状态回读，失败不报成功 |
| M06 | 相机与录屏 | OpenDroid TAKE_PHOTO/RECORD_VIDEO/RECORD_SCREEN | platform/control/capture | P9 | 重建 | 真实文件产出；源仓 RECORD_SCREEN 为模拟实现，必须重做 |
| M07 | 外部 App 深链与智能家居 | OpenDroid SmartHomeActions / Intent 深链 | platform/control/deeplink | P9 | 重建 | 源仓智能家居实为搜索意图，不可当真实控制；改为可验证深链 |
| M08 | 出行/航班/快递查询 | OpenDroid TransportActions | integrations/services | P9 | 适配 | 外部服务真实返回或明确失败 |
| M09 | 点餐购物 | OpenDroid FoodShoppingActions | integrations/services | P9 | 适配 | 下单类默认停在确认页，不自动支付 |
| M10 | 金融与支付 | OpenDroid FinanceActions | platform/control/payment | P10 | 受限适配 | 支付必须人工确认；不可观测结果标 unknown |
| M11 | 社交平台发布 | OpenDroid SocialManager 与适配器 | integrations/social | P10 | 适配 | 真实 API 或明确不支持；sandbox 模拟不得混入生产 |
| M12 | 系统设置 | OpenDroid SystemActions | platform/control/settings | P9 | 适配 | 亮度/蓝牙/DND/壁纸等真实生效，受限项给系统页入口 |
| M13 | 应用管理 | OpenDroid LIST/CLOSE/INSTALL / Zafiro FindInstalledApps | business/application | P9 | 合并 | 安装/卸载/冻结有确认，权限不足明确 |
| M14 | 文件批量操作 | OpenDroid LIST/COPY/MOVE/ZIP/UNZIP | business/workspace/files | P9 | 适配 | 有界、可取消、不覆盖同名 |
| M15 | 剪贴板/分享/投屏 | MobileClaw clipboard / DSH file-open | platform/control/share | P9 | 合并 | 敏感剪贴板提示，分享目标显式 |
| M16 | 硬件与传感器信息 | OpenDroid CHECK_HARDWARE / GET_SYSTEM_INFO | platform/control/deviceinfo | P9 | 适配 | 只读事实，不推断能力 |
| M17 | 宏录制与回放 | OpenDroid MacroActions | business/automation/macro | P9 | 适配 | 录制步骤可编辑，回放失败停在该步 |
| M18 | 习惯检测与例行建议 | OpenDroid RoutineActions | business/automation/routine | P10 | 适配 | 建议需用户批准，不自动执行 |
| M19 | 个人知识图谱 | OpenDroid 四级记忆与知识图谱 | business/memory/graph | P10 | 适配 | 节点关系可查，敏感层加密 |
| M20 | 敏感信息保险库 | OpenDroid SensitiveMemoryStore | business/security/vault | P10 | 适配 | 加密存储，默认不进提示词 |
| M21 | 用户档案与偏好 | OpenDroid UPDATE_PREFERENCE / MobileClaw user_profile | business/profile | P9 | 合并 | 显式偏好优先于推断 |
| M22 | 语音唤醒 | OpenDroid WakeWordDetector（实为系统语音识别复用） | app/voice/wake | P11 | 重建 | 真实离线唤醒或明确标注依赖在线识别 |
| M23 | 语音播报 | OpenDroid TextToSpeechEngine | app/voice/tts | P11 | 适配 | 可打断、可静音、语言与语音质量可选 |
| M24 | 多语言与本地化 | DSH AppLanguage / Zafiro 资源体系 | app/i18n | P11 | 合并 | 中英完整，术语一致，不硬编码 |

## I. 内容、角色与生成生态

| ID | 功能 | 来源符号/子系统 | Zafiro 目标 | 阶段 | 方法 | 必须交付的结果 |
|---|---|---|---|---|---|---|
| I01 | 角色档案与角色卡 | MobileClaw RoleManager / RoleProfile | business/roles | P10 | 扩展 T30 | 角色卡导入导出、版本、来源 |
| I02 | 角色记忆与关系 | MobileClaw RoleMemoryScope / TownBuilder | business/roles/memory | P10 | 扩展 | 角色间关系与记忆分离 |
| I03 | 群聊与多角色对话 | MobileClaw GroupRuntime | business/roles/group | P10 | 合并 | 多人格同场，发言顺序与可见性明确 |
| I04 | 游戏房间与规则 | MobileClaw GroupGameDirector/Runtime | business/roles/games | P10 | 移植 | 规则状态机、投票、出局、结算 |
| I05 | 角色 Home/房间/地图 | MobileClaw TownBuilderSkill | features/role-home | P10 | 移植 | 结构化房间数据，非散文描述 |
| I06 | MiniAPP 创建与运行 | MobileClaw AppManagerSkill | features/miniapps | P11 | 实现 | HTML/JS 运行、Claw API 窄能力、日志与校验 |
| I07 | AI Page 声明式页面 | MobileClaw UiBuilderSkill / AiPageRuntime | features/aipage | P11 | 实现 | Schema 渲染、动作绑定、版本回退 |
| I08 | 生成图像 | MobileClaw GenerateImageSkill | integrations/media | P11 | 适配 | 真实模型、源图编辑、工件落盘 |
| I09 | 生成视频 | MobileClaw GenerateVideoSkill / VideoTaskRuntime | integrations/media | P11 | 适配 | 异步任务、进度、可取消 |
| I10 | 生成图标 | MobileClaw GenerateIconSkill | integrations/media | P11 | 适配 | 512×512 输出、可应用到 MiniAPP/角色 |
| I11 | 文档生成 | MobileClaw GenerateDocumentSkill / office_document_builder | integrations/office | P11 | 适配 | pptx/docx/xlsx/pdf 真实可打开 |
| I12 | 表情包与贴纸 | MobileClaw ChineseBqbStickerSkill | features/sticker | P11 | 移植 | 来源与版权标注，本地收藏 |
| I13 | 页面与仪表盘构建 | MobileClaw ui_builder / page_control | features/pagebuilder | P11 | 实现 | 生成后可编辑、可预览、可回滚 |
| I14 | 任务回放与配方 | MobileClaw TaskRecipeSkill / TaskReplayStore | business/automation/recipe | P10 | 移植 | 成功任务沉淀为可复用配方 |
| I15 | 编排宏 | OpenDroid MacroActions + 配方 | business/automation/macro | P10 | 合并 | 步骤、条件、循环有界 |
| I16 | IM 机器人通道 | OpenGUI im-channel（飞书/Telegram/Discord） | integrations/im | P11 | 适配 | 真实收发、身份映射、权限边界 |
| I17 | 主题与个性化 | DSH Splash/Theme / MobileClaw UI 规范 | app/theme | P11 | 合并 | 主题、启动、字体、动画一致 |
| I18 | 技能市场与导入 | MobileClaw SkillMarket / IntelliSkills / DSH marketplace | business/extensions/market | P11 | 适配 | 来源、版本、许可、安装校验 |

## J. 平台治理与运维

| ID | 功能 | 来源符号/子系统 | Zafiro 目标 | 阶段 | 方法 | 必须交付的结果 |
|---|---|---|---|---|---|---|
| J01 | 能力矩阵与设置页 | DSH 设置分区 / Zafiro Settings* | app/settings/capabilities | P9 | 重建 | 每项能力显示可用/受限/未知与原因 |
| J02 | 审计与操作追溯 | DSH ControlAudit / LogCollector | business/audit | P9 | 合并 | 外部副作用可追溯到任务与操作 |
| J03 | 权限集中管理 | Zafiro PermissionManager + DSH RootGrant | app/settings/permissions | P9 | 合并 | 授权、撤权、到期、作用域一页可见 |
| J04 | 运行时诊断包 | DSH LogShare/LogSanitizer | platform/runtime/diagnostics | P9 | 移植 | 白名单、脱敏、可分享 |
| J05 | 启动安全模式 | DSH UndoGate / PluginOfflinePanel | platform/runtime/safe-mode | P9 | 适配 | 禁用可疑扩展仍能启动 |
| J06 | 扩展依赖与冲突检查 | DSH plugin-manager / marketplace | business/extensions/compat | P9 | 实现 | 版本、依赖、能力冲突可视化 |
| J07 | 存储配额与清理 | DSH runtime-cache / ShotCachePolicy | business/storage | P9 | 适配 | 只清缓存与登记临时目录 |
| J08 | 代理与 VPN | MobileClaw ClawVpnService / Mihomo | platform/network/proxy | P11 | 适配 | 真实 TUN 或明确仅应用内代理；不承诺绕过地域限制 |
| J09 | 远程设备管理 | OpenGUI device-fleet / mobile-mcp | integrations/devices | P9 | 合并 | 设备列表、租约、连接状态 |
| J10 | 本机多租户隔离 | Zafiro AgentTenantContext | business/agent | P9 | 合并 | 多会话资源隔离，跨租户拒绝 |
| J11 | 备份与迁移 | DSH 配置导入导出 / Zafiro 设置 | business/backup | P10 | 合并 | 导出不含明文凭据 |
| J12 | 本地崩溃记录 | Zafiro CrashRecorder | platform/runtime/crash | P9 | 合并 | 脱敏、可导出、不自动外发 |
| J13 | 性能追踪 | DSH boot-segments / 性能门禁 | platform/runtime/perf | P12 | 重建 | 启动、内存、帧率、耗电可测 |
| J14 | 无障碍与辅助功能 | Zafiro a11y + 系统服务 | app/a11y | P12 | 合并 | TalkBack 可用、对比度达标 |
| J15 | 外接键盘与快捷方式 | DSH shortcuts / 系统键盘 | app/input | P11 | 适配 | 快捷键可发现、不冲突 |
| J16 | 平板/折叠/分屏 | Zafiro ui-kit + DSH responsive | app/layout | P12 | 合并 | 多窗口尺寸不破版 |
| J17 | 深色/大字体/动效偏好 | Zafiro ThemeController | app/theme | P11 | 合并 | 跟随系统、减少动画 |
| J18 | 隐私开关与数据删除 | Zafiro 设置 + DSH 数据管理 | app/privacy | P11 | 实现 | 逐项删除、导出、撤回同意 |


## K. 多模态、开发调试与治理

| ID | 功能 | 来源符号/子系统 | Zafiro 目标 | 阶段 | 方法 | 必须交付的结果 |
|---|---|---|---|---|---|---|
| K01 | 图片编辑与 OCR | DSH image 处理 / MobileClaw GenerateIcon 裁剪 | platform/media/image | P10 | 新增 | 裁剪/压缩/格式转换/文字识别，结果进工件 |
| K02 | 文档解析 | DSH 文件预览 / Office 读取 | platform/media/document | P10 | 新增 | PDF/DOCX/XLSX 抽取文本与表格，超限截断 |
| K03 | 音视频转码与字幕 | DSH 附件 / 系统 MediaCodec | platform/media/av | P10 | 新增 | 转码、抽音轨、生成字幕；失败保留原文件 |
| K04 | 二维码与条码 | 系统 ZXing 能力 | platform/media/code | P10 | 新增 | 生成/识别，图片与摄像头两种来源 |
| K05 | 数据导出 | MobileClaw 文档生成 / DSH deliverable | business/workspace/export | P10 | 合并 | CSV/Excel/JSON 导出，编码与分隔符可选 |
| K06 | 网页抓取与结构化提取 | MobileClaw fetch_url/web_content + DSH web 工具 | integrations/web/extract | P10 | 合并 | 选择器/正文抽取，遵守 robots 与限速 |
| K07 | HTTP/API 调试客户端 | DSH network 诊断 / DroidBridge network | integrations/dev/http | P11 | 新增 | 请求构造、响应查看、历史与脱敏 |
| K08 | 本地数据查询 | SQLite/Room 只读视图 | integrations/dev/db | P11 | 新增 | 只读查询、结果表格、导出；不暴露凭据表 |
| K09 | 日志分析与异常聚合 | Zafiro Logger / DSH LogCollector | platform/runtime/logs | P11 | 合并 | 按错误码聚合、时间线、定位到会话 |
| K10 | 工具调用注入与模拟 | DSH tool-testkit / tool-executor-native | integrations/dev/testkit | P11 | 新增 | 注入假结果、超时、异常，仅 debug 可用 |
| K11 | 提示词库与版本管理 | Zafiro PromptComposeResult / 分层提示词 | business/prompts | P11 | 合并 | 版本、差异、回滚、按角色/会话绑定 |
| K12 | 多模型对比与投票 | MobileClaw 多模型群聊 / 模型路由 | business/models/compare | P11 | 新增 | 同题多模型并行、结果对比、投票统计 |
| K13 | 模型能力评测 | DSH 模型目录 / 本地评测 | business/models/eval | P11 | 新增 | 固定用例、真实调用、通过率与成本 |
| K14 | 成本预算与告警 | DSH usage / 本地记账 | business/usage/budget | P11 | 新增 | 按任务/会话预算，超限停止并提示 |
| K15 | 会话分支对比与合并 | Zafiro Conversation 分支 | app/conversation/branch | P11 | 合并 | 分支树、差异对比、选择性合并 |
| K16 | 消息编辑、重生成与回滚 | Zafiro 会话 / DSH 撤销 | app/conversation/edit | P11 | 合并 | 编辑后重生成、回滚到指定消息、保留原记录 |
| K17 | 任务模板与团队共享 | DSH 配方 / MobileClaw 配方 | business/tasks/template | P11 | 合并 | 模板参数化、导入导出、共享不含凭据 |
| K18 | 插件开发脚手架与调试 | DSH plugin-manager / tool-cordis | integrations/dev/plugin | P11 | 新增 | 本地脚手架、热加载、错误面板 |
| K19 | 安全滥用检测与告警 | DSH 审计 / 权限中心 | business/security/monitor | P11 | 新增 | 高频敏感操作、越权尝试告警并留证 |
| K20 | 数据保留期与合规导出 | Zafiro 存储 / DSH 数据管理 | business/compliance | P11 | 新增 | 保留期策略、到期清理、按范围导出删除 |

## 关键策略与范围说明

1. DSH 的 UI、能力、运行引擎、生态分开验收；迁移 UI 不等于迁移能力，能调用一个工具不等于拥有整个生态。
2. 同义功能优先合并：已有 MCP、通知、浮球、终端、权限和多 Agent 都有实现，不新造平行权威源。
3. DSH 不使用硬编码包名、HOME、端口和凭据路径进入 Zafiro；改为组合根提供可信配置。
4. 对完整 Harness，原会话文件与原生 Room 记录分别拥有引擎内容；Room 可以保存索引与投影缓存，不能出现双向任意覆盖。
5. 只有用户可见的最终功能在本表计完成；框架、接口、测试桩、不可达页面不计完成。
6. 不把平台边界隐藏：普通权限无法实现的多屏/Root/后台行为标“需通道/不支持”，保留可用的基础能力。
7. OpenGUI 主体为 BUSL-1.1，独立 DSH 插件为 MIT；复用代码必须逐文件确认来源，不把全仓按插件许可处理。DroidBridge/mobile-mcp 为 Apache-2.0；其他依赖和原生资产也有自己的许可与再分发要求。
8. 订阅模型、隧道、云端 iOS、图像视频生成依赖外部服务与账号。计划覆盖真实接入与失效行为，不承诺外部服务永久可用。
9. mobile-use 子模块只在评测阶段需要时补齐；不把完整研究环境打进用户 APK。
10. MiniAPP 的 Node/Javet 支持必须看真实代码与 ABI；仓内文档写了“计划”不能转成完成前提。

## 功能完成记录模板

每条在实施时记录：来源版本/文件摘要、目标实现、数据变化、用户入口、正常证据、失败证据、平台覆盖、未覆盖项、依赖版本、可回退方式、最终验收状态。

状态只能从规划 → 技术验证 → 实现中 → 代码验证 → 设备验证 → 已验收推进；发现回归可退回。受平台限制的结果必须注明设备/通道与实际影响，不能以“已支持”概括所有设备。

## 规划索引

- [总计划与架构](./00-master-plan.md)
- [实施任务](./02-implementation-plan.md)
- [验收与风险](./03-acceptance-and-risks.md)
