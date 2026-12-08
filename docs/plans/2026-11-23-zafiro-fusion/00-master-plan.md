# Zafiro 大规模能力融合：目标架构与总计划

**版本：** 规划稿 v1，2026-11-23（Asia/Shanghai）。
**状态：** 待评审；仅完成源码调研与规划，尚未开始业务实现、编译、安装或数据迁移。
**目标：** 以 Zafiro 为产品与原生应用底座，将 DSH 安卓壳的平台能力、运行环境、扩展生态与其余参考项目的特色能力融合成一个完整的 Android Agent 工作平台。
**架构：** Compose/MVI 原生主界面，Zafiro 会话与业务服务为主干；统一平台能力层服务原生 Agent 与可选 Harness 引擎；按独立故障域管理浏览器、终端、Linux、扩展宿主与持久任务。
**技术栈：** Kotlin、Compose、Coroutines/Flow、Room、现有 Okia/libterm/Chaquopy、Android WebView、按需要引入的 Node/TypeScript 与 Rust/JNI。

## 1. 本次规划的范围与明确承诺

用户已确定 Zafiro 为底座，要求大规模改动，重点移植 DSH；本计划按完整平台建设组织，不把目标收缩为几个演示工具。

纳入整体范围：

- DSH 的内嵌 Termux/Bionic 工具链、PTY 终端、Debian/glibc 环境、运行时下载与安装事务。
- AI 专用浏览器、多标签页、DOM/ARIA 快照、节点引用、视口与身份档、截图及人工接管。
- 真实屏与虚拟屏、Shizuku/Root/无障碍通道、屏幕范围、截图/输入与资源归属。
- 后台任务、任务恢复、开机恢复配置、通知与悬浮操作、文件来件、工作区与工件。
- 完整 Harness 的可选接入、DSH 插件运行、插件管理、订阅模型适配、图像/视频/X 搜索能力适配。
- 定时与事件自动化、可取消任务、消息级文件变更保存点、环境与插件恢复、诊断与更新。
- MobileClaw 的角色、多 Agent 群聊、游戏编排、MiniAPP 与 AI Page。
- OpenDroid 的计划执行/结果验证/端侧模型，OpenGUI 与 mobile-use 的视觉闭环，mobile-mcp 的设备适配接口。
- 原生工作台、角色与任务导航、浏览器/终端/文件/虚拟屏协作、全局管理中心。
- DSH 编程与知识工作：计划模式、长期目标、会话检索、子代理、程序化工具调用、持久 shell、Office、LSP、工作树、Hooks、轨迹、实时共享、语音。
- 手机 OS 与生活动作：通讯、日程、通知智能、媒体、拍摄、深链、查询、系统设置、应用管理、宏与习惯。
- 内容与角色生态：角色卡、角色记忆、群聊、游戏、角色 Home、MiniAPP、AI Page、图像/视频/图标/文档生成、IM 通道、技能市场。
- 平台治理与运维：能力矩阵、审计、权限中心、诊断包、安全模式、扩展冲突检查、配额、代理、远程设备、多租户、备份、崩溃、性能、无障碍、隐私删除。
- 多模态与开发工具：图片编辑与 OCR、文档解析、音视频转码、二维码、数据导出、网页抽取、HTTP 调试、本地数据查询、日志聚合、工具注入调试、提示词库、模型对比评测、成本预算、会话分支与编辑回滚、任务模板、插件脚手架、滥用检测、保留期与合规导出。

阶段先后只表达依赖与风险，不表示后续功能被取消。项目全部完成的定义见验收文档；任何未做项必须留在功能台账，不允许通过“优化范围”静默消失。

当前台账为 **176 项功能、80 个工作包、35 条冲突判定规则**。功能按 A–K 十一组组织，任务按 T00–T79 编号，冲突规则按 C-01–C-35 编号。

## 2. 本地调研基线

| 来源 | 本地基线 | 核实结果 |
|---|---|---|
| [Zafiro](/storage/emulated/0/inmyfeelings/inmyfeelings/agent/README_CN.md) | b0e02ac，zafiro-main | 原生多模块；已有多 Agent、MCP 服务、终端与权限中心 |
| [DSH 安卓壳](/storage/emulated/0/inmyfeelings/inmyfeelings/_refs/dsh-mobile-apk-main/AGENTS.md) | 无 Git 元数据，源码版本 0.15.0-preview / code 85 | 引擎清单 0.2.2-rc.3；缺打包快照；不能证明与当前安装包一致 |
| [DroidBridge](/storage/emulated/0/inmyfeelings/inmyfeelings/_refs/DroidBridge/README.zh-CN.md) | e070a70 | Rust Runtime + Android 前端 + Root daemon；本机 MCP 与自动化 |
| [OpenGUI](/storage/emulated/0/inmyfeelings/inmyfeelings/_refs/OpenGUI/README.zh-CN.md) | 785b4b7 | 服务端执行图与独立 DSH/Codex 插件是两条路径 |
| [mobile-mcp](/storage/emulated/0/inmyfeelings/inmyfeelings/_refs/mobile-mcp/package.json) | 5b54758 | Node/TS；Android ADB 与 iOS 适配；不是 Agent 引擎 |
| [mobile-use](/storage/emulated/0/inmyfeelings/inmyfeelings/_refs/mobile-use/pyproject.toml) | babec07 | Python 视觉规划/反思框架；三个评测子模块未初始化 |
| [MobileClaw](/storage/emulated/0/inmyfeelings/inmyfeelings/_refs/mobileClaw/README_zh.md) | 1353850 | 角色/群聊/生成页面/运行时功能较丰富；minSdk 30 |
| [OpenDroid](/storage/emulated/0/inmyfeelings/inmyfeelings/_refs/opendroid/app/build.gradle) | 9b471bc | 计划与动作执行；端侧模型；minSdk 26、Java 21 |

已发现的现状：

1. Zafiro 工作树有 11 项资源删除，其中 Gemini 图标仍有代码引用；不在规划阶段恢复或覆盖。
2. 当前 DSH 运行环境的 Debian 准备因 ldconfig 适配器 Bad system call 失败。此为现场事实，不等同于移植后的唯一根因。
3. DSH 的新 Rust 控制核心标注未进入生产启动链；不能以库存在推断所有通道可用。
4. DSH 的 Linux Release 资产完整安装与部分悬浮交互存在待验收记录；移植时必须重新取证。
5. Zafiro 已有 MCP 服务端，不需要重建第二个相同服务器；DroidBridge 的隧道、自动化等作为新增能力。
6. OpenGUI 独立插件依赖的 DSH 版本范围较旧，需真实兼容验证，不能只改 peer 版本通过安装。
7. 本地参考仓干净与否仅代表相对本地 HEAD；本轮没有 fetch，不宣称对应最新上游。

## 3. 产品目标与信息架构

统一产品仍叫 Zafiro。默认进入原生对话，不把启动页改成 DSH 网页。

主导航建议包含：

- 对话：多会话、模型/角色选择、上下文占用、分支、工具过程、附件、运行引擎标识。
- 工作区：文件、编辑、工件预览、终端、浏览器、虚拟屏；手机使用分页面板，平板使用可调整分栏。
- 任务：前台/后台任务、子任务依赖、自动化、运行记录、等待用户输入与可恢复中断。
- 角色与团队：角色档案、模型与工具集合、角色记忆、群聊与游戏房间。
- 扩展中心：Skills、MCP 客户端/服务端、原生扩展、Node 扩展、DSH 插件、MiniAPP。
- 管理中心：运行环境、设备通道、模型与账号、存储与保存点、日志诊断、更新与恢复。

基础交互要求：

- 当前会话不会因为用户看终端、看浏览器或打开设置而停止。
- 用户可看到 Agent 正在控制哪个屏、哪个标签页、哪个终端，并可以停止或接管。
- 工具、通知、悬浮窗、主界面都显示同一份任务状态与操作回执。
- 缺权限、缺运行环境、平台不支持、操作失败、等待用户、结果未知分别显示。
- 面向用户的文字进入资源文件并提供中英文；不把 Rust/Cordis/IPC 等内部结构塞进常规流程。

## 4. 架构决策草案

### ADR-01：保留 Zafiro 原生产品与会话主干

保留现有 Compose/MVI、导航、ui-kit、Room 会话历史、模型设置、权限中心、ServiceRegistry 组合根与 Xposed 宿主链。

参考：[组合根](/storage/emulated/0/inmyfeelings/inmyfeelings/agent/app/src/main/java/com/niki914/zafiro/app/AppServices.kt)、[AgentManager](/storage/emulated/0/inmyfeelings/inmyfeelings/agent/business/api/src/main/java/com/niki914/zafiro/api/AgentManager.kt)、[会话引擎](/storage/emulated/0/inmyfeelings/inmyfeelings/agent/agent-runtime/src/main/java/com/niki914/zafiro/chat/AgentSessionEngine.kt)。

新增功能以能力契约接入；只有目标模块确实承担新职责时才拆出，不进行一次性全目录重命名。

### ADR-02：平台能力独立于 Agent 引擎

浏览器、设备、终端、文件、环境安装和作业的权威实现属于 Zafiro 能力层。工具只是适配器。

原生 Agent 工具、MCP 导出、自动化步骤和 Harness 代理全部调用同一能力服务；禁止出现四套浏览器状态、四套授权判断、四套执行队列。

### ADR-03：原生引擎为默认，可选完整 Harness 为第二引擎

交付两条明确路线：

- **Native**：保留 Okia，增加任务编排、角色、规划/验证、扩展工具与平台能力。
- **Harness**：在应用拥有的运行目录启动精确固定版本的 DSH 引擎，保留其真实插件服务、事件与会话语义。

每个会话固定一个权威引擎。Harness 会话先由原生界面提供入口、任务状态、模型选择与附件的支持子集；完整插件专属 UI 可进入受信任的引擎工作台。原生对话投影逐步覆盖真实协议，不能扁平化丢失工具事件与分支。

不编写“假 Cordis”来承诺所有 DSH 插件可运行；能运行原版插件的地方使用完整 Harness。轻量 Node 扩展宿主只承诺 Zafiro 自己定义的扩展 API。

原生会话不会自动转入 Harness；运行中切引擎不做隐式转换。跨引擎导出为带来源与丢失说明的可读上下文，新建会话接收；原事件保留。

### ADR-04：身份与执行环境分开

现有终端身份 User/Su/Shizuku/Ssh 描述权限通道，Termux 与 Debian 描述执行环境，两者不是同一个枚举。

新增 TerminalRequest.environment，保留 identity/remoteProfile 等独立字段。应用进程执行的 Debian 不等于 root；Shizuku shell 身份不等于应用私有 HOME。

Termux/Bionic、Debian/glibc、Android system shell、SSH 分别返回真实的 environmentId、身份、cwd、PID/作业标识与退出状态。平台不支持的组合明确拒绝，不静默换环境。

### ADR-05：持久任务与临时资源分层

Conversation/Turn 保留对话语义；Task/Run/Operation 管理执行；TerminalSession/BrowserSession/DisplayLease 管理资源。

恢复会话不等于恢复进程。进程死亡后，未证明完成的外部动作标记 interrupted 或 unknown；只有已证明未派发、或明确幂等的操作可自动重试。

TaskService 持有父子关系、依赖、取消策略、运行引擎、状态与引用；引擎持有自己的消息与执行细节。UI 只订阅投影。

### ADR-06：采用能力发现与真实探测

能力具有 available/unavailable/unknown/degraded 状态以及来源、观测时间、通道代次和原因。

Shizuku 绑定成功不证明每项操作都可用；WebView 版本号不证明 MULTI_PROFILE 可用；工具注册不证明 Debian 可启动。

权限授权与功能探测各自建模，不把 unknown 当 false 或 success。

### ADR-07：浏览器与生成页面分为不同信任域

AI 外网浏览器、受信任 Harness 控制台、MiniAPP、文件 HTML 预览分别持有独立数据/能力策略。

外网页面不注入原生通用桥。MiniAPP 只获得用户允许的窄能力 API，不能因为同在 WebView 就继承 Root/文件/MCP 凭据。

会话级多 Profile 可用时采用实际 feature 探测与 profile 回读；进程后缀回退的隔离粒度通常不同，必须报告，不能宣称每 tab 独立 Cookie。必要时限制并发有登录态的浏览器会话。

### ADR-08：屏幕能力采用稳定目标与代次

ScreenTarget = stableAlias + allocationGeneration + geometry。Tool refs 同时绑定会话、屏幕/页面代次与观察。

虚拟屏销毁后绝不落到真实屏；旋转、重分配或页面更换后旧引用失效。人工选择的展示目标与 Agent 的执行目标分别记录。

### ADR-09：扩展 ABI 与 API 版本化

扩展类型区分 Skill 文本、MCP 服务、Zafiro Node 扩展、DSH 插件、MiniAPP。每种有清单、依赖版本、能力请求、安装状态、启停与卸载语义。

首次安装与更新均先暂存、校验、可解析性检查、兼容检查，健康后激活；失败保留旧版本。插件逻辑隔离不等于操作系统沙箱：同 UID 的任意 Node 代码可能直接访问本应用文件，此边界必须真实表述。

### ADR-10：用户数据保持与代码回滚分开

支持有证据的数据升级与导出，不使用清库替代升级。参考仓“不必维持旧代码兼容”不意味着用户同意丢失会话与凭据。

应用签名、包名、数据库、工作区保持可控升级；已有设备的发布签名指纹必须先核实。参考仓公开 debug key 不是发布身份来源。

代码每阶段可回退；数据库 downgrade 不承诺直接运行旧版。回滚流程使用已验证备份/导出与匹配版本，防止旧版破坏新数据。

## 5. 目标模块边界

下列是拟新增职责边界，实际创建按任务依赖逐步发生；名称为规划提案。

| 模块/目录 | 职责 | 主要依赖 |
|---|---|---|
| business/api | 保留 Agent 契约；引擎接口只放真正跨业务的部分 | 纯 Kotlin/Flow |
| platform/api | 能力结果、目标引用、资源租约、环境与任务标识 | 纯 Kotlin，不依赖 Compose |
| platform/control | 设备事实、通道选择、屏幕输入与截图、虚拟屏 | permission + Android；Rust 经实测后引入 |
| platform/browser | BrowserSession、Tab、Ref、Profile、渲染宿主 | WebView/AndroidX WebKit |
| platform/runtime | Bionic/Node/Linux 生命周期、资产事务、探活 | Android + 原生 helper |
| libs/libterm-backend-termux | 应用私有 Termux/Bionic PTY 后端 | libterm-core/runtime |
| libs/libterm-backend-linux | Debian/glibc 会话后端 | libterm-core + runtime |
| business/tasks | 持久任务、作业、资源占用、取消与恢复 | platform/api + storage ports |
| business/workspace | 工作区、文件、工件、变更保存点 | files + storage ports |
| business/automation | RRULE/事件触发、确定性动作流程 | tasks + capabilities |
| business/roles | 角色、角色记忆、团队/群聊与游戏编排 | AgentManager + tasks |
| integrations/harness | 完整 DSH 进程/协议/会话投影/平台能力代理 | runtime + tasks + platform/api |
| integrations/extensions | Skill/MCP/Node 扩展安装管理和调用适配 | existing tools + runtime |
| integrations/providers | OAuth/订阅与生成工具桥接 | existing provider abstractions |
| features/workbench | 原生文件/终端/浏览器/虚拟屏/UI 编排 | ui-kit + 各业务接口 |
| features/miniapps | MiniAPP/AI Page 声明、受限宿主与工件生命周期 | workspace + extension permissions |
| native/* | 经确认必要的 Rust/C/JNI 与固定构建清单 | 双 ABI、签名构建资产 |

避免把全部接口塞进 business/api，也不让基础能力反向依赖 app UI。应用组合根负责接线。新增跨进程服务有自己的组合根和 Binder/本地 IPC 代理，ServiceRegistry 本身不跨进程共享。

## 6. 进程与故障域

| 故障域 | 目标形态 | 故障对用户的影响 |
|---|---|---|
| 主应用/原生 Agent | 当前主进程为起点；UI、Agent、Room | 主界面可用是最高优先级 |
| Python | 保留现有 py 子进程 | Python 失败只结束相关调用 |
| 浏览器 | Profile 模式或专用进程，先做生命周期验证 | 渲染崩溃使标签页失效，不带走主会话 |
| 设备控制 | 既有无障碍/Shizuku 服务；评估独立控制宿主 | 断连使对应能力撤回，不自动提权 |
| Node 扩展/Harness | 独立受管子进程；不与 UI 共命运 | 启动失败仍能进管理与诊断 |
| Linux/PTY | 受管进程组与明确会话所有者 | 关闭环境只影响相关作业 |
| 自动化调度 | Android 持久触发器 + TaskService | 到点运行受系统限制，原因可查 |

不能承诺普通应用在强制停止、系统杀进程、厂商冻结后仍永久存活。目标是遵守系统启动条件、保存事实、在允许时恢复并给出真实中断原因。

## 7. 两个必须先验证的高风险架构点

### 7.1 Zafiro 包名下的可执行运行时

DSH 的路径、包名、APK nativeLibraryDir、SELinux 上下文与共享库命名不能直接复制。需在 Zafiro 签名包内验证 Node、Bash、PTY、动态库、Debian loader 与 ldconfig 适配器。

验证产物必须是“Zafiro 内启动的真实进程”；当前 DSH 应用中命令可执行不能作为替代证据。

### 7.2 统一控制层与 DSH Rust 新核心

DSH 新 native-control README 明确存在生产启动链与设备验证缺口。先使用选定的一个权威 CapabilityService 调度现有可用平台路径；Rust 只在通过相同契约与设备用例后替换内核实现。

中间时期只允许一个调度入口；实验 Rust 路径不能与旧调度同时控制同一屏。测试开关在通过后移除或转为明确诊断用途，不永久维护两套同义实现。

## 8. 路线图与依赖

| 阶段 | 交付主线 | 完成后用户能做什么 |
|---|---|---|
| P0 | 基线、资产清单、构建恢复、产品原型 | 有可重复构建与回归基线，确认新界面结构 |
| P1 | 统一能力/任务/资源与持久化契约 | 对话、后台任务、外部调用共享执行语义 |
| P2 | 设备通道/屏幕/虚拟屏 | AI 在指定屏执行，用户可观察/接管 |
| P3 | AI 浏览器与工作台第一批 | 多网页操作、快照引用、浏览器工件联动 |
| P4 | Bionic/Node/PTY 本机环境 | 不依赖外装 Termux 的命令与终端工作流 |
| P5 | Debian/glibc 与开发工具链 | 在正确环境安装依赖、编译、生成工件 |
| P6 | 后台恢复、通知、悬浮与文件来件 | 离开主界面仍能看任务、回答、停止 |
| P7 | 扩展管理与完整 Harness | 运行固定版本 DSH、真实插件及原生投影 |
| P8 | 保存点、修复、更新、诊断 | 环境和扩展可回退，启动失败可自救 |
| P9 | 自动化与远程设备/MCP 增强 | 到点/事件执行确定性流程，对外开放统一工具 |
| P10 | 角色、多智能体、视觉规划、端侧模型 | 多模型分工、群聊、复杂视觉任务和本地模型 |
| P11 | MiniAPP、AI Page、生成媒体/订阅与全量体验 | 生成并管理可交互工件，使用账号型能力 |
| P12 | 双 ABI 全量验收、升级与发布准备 | 完整平台具备可审计的正式交付证据 |

P2/P3 与 P4 可在 P1 契约冻结后平行。P5 依赖 P4。P7 依赖 P4 与 P1，并在 P6 恢复语义建立后验收。P8 的安装事务与恢复设计从 P4 开始实现，不能留到最后补。P10/P11 可在原生引擎路径上独立于 Harness 推进。

## 9. 估算与交付纪律

这是产品级改造，不承诺几轮聊天或固定天数内完成。当前已拆为 80 个工作包、176 项功能，其中多项仍为 XL 复杂度；在 P0 探针、运行资产来源与设备矩阵未确定前，不给缺乏依据的人日总数。P0 后按每条技术路径给区间估算，并把实现、联调与设备验证分开计入。这里不承诺固定轮数或固定天数；任何以 token 预算为理由削减功能清单的做法都不被接受。原生 runtime、Linux、Harness/插件适配与多 ROM 验证占主要不确定性。

不以 token 节约压缩范围；也不以生成代码量证明完成。每个功能必须具备真实调用入口、正常路径、失败路径、资源清理与验收证据。

执行时按最小可独立审查的任务提交差异；未获提交指令不做 git commit。功能大改已获方向授权，安装、发布、覆盖设备用户数据与外发操作仍按具体交付阶段处理。

## 10. 本轮默认决策与待产品确认项

计划采用以下可调整默认值，不阻塞规划完成：

- 保持 Zafiro 主入口与现有包名体系，重大版本号在发布阶段确定。
- 原生引擎默认，Harness 可选；在同一 App 内提供完整入口。
- Android 8+ 保留基础能力；高级能力按真实探测分层，Android 11+ 为首批完整体验目标。此目标不代表所有 OEM 都可通过。
- arm64 真机为首要目标，x86_64 用于模拟器回归；不纳入未有来源资产的 armv7。
- 不把换源/Xposed 作为核心功能的依赖；保持现有功能并补回归。
- 全功能进入台账；可选订阅服务、隧道与云服务依赖用户登录和服务可用性，不能用模拟响应替代。
- 有登录态的浏览器隔离范围、后台策略、最大并行度在真机测量后定值。

需要评审的产品选择：是否默认安装完整 Harness；运行环境采用联网模块安装还是首包内置；导航的最终形式；首发是否同时开放角色游戏与 MiniAPP；可接受的安装体积与常驻内存预算。

这些问题当前都有推荐默认值和后续验收路径，不要求用户补一堆参数才能开始。

## 11. 计划文档导航

- [功能移植矩阵](./01-feature-matrix.md)：逐项来源、目标、方式、依赖、验收与边界。
- [实施任务与依赖](./02-implementation-plan.md)：具体写入范围、任务顺序、交付件、工程估算与并行策略。
- [验收、风险与发布](./03-acceptance-and-risks.md)：验收用例、平台矩阵、恢复、指标、发布闸门。
- [冲突判定与解决](./04-conflict-resolution.md)：双引擎、工具命名、权限、资源、数据、扩展、UI、调度的 35 条判定规则。
- [落地状态](./05-implementation-status.md)：第一批判定内核的源码位置、测试方式与未接线清单。

## 13. 版本增量记录

**v2（2026-11-23，本轮）：** 按"功能还不够"的要求扩面，并补齐冲突方案。

| 项目 | v1 | v2 |
|---|---|---|
| 功能台账 | 72 项（A–F 六组） | 176 项（A–K 十一组） |
| 实施工作包 | 40 个（T00–T39） | 80 个（T00–T79） |
| 冲突判定 | 原则性描述 | 35 条可执行规则（C-01–C-35） |
| 验收场景 | 38 组 | 50 组（新增冲突与多模态） |

新增功能范围：

- **G 组编程与知识工作（24 项）**：计划模式、长期目标、会话检索、标题与用量、子代理与跨 CLI、程序化工具调用、持久 shell、后台作业、文件搜索与补丁、LSP、Office、交付物、工作树、Hooks、命令系统、压缩与图像卸载、自动评审、轨迹、实时共享、语音、思考展示。
- **M 组移动端 OS 与生活动作（24 项）**：联系人、通讯、日程、通知智能、媒体、拍摄录屏、深链、出行购物、金融、社交、系统设置、应用管理、文件批量、剪贴板分享、硬件、宏、习惯、知识图谱、保险库、档案、唤醒、播报、本地化。命名用 M 前缀，避免与原 Harness 组 H 冲突。
- **I 组内容与角色生态（18 项）**：角色卡、角色记忆、群聊、游戏、角色 Home、MiniAPP、AI Page、图像/视频/图标/文档生成、贴纸、页面构建、配方、宏、IM 通道、主题、技能市场。
- **J 组平台治理（18 项）**：能力矩阵、审计、权限中心、诊断包、安全模式、扩展冲突、配额、代理、远程设备、多租户、备份、崩溃、性能、无障碍、键盘、大屏、主题偏好、隐私删除。
- **K 组多模态与开发工具（20 项）**：图片与 OCR、文档解析、音视频、二维码、数据导出、网页抽取、HTTP 调试、本地查询、日志聚合、工具注入、提示词库、模型对比、评测、预算、分支对比、消息编辑回滚、任务模板、插件脚手架、滥用检测、保留期合规。

冲突方案见 [冲突判定与解决](./04-conflict-resolution.md)。核心四条：单一真源、单点执行、显式归属、失败关闭。

**取证边界：** 新增条目中的来源名称来自源码定义与清单采样，不等于已注册、已实现或已验证。每个任务的第一步都是核对真实可达性；清单采样结果保存在 `source-entrypoints.json`，标注为 static-definition-or-manifest-only。

## 12. 关键源码依据

- [Agent 与会话契约](/storage/emulated/0/inmyfeelings/inmyfeelings/agent/business/api/src/main/java/com/niki914/zafiro/api/Agent.kt)。
- [MCP 服务](/storage/emulated/0/inmyfeelings/inmyfeelings/agent/agent-runtime/src/main/java/com/niki914/zafiro/mcp/service/McpServiceImpl.kt)。
- [TerminalBackend](/storage/emulated/0/inmyfeelings/inmyfeelings/agent/libs/libterm/libterm-core/src/main/kotlin/com/niki914/libterm/TerminalBackend.kt)。
- [终端池](/storage/emulated/0/inmyfeelings/inmyfeelings/agent/agent-runtime/src/main/java/com/niki914/zafiro/chat/agentic/shell/TerminalSessionPool.kt)。
- [DSH BrowserHost](/storage/emulated/0/inmyfeelings/inmyfeelings/_refs/dsh-mobile-apk-main/app/src/main/java/com/dsharnessmobile/shell/BrowserHost.kt)。
- [DSH 浏览器契约](/storage/emulated/0/inmyfeelings/inmyfeelings/_refs/dsh-mobile-apk-main/plugins/dsh-android-browser/src/contract.ts)。
- [DSH VirtualDisplay](/storage/emulated/0/inmyfeelings/inmyfeelings/_refs/dsh-mobile-apk-main/app/src/main/java/com/dsharnessmobile/shell/VdisplayController.kt)。
- [DSH native-control 当前状态](/storage/emulated/0/inmyfeelings/inmyfeelings/_refs/dsh-mobile-apk-main/native/phone-control-core/README.md)。
- [DSH 已知缺口](/storage/emulated/0/inmyfeelings/inmyfeelings/_refs/dsh-mobile-apk-main/docs/AGENTS/known-gaps.md)。
- [引擎版本固定清单](/storage/emulated/0/inmyfeelings/inmyfeelings/_refs/dsh-mobile-apk-main/scripts/snapshot-config/engine-overlay.json)。

本轮在线搜索接口返回 401；官方文档直取只得到截断页面，未把未读到的正文当作平台结论。涉及 Android 最新限制的确认列入 P0，当前设计依据本地源码与已明确的运行环境事实。