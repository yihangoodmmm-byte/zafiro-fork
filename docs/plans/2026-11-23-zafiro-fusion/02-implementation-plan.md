# Zafiro 大规模能力融合实施计划

> 执行说明：按任务逐项实现并独立审查。可使用已确认可用的子代理协作，或由主执行者按同一任务边界完成；本轮仅制定计划。项目规则优先于方法库默认的自动提交或安装步骤。

**目标：** 交付总计划定义的完整融合平台，72 项功能全部进入可追踪实施台账。
**架构：** 原生 Zafiro 默认，统一能力/任务/工件服务；可选完整 Harness；多个故障域共享可信控制面。
**技术栈：** 现有 Kotlin/Compose/Okia/libterm/Room/Chaquopy，按验证结果加入 WebKit、Node、Rust/JNI。
**规格：** [总计划](./00-master-plan.md)、[功能矩阵](./01-feature-matrix.md)、[验收](./03-acceptance-and-risks.md)。

## 全局约束

- 本轮不改业务代码、不编译、不安装、不提交；仅创建本组规划文档。
- 所有新增路径和方法均为拟议设计，不表示仓内已存在。带“...”的是已确认模块中的包路径缩写；执行者进入任务时须解析并记录准确写入清单。
- minSdk 26 基础能力保留，完整能力按API/ROM/通道探测；arm64优先，x86_64回归。targetSdk调整必须伴随原生运行时验证，不能只为编译机械升级。
- 不覆盖11项既有资源删除；先核查再决定局部修正。不得清理、重建现有用户数据。
- 构建与Android依赖安装在真实Linux环境；当前Linux失败必须解决或明确受支持的构建通道，不用宿主报错当Linux结果。
- 面向用户资源中英双语；沿用MVI、导航、ui-kit、ServiceRegistry。不给模型创建隐式提权入口。
- 每任务形成可独立审查差异和验证记录；未获提交指令不执行commit。改测试前按仓内test-triage规则执行。
- 合约允许必要的显式数据升级；不长期保留重复控制链与猜测型fallback。临时实验路径有退出条件。

## 五项优先审查条件

1. 操作已派发但结果丢失：保留unknown与原operationId，不重复外部效果；T04/T08/T19/T23拥有测试。
2. 虚拟屏/tab同名重建：旧generation与refs绝不作用新目标；T09/T11/T12拥有测试。
3. 资产切换/数据库升级中断：原数据与最后健康环境可恢复；T00/T14/T17/T26/T39拥有测试。
4. A任务取消误杀B共享资源：所有释放按可信属主；T04/T16/T23/T31拥有测试。
5. 同UID扩展/任意shell绕过高层限制：权限边界如实说明，不能把逻辑API限制冒充OS隔离；T08/T24/T34拥有测试。

## 契约草案（由T03/T04首先冻结）

| 契约 | 拟议方法与字段 | 权威源 |
|---|---|---|
| CapabilityService | describe(scope): CapabilitySnapshot；suspend invoke(request, context): OperationReceipt | Kotlin能力层 |
| OperationContext | principal/conversationId/turnId/taskId/operationId/workspaceId/deadline/target | 可信调度器 |
| TaskService | create(spec): TaskId；start(id)；cancel(id)；get(id)；observe(id): Flow<TaskSnapshot> | 持久Task/Run日志 |
| ResourceLeaseService | acquire(owner,target,mode)；release(leaseId)；validate(leaseId,generation) | 单资源权威owner |
| WorkspaceService | resolve(id)；list/read/write；import/export；artifact register/open | Workspace repository |
| RuntimeService | describe(envId)；install/upgrade/remove；start/stop/probe | 组件清单+事务+真实进程 |
| TerminalRequest | environmentId、identity、remoteProfileId、cwd、owner | libterm适配层 |
| BrowserService | session/tab生命周期；observe/act；接管；全部带可信上下文 | BrowserSessionStore |
| SessionDriver | open/submit/cancel/observe/close + engine-specific payload | 每会话唯一引擎 |
| SavepointService | capture/record/diff/planRestore/applyRestore/export | blob与变更journal |

OperationReceipt中的execution=no/yes/unknown描述是否执行，不取代任务状态。枚举与方法最终定义由T03记录，后续任务只引用同一定义，不各自改名。

## 任务清单总览

| 任务 | 阶段 | 依赖 | 复杂度 | 交付 |
|---|---|---|---|---|
| T00 | P0 | 无 | M | 建立可复现基线与用户数据样本 |
| T01 | P0 | T00 | XL | 固定来源资产并验证关键平台可行性 |
| T02 | P0 | T00 | M | 确定工作台交互与架构决策 |
| T03 | P1 | T01, T02 | L | 建立能力与调用上下文契约 |
| T04 | P1 | T03 | L | 持久任务、运行与操作日志 |
| T05 | P1 | T03, T04 | L | 统一工作区、文件与工件引用 |
| T06 | P1 | T03, T04, T05 | M | 工具、MCP 与自动化共享能力调用 |
| T07 | P2 | T06 | XL | 统一设备通道与屏幕操作 |
| T08 | P2 | T07 | L | 范围策略、租约与跨入口校验 |
| T09 | P2 | T08 | XL | 虚拟屏生命周期与原生查看器 |
| T10 | P2 | T01, T08, T09 | XL | Rust 控制核心候选路径验证与切换 |
| T11 | P3 | T01, T05, T08 | XL | 浏览器宿主与数据隔离 |
| T12 | P3 | T11, T06 | L | 浏览器观察、动作与图像工件 |
| T13 | P3 | T02, T05, T09, T12 | L | 工作台基础与浏览器原生界面 |
| T14 | P4 | T01, T04, T05 | XL | 运行时资产安装事务与监督 |
| T15 | P4 | T14, T03 | XL | Bionic 工具链与PTY后端 |
| T16 | P4 | T15, T04 | L | 统一作业、终端归属与环境设置 |
| T17 | P5 | T01, T14, T15 | XL | Debian 准备、loader 与ldconfig兼容 |
| T18 | P5 | T17, T16, T06 | XL | Linux 会话、工具契约与开发链 |
| T19 | P6 | T04, T16 | L | 后台生命周期与任务恢复 |
| T20 | P6 | T19, T13 | XL | 悬浮交互、通知与统一等待输入 |
| T21 | P6 | T05, T20 | M | 文件来件、相机与跨页面附件 |
| T22 | P7 | T14, T15, T19, T03 | XL | 完整 Harness 引擎与受信任工作台 |
| T23 | P7 | T22, T04, T05, T06 | XL | 引擎会话适配与双引擎统一展示 |
| T24 | P7 | T16, T06 | XL | 扩展中心与Node扩展宿主 |
| T25 | P8 | T05, T14, T24 | XL | 文件保存点与配置扩展回退 |
| T26 | P8 | T14, T19, T25 | XL | 独立恢复、诊断、更新与维护 |
| T27 | P9 | T04, T06, T19 | XL | 确定性自动化引擎与调度 |
| T28 | P9 | T06, T19 | L | MCP增强、可选隧道与网络诊断 |
| T29 | P9 | T08, T16, T28 | L | 远程设备与设备租约 |
| T30 | P10 | T05, T06, T24 | L | 角色、记忆与角色工作区 |
| T31 | P10 | T30, T04, T19 | XL | 多Agent团队、群聊与游戏编排 |
| T32 | P10 | T09, T12, T30, T04 | XL | 统一规划、视觉执行与验证 |
| T33 | P10 | T14, T30 | XL | 本地模型资产与推理管理 |
| T34 | P11 | T13, T24, T25 | XL | MiniAPP受限运行与工件生命周期 |
| T35 | P11 | T34, T30 | L | 原生 AI Page 与页面动作 |
| T36 | P11 | T23, T24, T26 | XL | 订阅账号、模型能力与生成媒体 |
| T37 | P11 | T20, T21, T26, T31, T35, T36 | L | 界面整合、设置与启动个性化 |
| T38 | P10/P12 | T32, T29, T27, T33, T36 | L | 评测框架、故障注入与设备证据 |
| T39 | P12 | T37, T38, T18, T10 | XL | 升级、性能与正式交付闸门 |

复杂度S/M/L/XL只作风险分组，不代表天数或token数量。P0完成后按实际构建、资产和设备结果给出排期；不得把并行子代理数直接除以总工期。

## 逐任务实施

### T00：建立可复现基线与用户数据样本

**阶段：** P0。**依赖：** 无。**复杂度：** M。**功能：** 全局前置/发布条件。

**拟议写入与核查范围：**

- 现有：settings.gradle.kts、app/build.gradle.kts、gradle/wrapper/gradle-wrapper.properties。
- .github/workflows/release.yml；新增 scripts/verify-baseline.mjs。
- app/src/main/java/com/niki914/zafiro/app/conversation/ConversationDatabase.kt（检查，不先改 schema）。

**步骤：**

- [ ] 记录 HEAD、未提交删除与文件摘要；在独立实施分支/检出保留原状态，不执行清库或全盘 restore。
- [ ] 定位 gemini 资源删除的意图，在真实编译前选择恢复正确源资源或更换有效引用，单独审查。
- [ ] 核对 AGP/Gradle/JDK/compileSdk 与 Python/Chaquopy 真实要求；README 的 JDK17 与较新插件不直接当兼容结论。
- [ ] Linux 可用时建立同步构建入口；本机 Linux 不可用则修复同一环境或使用用户已有受支持 Linux 构建机/CI，不能假报本机通过。
- [ ] 准备匿名化旧会话、分支、模型配置、附件和工作区升级样本；核对当前安装 Zafiro 的签名身份。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 旧基线 assembleDebug 与相关单测真实结果；可导入/导出匿名样本；残余基线失败逐条登记。

### T01：固定来源资产并验证关键平台可行性

**阶段：** P0。**依赖：** T00。**复杂度：** XL。**功能：** D12、R01、R07。

**拟议写入与核查范围：**

- 新增 docs/porting/source-manifest.json、runtime-assets/manifest.json。
- 新增 scripts/runtime-probe/ 与 native/runtime-probe/。
- 来源：DSH scripts/source-build、native/phone-control-core、BrowserHostProfile。

**步骤：**

- [ ] 为无 Git 元数据的 DSH 源码生成逐文件内容摘要、来源说明和许可清单；不虚构 commit。
- [ ] 列齐 Node/Bash/PTY/loader/ldconfig/rootfs/DSH npm 包的精确版本、下载来源、SHA256、ABI、解包大小与构建方式。
- [ ] 在 Zafiro debug 包中做 Node 启动、PTY echo/resize、glibc loader 与 ldconfig cache 最小验证，记录 UID/SELinux/exit/signal。
- [ ] 验证 WebView Profile、专用后缀进程宿主、Surface/Activity 旋转与失联；核对 Android 当前官方约束后形成平台矩阵。
- [ ] 核对 Rust 控制核心真实可达入口和 JNI；用真实屏只读观察、受控测试页面动作验证，不以单测替代设备。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 每个探针有 Zafiro 包内运行证据；失败给根因与后续技术路径，P4/P5/Harness 不在可行性未明时承诺 ready。

### T02：确定工作台交互与架构决策

**阶段：** P0。**依赖：** T00。**复杂度：** M。**功能：** U01、U10。

**拟议写入与核查范围：**

- 新增 docs/architecture/fusion-decisions.md。
- app/src/main/java/com/niki914/zafiro/app/ui/nav/ZafiroPages.kt（拟修改）。
- 新增 docs/design/workbench-flows.md。

**步骤：**

- [ ] 输出手机与平板的对话/工作区/任务/角色/扩展/设置页面流。
- [ ] 定义任务浮层、浏览器目标、终端环境、虚拟屏与人工接管的统一可视状态。
- [ ] 冻结第一版 ADR：原生默认、Harness 可选、环境与身份分离、数据归属、资源容量与范围策略。
- [ ] 记录具体默认：首批单虚拟屏、browser 每会话最多8标签作为待压测起点，Node/Linux 按需安装；最终值由测量修订。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 用可点击原型或明确状态图走通建任务→观察→等待输入→停止→查看工件；没有不可达管理入口。

### T03：建立能力与调用上下文契约

**阶段：** P1。**依赖：** T01、T02。**复杂度：** L。**功能：** D01、D11。

**拟议写入与核查范围：**

- 新增 platform/api/src/main/kotlin/com/niki914/zafiro/platform/CapabilityService.kt。
- 新增同包 OperationContext.kt、OperationReceipt.kt、CapabilitySnapshot.kt。
- 修改 settings.gradle.kts、app/AppServices.kt。

**步骤：**

- [ ] 定义 CapabilityService.describe(scope):CapabilitySnapshot 与 suspend invoke(request, context):OperationReceipt。
- [ ] OperationContext 绑定 principal、conversationId、turnId、taskId、operationId、workspaceId、deadline、资源目标；身份由可信调用方生成，不由模型任填。
- [ ] Receipt 区分 accepted、execution=no/yes/unknown、终态/未终态、稳定 errorCode、artifactRefs；使用封闭类型而非松散真假值。
- [ ] 能力描述含参数 schema、只读/外部影响语义、并发类别、所需通道；schema 与适配器单一来源。
- [ ] 无跨进程共享 singleton 假设；为后续进程提供版本化 DTO/句柄与认证握手。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 契约 round-trip、unknown/取消/过期/重复操作行为测试；错误不伪装为正常工具文本。

### T04：持久任务、运行与操作日志

**阶段：** P1。**依赖：** T03。**复杂度：** L。**功能：** F02、R04。

**拟议写入与核查范围：**

- 新增 business/tasks/src/main/kotlin/com/niki914/zafiro/tasks/TaskService.kt、TaskStateMachine.kt、OperationJournal.kt。
- 新增 app/src/main/java/com/niki914/zafiro/app/tasks/TaskDatabase.kt、TaskRepository.kt。
- 修改 business/agent/AgentImpl.kt 与 AgentManagerImpl.kt 的调用接点。

**步骤：**

- [ ] 建立 Task/Run/Operation/ResourceLease；任务状态 queued/running/waiting-user/cancelling/completed/failed/interrupted/unknown。
- [ ] 用独立任务数据库起步，业务 ID 引用会话但不重写现有会话库；为后续升级注册真实 Migration。
- [ ] 定义 create/start/cancel/get/list/observe 与操作事件序号；取消受理不当终止完成。
- [ ] 建立 owner-aware ResourceLeaseService：屏幕、浏览器、终端、环境、扩展实例有属主与代次。
- [ ] 恢复时逐类检查真实进程/连接，不从持久 running 推断仍运行；unknown 外部效果不自动重做。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 落盘后重启恢复、事件顺序、重复请求与任务取消隔离；A会话停止不杀B的PTY/浏览器。

### T05：统一工作区、文件与工件引用

**阶段：** P1。**依赖：** T03、T04。**复杂度：** L。**功能：** U01。

**拟议写入与核查范围：**

- 新增 business/workspace/src/main/kotlin/com/niki914/zafiro/workspace/WorkspaceService.kt、ArtifactStore.kt。
- 修改 business/files 与 business/api/model/Attachment.kt、FileRef.kt。
- 新增 app/src/main/java/com/niki914/zafiro/app/workspace/WorkspaceRepository.kt。

**步骤：**

- [ ] 为 Workspace/Artifact 分配稳定 ID，记录路径/URI、MIME、字节数、摘要、产生任务、保留策略。
- [ ] 现有 SAF 与直接路径区分能力；URI-only目录不能虚构成可供Debian/POSIX工具直接使用的路径。
- [ ] 终端可执行文件工作区使用真实路径；受限 URI 采用显式导入/导出或同步镜像并处理冲突。
- [ ] 截图、下载、生成媒体、构建产物与文件引用走同一工件层；有界预览与完整文件分离。
- [ ] 统一路径规范化、符号链接与归档边界，定义配额与活动工件保留。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 大文件、Unicode路径、目录失效、SAF撤权、路径冲突与工件跨进程可读取；无半截覆盖。

### T06：工具、MCP 与自动化共享能力调用

**阶段：** P1。**依赖：** T03、T04、T05。**复杂度：** M。**功能：** H04。

**拟议写入与核查范围：**

- 修改 agent-runtime/.../buildin/BuiltinToolRegistry.kt、BuiltinToolExecutor.kt。
- 修改 agent-runtime/.../mcp/service/McpToolAdapter.kt。
- 新增 agent-runtime/.../capabilities/CapabilityToolAdapter.kt。

**步骤：**

- [ ] 现有工具逐项映射 CapabilityService，保留对话兼容名称但只维护一份执行实现。
- [ ] 工具注册基于环境能力与配置；不可用工具给可操作原因，避免一口气把全部schema塞入每轮。
- [ ] 审批调用既有 AgentControl/PermissionManager，用户选择的策略从UI持久配置读取；模型不能自改策略。
- [ ] 工具图片与文件返回 ArtifactRef；建立调用取消信号向底层传递并回读结果。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 同一浏览器/终端动作经原生工具和MCP返回同一语义；没有重复工具名或绕过范围的入口。

### T07：统一设备通道与屏幕操作

**阶段：** P2。**依赖：** T06。**复杂度：** XL。**功能：** D02、D03、D04、D05。

**拟议写入与核查范围：**

- 新增 platform/control/.../DeviceCapabilityService.kt、ChannelCapabilities.kt、DeviceOperationDispatcher.kt。
- 修改 business/permission 与 app/.../ZafiroAccessibilityService.kt。
- 修改 ScreenOperationAccessibilityBuiltin.kt、ScreenOperationShellBuiltin.kt、ScreenshotBuiltin.kt。

**步骤：**

- [ ] 抽取现有无障碍与shell执行为后端，整合DSH的Shizuku探针、连接代次、错误分类与截屏原语。
- [ ] 用真实探测分别记录树/输入/截图/多屏能力；授权成功不直接填满能力表。
- [ ] 定义观察ID与NodeRef绑定目标代次；截屏携带尺寸、rotation与坐标空间。
- [ ] Root仅在用户选择的Root通道执行；维护锁与root进程结果未知单列，不继承默认优先提权。
- [ ] 通道断开即时失效待派发引用；动作已派发后丢失结果记unknown。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 无障碍-only、Shizuku-only、Root-only、无权限四档分别验证；撤权/断连/横竖屏/大树测试。

### T08：范围策略、租约与跨入口校验

**阶段：** P2。**依赖：** T07。**复杂度：** L。**功能：** D06、D11。

**拟议写入与核查范围：**

- 新增 platform/control/.../ScreenScopePolicy.kt、ScreenLeaseService.kt、ObservationRegistry.kt。
- 修改 ShellBuiltin.kt 与 MCP执行上下文适配。
- 新增控制策略回归用例。

**步骤：**

- [ ] 明确真实屏/虚拟屏/全部及逐会话许可；新建会话必须由产品流程选择或继承用户明确策略，旧会话迁移记录生效范围。
- [ ] 在最终执行点核验scope、generation、lease与通道，而不是只在工具入口判断。
- [ ] shell执行可能绕过高层屏幕接口：明确分离任意shell授权与受限屏幕授权，不能宣称字符串过滤能形成完整沙箱。
- [ ] 人工接管持有独占屏幕租约；恢复前要求新观察，旧引用不再派发。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 真实屏禁止时所有受限设备接口拒绝；虚拟目标失效不触碰display0；任意shell的额外授权边界真实显示。

### T09：虚拟屏生命周期与原生查看器

**阶段：** P2。**依赖：** T08。**复杂度：** XL。**功能：** D07、D08、D09、D10。

**拟议写入与核查范围：**

- 新增 platform/control/.../display/VirtualDisplayService.kt、DisplayRegistry.kt、DisplayInputAdapter.kt。
- 新增 features/workbench/.../display/VirtualDisplayContent.kt。
- 修改Manifest中Shizuku服务组件与组合根。

**步骤：**

- [ ] 移植VdisplayController中的分配/释放/旋转/真实落点核查，去除DSH会话与Activity硬依赖。
- [ ] Surface、ImageReader、线程和用户viewer各有唯一属主；首批最多1屏，容量明确。
- [ ] 虚拟屏启动测试应用后回读真实display归属；输入前验证alias+generation。
- [ ] 实现预览、横竖屏、手动输入、接管/恢复、页面隐藏后的资源策略、空闲回收。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 创建→启动→观察→操作→接管→销毁完整闭环；10轮循环无泄漏趋势；重建旧引用失败。

### T10：Rust 控制核心候选路径验证与切换

**阶段：** P2。**依赖：** T01、T08、T09。**复杂度：** XL。**功能：** D12。

**拟议写入与核查范围：**

- 新增 native/control-core/ 与 platform/control/.../nativecore/NativeControlCore.kt。
- 新增隔离控制宿主适配与JNI打包脚本。
- 来源 native/phone-control-core 与 nativecontrol/。

**步骤：**

- [ ] 逐项核对已有nativecore和生产路由覆盖差异，建立同一契约下的后端实现。
- [ ] 调整JNI类名/包路径/ABI/UID与目录校验，不复用DSH进程私有状态。
- [ ] 对现有控制回归全量运行候选后端，补真实Shizuku/Root/虚拟屏设备证据。
- [ ] 只有同一目标全部必需功能通过才切权威实现；未通过则保持显式实验状态，功能本身仍由统一服务可用路径交付。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** JNI与真实动作一致、主线程无阻塞日志、取消/unknown/旧代次反证；无两个并发控制器。

### T11：浏览器宿主与数据隔离

**阶段：** P3。**依赖：** T01、T05、T08。**复杂度：** XL。**功能：** B01、B02、B08、B09。

**拟议写入与核查范围：**

- 新增 platform/browser/.../BrowserService.kt、BrowserSessionStore.kt、BrowserIsolationPolicy.kt。
- 新增BrowserRendererHost.kt、BrowserNavigationPolicy.kt；必要时BrowserRendererService.kt与AIDL。
- 修改 app/MainActivity.kt 的窄宿主接点及Manifest。

**步骤：**

- [ ] 从BrowserHost抽离会话/tab模型、导航策略、Profile与renderer lifecycle，不复制MainActivity整体。
- [ ] 定义createSession/listTabs/open/select/close；同会话最多8tab为起始容量，跨会话目标由context确定。
- [ ] 实测MULTI_PROFILE与setProfile回读；fallback明确共享粒度，不允许把多个会话登录态混用且伪称隔离。
- [ ] 浏览器网页、Harness受信任工作台、MiniAPP与HTML预览使用不同策略与数据域。
- [ ] 页面渲染进程崩溃失效refs并可重开，主对话不退出。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 两个会话Cookie/Storage隔离、恶意导航/ServiceWorker边界、旧WebView与进程死亡；默认认证不泄漏。

### T12：浏览器观察、动作与图像工件

**阶段：** P3。**依赖：** T11、T06。**复杂度：** L。**功能：** B03、B04、B05、B06、B07。

**拟议写入与核查范围：**

- 新增 platform/browser/.../BrowserSnapshot.kt、BrowserRefRegistry.kt、BrowserActionDispatcher.kt。
- 新增平台脚本resources/browser/；新增agent-runtime浏览器工具适配。
- 来源BrowserHost、BrowserTabResources、browser contract。

**步骤：**

- [ ] 抽出DOM/ARIA快照脚本并版本化，nodes有界且每次观察标注tab/pageGeneration。
- [ ] 实现click/type/press/scroll/navigate/back/forward/reload/getText/wait/screenshot。
- [ ] 节点在dispatch前再校验；不可见/禁用/已替换元素拒绝或重新观察，不做猜测性坐标点击。
- [ ] 身份与视口档通过真实feature应用，UA-CH无支持则报告；截图、letterbox与输入共享坐标变换。
- [ ] 下载、弹窗、新tab、权限请求经可信原生流程关联task，文件进入ArtifactStore。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 稳定fixture覆盖表单、iframe边界、导航、DOM变化、超时、中文输入与截图坐标；真实网站只作补充证据。

### T13：工作台基础与浏览器原生界面

**阶段：** P3。**依赖：** T02、T05、T09、T12。**复杂度：** L。**功能：** B10、U01。

**拟议写入与核查范围：**

- 新增 features/workbench/.../WorkbenchRoute.kt、WorkbenchViewModel.kt、WorkbenchState.kt。
- 新增文件/工件/浏览器/虚拟屏面板组件。
- 修改ZafiroPages.kt、ZafiroPageContent.kt、NavigationDrawer.kt。

**步骤：**

- [ ] 沿用ui-kit导航/弹窗/设置规范，把文件、浏览器、屏幕作为同工作区的面板。
- [ ] 状态包含选中workspace、展示tab、执行目标、手动接管与后台活动；UI不直接管理任务进程。
- [ ] 手机分页面板与平板分栏均可进入同任务；页面重建恢复视图状态但不重复执行命令。
- [ ] 原先被移除的DeveloperWorkbench只参考需求，不直接恢复依赖缺失的旧代码。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 用户从对话打开浏览器/屏幕/文件再返回，任务仍运行；手动接管目标与工具目标明确。

### T14：运行时资产安装事务与监督

**阶段：** P4。**依赖：** T01、T04、T05。**复杂度：** XL。**功能：** R01、R10、R11、R12。

**拟议写入与核查范围：**

- 新增 platform/runtime/.../RuntimeService.kt、RuntimeInstaller.kt、RuntimeManifest.kt、RuntimeSupervisor.kt。
- 新增RuntimeTransaction.kt、RuntimeHealthProbe.kt、RuntimeStoragePolicy.kt。
- 新增scripts/build-runtime-assets.mjs与runtime-assets清单。

**步骤：**

- [ ] 将DSH引擎快照事务泛化为Zafiro组件事务；用户数据与工厂资产目录分离。
- [ ] 下载/续传/解包/摘要/空间检查/active切换/previous保留/健康提交形成可恢复日志。
- [ ] 进程由pid+启动身份/随机实例令牌等可靠证据绑定，不仅凭端口或pid复用认领。
- [ ] 清理只针对已登记资产、缓存和废弃stage；不能遍历删除用户工作区。
- [ ] supervisor独立于Activity，启动超时、失败退避、用户显式重试均有终态。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 每个事务边界中断后重启恢复；坏包/链接逃逸/低空间/已占端口/孤儿进程不会破坏健康版本。

### T15：Bionic 工具链与PTY后端

**阶段：** P4。**依赖：** T14、T03。**复杂度：** XL。**功能：** R02、R03。

**拟议写入与核查范围：**

- 新增 libs/libterm/libterm-backend-termux/.../TermuxTerminalBackend.kt。
- 修改libterm RuntimeBackendFactory.kt，新增TerminalEnvironment.kt。
- 新增native/pty或复用已验证PTY依赖；原生终端UI接workbench。

**步骤：**

- [ ] 按Zafiro app私有prefix重新构建/重定位工具链与共享库；验证exec链和APK native库要求。
- [ ] 保持身份User/Su/Shizuku/Ssh与environment独立，不把Debian塞进身份枚举。
- [ ] PTY支持UTF-8分片、ANSI、输入、SIGINT/TERM、窗口resize、退出和有限背压。
- [ ] 环境缺失时显示安装流程与状态，不悄悄调用外部Termux；系统shell继续作为原有可选后端。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 在Zafiro包内真实bash/node/git、交互程序、中文输出、PTY resize/EOF；手机无外装Termux仍通过。

### T16：统一作业、终端归属与环境设置

**阶段：** P4。**依赖：** T15、T04。**复杂度：** L。**功能：** R04、R05、R12。

**拟议写入与核查范围：**

- 修改TerminalSessionPool.kt与TerminalToolResponse.kt。
- 新增business/tasks/.../JobService.kt、OutputCursor.kt。
- 新增运行环境设置与原生终端面板。

**步骤：**

- [ ] 引入TerminalRequest(environment,identity,cwd,owner)、JobId、输出字节游标、exitCode/signal。
- [ ] 复用现有tenant归属并替换仅4位短句柄为内部稳定ID+用户短别名；别名碰撞不影响授权。
- [ ] 工具超时可按显式模式转后台，UI/工具/调度共享JobService；持久session与一次执行分开。
- [ ] 提供工具链状态、配方导出、缓存容量、环境停止和终端清单。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** A/B并行终端、后台任务完成通知、输出大于预览上限、关闭页面不杀任务、取消只作用指定进程组。

### T17：Debian 准备、loader 与ldconfig兼容

**阶段：** P5。**依赖：** T01、T14、T15。**复杂度：** XL。**功能：** R06、R07、R10。

**拟议写入与核查范围：**

- 新增 platform/runtime/.../linux/LinuxInstaller.kt、LinuxRuntimeProbe.kt。
- 新增native/linux-loader、native/linux-asset-codec、native/linux-rootfs-verifier（按来源核验）。
- 来源LinuxAssetPrepare、LinuxRootfsBlocks、bionilux适配脚本。

**步骤：**

- [ ] 补齐运行时插件与rootfs真实来源；不能只凭bootstrap源码当运行环境完整。
- [ ] 以Zafiro ABI/prefix/UID/文件权限和SELinux环境运行rootfs准备。
- [ ] 针对当前Bad system call记录实际崩溃二进制、syscall/信号、loader/ldconfig版本和兼容层，不盲换libc或再次嵌套proot。
- [ ] 完成包数据库、glibc动态加载与缓存生成；准备失败保留诊断且不发布ready。
- [ ] 安装/更新/卸载不删除共享工作区，不让root变更使app UID失去目录所有权。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 真实rootfs冷装、二次启动、坏缓存与准备中断恢复；glibc程序运行且环境状态与退出码一致。

### T18：Linux 会话、工具契约与开发链

**阶段：** P5。**依赖：** T17、T16、T06。**复杂度：** XL。**功能：** R08、R09。

**拟议写入与核查范围：**

- 新增libs/libterm/libterm-backend-linux/.../LinuxTerminalBackend.kt。
- 新增agent-runtime Linux工具与环境提示词适配。
- 新增scripts/recipes/debian-devtools.json与构建样例fixture。

**步骤：**

- [ ] Linux命令与session明确区分；cwd/env按session保留，单次命令不伪称全局export持久。
- [ ] 共享工作区映射有证据且保留真实路径语义，/usr等Linux路径不得误指Android宿主。
- [ ] 固定适用于arm64/x86_64的JDK/SDK/Gradle/原生构建工具链；aapt2等宿主架构差异单独核验。
- [ ] 用许可明确的小型Android fixture在Linux真正编译生成APK工件；若某ABI无可用工具，记录并实现受支持的远端构建通道，不能冒称本机成功。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** apt依赖、glibc校验、session export、真实编译/产物检查、长构建取消与进程清理。

### T19：后台生命周期与任务恢复

**阶段：** P6。**依赖：** T04、T16。**复杂度：** L。**功能：** U05、R11。

**拟议写入与核查范围：**

- 修改AgentRuntimeService.kt、existing resident notification service接点。
- 新增business/tasks/.../TaskRecoveryCoordinator.kt。
- 新增/调整Manifest foreground service类型与BootReceiver。

**步骤：**

- [ ] 前台服务只在允许启动场景拉起，按能力需求选择正确服务类型；核对当前目标Android约束。
- [ ] 保留后台任务持久状态，切前后台/Activity重建不重复start。
- [ ] 进程丢失时按operation journal分类interrupted/unknown；已派发效果不盲重试。
- [ ] 启动/恢复策略由用户设置；开机恢复不等同于自动重做外部消息/点击。
- [ ] 长时保活有电量/热量/内存测量，用户停止可最终释放服务。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 锁屏、切App、进程杀死、普通重启与强停区别覆盖；恢复记录可解释且无重复外部效果。

### T20：悬浮交互、通知与统一等待输入

**阶段：** P6。**依赖：** T19、T13。**复杂度：** XL。**功能：** U03、U04。

**拟议写入与核查范围：**

- 修改app/overlay/FloatingBallOverlayManager.kt与remote-view/floatingball状态。
- 修改ResidentNotificationManager.kt、TurnNotificationManager.kt。
- 新增统一UserInteractionService.kt与task待答模型。

**步骤：**

- [ ] 以Zafiro现有MVI浮球扩展输入、任务历史、工具卡、任务选择和快速停止；借用DSH纯几何/动效逻辑。
- [ ] 用户提问与权限审批分类型，不让问答文字变成审批通过；通知/浮窗/主界面共享request ID。
- [ ] 首个有效回复原子结算，已关闭请求的迟到点击无效；多问题答案保存与普通草稿隔离。
- [ ] 处理IME、旋转、文件选择期间焦点租约、触区、系统返回、减少动画偏好。
- [ ] 前台延后通知按真实持久队列结算，不宣称跨系统通知exactly-once。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 从通知/浮窗各走一次任务回答与停止；双入口并发回复只结算一次；输入法与系统picker不丢稿。

### T21：文件来件、相机与跨页面附件

**阶段：** P6。**依赖：** T05、T20。**复杂度：** M。**功能：** U02。

**拟议写入与核查范围：**

- 修改app/AndroidManifest.xml与FilesService。
- 新增business/workspace/.../IncomingFileQueue.kt。
- 新增分享处理Activity或现有MainActivity窄入口。

**步骤：**

- [ ] 接收ACTION_SEND/SEND_MULTIPLE/VIEW并做MIME、名称、大小、URI授权及流式拷贝。
- [ ] 来件进入可选目标会话草稿，未选目标不自动发消息。
- [ ] 相机/相册/文件picker以独立request标识绑定；旋转后回执不会写入新会话。
- [ ] 临时源TTL与工件保留分开，活动草稿与未认领来件不被缓存清理误删。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 多附件、大文件、撤销选择、URI撤权、切会话、旋转、重复Intent与进程重建。

### T22：完整 Harness 引擎与受信任工作台

**阶段：** P7。**依赖：** T14、T15、T19、T03。**复杂度：** XL。**功能：** H01、H03。

**拟议写入与核查范围：**

- 新增integrations/harness/.../HarnessRuntime.kt、HarnessEndpoint.kt、HarnessConsoleHost.kt。
- 新增Harness固定依赖清单与构建插件适配目录。
- 修改运行引擎选择与Manifest trusted console组件。

**步骤：**

- [ ] 从可重建来源生成固定DSH版本资产；运行HOME、profile和用户插件目录属于Zafiro。
- [ ] Node只启动一个明确实例，健康包括认证与核心API结构；端口可变，由端点文件/IPC发布。
- [ ] 实现受信任完整工作台WebView，返回/附件/认证/下载与生命周期接Zafiro服务。
- [ ] 不用当前DSH安装目录作生产依赖，不改当前运行Harness的文件。
- [ ] 关闭Harness不停止原生对话、浏览器平台服务和其他用户作业。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 冷启动/停止/重启、无网络已装启动、坏插件安全入口；真实原版DSH插件在固定版本内跑通。

### T23：引擎会话适配与双引擎统一展示

**阶段：** P7。**依赖：** T22、T04、T05、T06。**复杂度：** XL。**功能：** H02、H04、H09。

**拟议写入与核查范围：**

- 新增integrations/harness/.../HarnessSessionAdapter.kt、HarnessEventProjection.kt、ZafiroPlatformBridge.kt。
- 修改business/api引擎选择契约、AgentManager和会话索引。
- 新增Harness平台代理插件TypeScript入口与版本握手。

**步骤：**

- [ ] 为Native/Harness定义共同的最小SessionDriver：open/submit/cancel/observe/close；保留引擎特有事件和功能。
- [ ] 原始Harness事件序号与eventId作为投影幂等键；工具调用/结果、thinking、附件与分支不丢。
- [ ] TaskService保存envelope，Harness保留其会话真源；禁止Room与session日志双写真源。
- [ ] 平台桥采用有认证的本地IPC/受限loopback服务，绑定runtimeInstance与conversation mapping；只暴露允许的能力。
- [ ] 原生UI遇不支持投影的插件专属面给明确工作台入口，不能吞事件；切引擎需新会话或显式上下文导出。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 真实工具回合、流断线重连、取消竞态、附件、分支、两引擎并行；同屏资源租约跨引擎有效。

### T24：扩展中心与Node扩展宿主

**阶段：** P7。**依赖：** T16、T06。**复杂度：** XL。**功能：** H05、H06、H07、H11、F16。

**拟议写入与核查范围：**

- 新增integrations/extensions/.../ExtensionManifest.kt、ExtensionService.kt、NodeExtensionHost.kt。
- 扩展现有SkillApi/McpServiceSettings；新增扩展管理Compose页面。
- 新增extensions/zafiro-extension-api与受管Node启动器。

**步骤：**

- [ ] 分别建模Skill/MCP/Zafiro Node/DSH plugin，不用一个install按钮隐藏不同安装要求。
- [ ] 扩展清单schemaVersion、hostApiRange、entrypoint、permissions、dependencies、integrity与来源固定。
- [ ] 事务安装/启停/更新/卸载/配置schema/失败隔离，复用RuntimeInstaller和Savepoint的可恢复基础。
- [ ] Zafiro Node宿主只提供版本化JSON-RPC能力；原生扩展/Skills/MCP部分可独立交付，DSH插件部分在T23完成后联调，只在真实Harness内运行。
- [ ] 内容库按用户选择导入和工具适配；不把整个agents/skills/superpowers塞进默认提示词。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 各类型至少一个真实扩展、缺依赖、版本不符、启动崩溃、更新回退；重启后状态与UI一致。

### T25：文件保存点与配置扩展回退

**阶段：** P8。**依赖：** T05、T14、T24。**复杂度：** XL。**功能：** H12。

**拟议写入与核查范围：**

- 新增business/workspace/.../savepoint/SavepointService.kt、ChangeSet.kt、RestorePlanner.kt。
- 新增content-addressed blob store与导出/恢复工具。
- 参考vendor/dsh-undo-savepoint纯核心。

**步骤：**

- [ ] Agent编辑类工具先记录before-image、实际提交后记录after-hash，并关联turn/op。
- [ ] 终端任意命令不能只凭FileObserver保证完整变更：对声明受跟踪目录做快照或要求受控写入口；未知覆盖明确标未跟踪。
- [ ] 回退前比较当前hash与记录after-hash，冲突需选择；不能覆盖用户之后修改。
- [ ] 配置/插件/运行资产保存点与工作区文件保存点分域；真实密钥留本机受保护存储，导出脱敏或用户显式加密。
- [ ] 说明文件回退不撤销外部发信/点击/支付等系统外效果；不自动改会话事件历史。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 新增/改/删/重命名、并发用户修改、大文件配额、符号链接、导入坏包、密钥脱敏与中断恢复。

### T26：独立恢复、诊断、更新与维护

**阶段：** P8。**依赖：** T14、T19、T25。**复杂度：** XL。**功能：** U06、U07、U08、U09、D05、R10。

**拟议写入与核查范围：**

- 新增platform/runtime/.../recovery/RecoveryService.kt、RecoveryJournal.kt。
- 新增app/.../recovery/RecoveryContent.kt、DiagnosticsExport.kt、UpdateService.kt。
- 来源UndoGate/Repair/LogSanitizer/UpdateChecker/RootOwnershipJobs。

**步骤：**

- [ ] 原生恢复页不依赖Harness/Node/坏扩展；可查看失败、禁用扩展、恢复已知健康、重新准备环境。
- [ ] 确定性诊断与修复先可用，可选修复Agent复用原生模型能力但不依赖待修插件。
- [ ] 日志按白名单与稳定错误码导出，测试Authorization/Cookie/token/URL凭据脱敏。
- [ ] APK更新校验实际Zafiro签名、ABI、版本、摘要；环境更新单独事务，不复制DSH发布地址。
- [ ] 升级失败不清用户数据；降级只能走已验证导出/恢复，不调用destructive downgrade当正常策略。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 故意坏Node/扩展/缓存后主App恢复页可用；坏包拒绝、网络失败有终态、日志无测试秘密、回退可重启。

### T27：确定性自动化引擎与调度

**阶段：** P9。**依赖：** T04、T06、T19。**复杂度：** XL。**功能：** F01、F02。

**拟议写入与核查范围：**

- 新增business/automation/.../AutomationService.kt、AutomationInterpreter.kt、AutomationScheduler.kt。
- 新增AutomationDatabase实体/迁移、Android alarm/work adapters。
- 参考DroidBridge runtime automation_*。

**步骤：**

- [ ] 定义触发：一次/间隔/RRULE带时区/事件；步骤：调用/顺序/条件/有限重复/延时/状态。
- [ ] 执行复用CapabilityService与TaskService；参数模板有类型校验和版本。
- [ ] 定义missed-run策略默认coalesce latest、同自动化不重叠；需要精确闹钟时显示权限与能力，不能静默声称准点。
- [ ] 事件去抖与游标持久，循环/总时长/运行次数有界；任务可查看与取消。
- [ ] 为开机/时区/DST/应用强停后的调度差异建可解释状态。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 可控时钟单测与真实设备定时任务；DST缺失/重复时刻、重启、离线、权限丢失与失败步骤终态。

### T28：MCP增强、可选隧道与网络诊断

**阶段：** P9。**依赖：** T06、T19。**复杂度：** L。**功能：** F03、F04。

**拟议写入与核查范围：**

- 扩展现有McpServiceImpl.kt/McpToolAdapter.kt。
- 新增integrations/mcp/.../McpAccessPolicy.kt、TunnelAdapter.kt。
- 新增平台DNS/TCP/TLS诊断及文件工具适配。

**步骤：**

- [ ] 复用既有Streamable HTTP服务，工具schema和权限与原生入口一致。
- [ ] 明确loopback与远端暴露配置、令牌、Origin/Host检查；敏感调用仍通过真实授权服务。
- [ ] 隧道单列adapter与服务能力探测，不把README中的远端服务永久可用当事实。
- [ ] DNS/TCP/TLS等诊断有超时/取消/结果大小边界；Root网络功能独立可用性与显式入口。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 真实外部MCP客户端发现/调用/取消与错误协商；未登录隧道状态真实；失效凭据不泄漏日志。

### T29：远程设备与设备租约

**阶段：** P9。**依赖：** T08、T16、T28。**复杂度：** L。**功能：** F05、F06。

**拟议写入与核查范围：**

- 新增integrations/devices/.../RemoteDeviceAdapter.kt、AdbDeviceAdapter.kt、DeviceFleet.kt。
- 参考mobile-mcp Robot/AndroidRobot与OpenGUI device-fleet。
- 新增workbench远端设备选择与观察页。

**步骤：**

- [ ] 统一目标标识本机real/virtual和远端device，避免同名screen混淆。
- [ ] ADB只访问用户已配置的远端/本机无线通道；连接与授权状态分别报告。
- [ ] iOS通过远端macOS/MCP等已有受支持宿主接入，不在Android本地执行Xcode链。
- [ ] 独占设备lease、截图代次、手动接管与子Agent任务归属统一。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 至少一个远端Android完整动作；未连接/断线/旧目标/人工接管；iOS仅在真实远端可用时标已验证。

### T30：角色、记忆与角色工作区

**阶段：** P10。**依赖：** T05、T06、T24。**复杂度：** L。**功能：** F11。

**拟议写入与核查范围：**

- 新增business/roles/.../RoleService.kt、RoleProfile.kt、RoleMemoryScope.kt。
- 新增RoleDatabase或独立实体存储与原生角色页面。
- 参考MobileClaw Role与MemoryContextBuilder。

**步骤：**

- [ ] 角色包含模型route、persona、工具集合、Skill集合、记忆命名空间、工作区和默认预算。
- [ ] 复用现有分层提示词引擎，记录每层来源；角色内容不能改平台授权。
- [ ] 角色记忆区分临时任务/显式长期/待验证推断/敏感；敏感信息不默认写入通用prompt。
- [ ] 支持角色创建/编辑/导入导出/禁用/删除与会话绑定，不复制独立LlmGateway。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 角色A/B模型与记忆隔离、导出凭据脱敏、编辑只影响后续回合、旧会话可读。

### T31：多Agent团队、群聊与游戏编排

**阶段：** P10。**依赖：** T30、T04、T19。**复杂度：** XL。**功能：** F12、F13。

**拟议写入与核查范围：**

- 新增business/roles/.../team/TeamCoordinator.kt、SharedTaskBoard.kt。
- 新增business/roles/.../group/GroupSession.kt、GameDirector.kt、VisibilityPolicy.kt。
- 扩展AgentManager.createTaskAgent使用面与原生团队页面。

**步骤：**

- [ ] 多Agent共用任务板但每个有独立会话与模型/工具/预算；父子取消、依赖与产物引用明确。
- [ ] 写入范围冲突只作建议不能当文件锁；重要工作区写入使用真实冲突检查。
- [ ] 移植发言顺序、投票、隐藏行动、出局与阶段状态；可见性由持久事实计算，不靠提示词保密。
- [ ] 会议/任务协作与游戏房间分模式，复用参与者与消息协议，规则不混入主执行引擎。
- [ ] 有单房间并发上限、上下文预算、停止和恢复，不以无限token作为设备资源假设。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 多角色真实回合、投票并列、断线恢复、退出角色不发言、隐藏信息不进其他角色请求。

### T32：统一规划、视觉执行与验证

**阶段：** P10。**依赖：** T09、T12、T30、T04。**复杂度：** XL。**功能：** F07、F09。

**拟议写入与核查范围：**

- 新增business/agent/.../planning/PlanService.kt、StepExecutor.kt、ResultVerifier.kt。
- 新增视觉模型路由与观察上下文适配。
- 参考OpenDroid ActionDispatcher/OpenGUI graph/mobile-use hierarchy。

**步骤：**

- [ ] 在现有引擎外建立planner/executor/verifier可组合策略，不移植多个完整AgentLoop互相嵌套。
- [ ] 计划步骤声明前置条件、目标、动作、可观察后置条件；结构化UI与视觉坐标共享目标。
- [ ] 反思限次数且以失败证据触发；完成结论需独立可观察条件，不用模型自报success。
- [ ] 系统动作、联系人消歧、Intent可用时使用明确原语，视觉仅在需要处参与。
- [ ] 模型route支持主规划/视觉执行/验证不同配置，记录实际模型与耗时。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 确定性fixture上计划→操作→验证→失败重规划→完成；错误点击和空成功文本均不能通过完成判定。

### T33：本地模型资产与推理管理

**阶段：** P10。**依赖：** T14、T30。**复杂度：** XL。**功能：** F10。

**拟议写入与核查范围：**

- 新增integrations/providers/.../local/LocalModelService.kt、LocalInferenceAdapter.kt。
- 新增端侧模型目录清单/下载/导入UI。
- 参考OpenDroid OnDeviceModelRegistry/LiteRT-LM manager。

**步骤：**

- [ ] 核对引擎SDK、模型格式、许可、ABI、内存与API版本；运行能力通过真实load验证。
- [ ] 下载续传/摘要/导入复用资产事务，状态downloading/verifying/loading/ready/failed明确。
- [ ] 端侧推理作为provider route接现有模型体系；并行度/上下文按设备测量而非宣称无限。
- [ ] 支持停止、卸载、存储配额和前台热量/内存反馈；不以API云模型冒充本地。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 至少一个许可明确的模型离线推理；坏模型、OOM边界、加载取消、卸载活动模型策略。

### T34：MiniAPP受限运行与工件生命周期

**阶段：** P11。**依赖：** T13、T24、T25。**复杂度：** XL。**功能：** F14、I06。

**拟议写入与核查范围：**

- 新增features/miniapps/.../MiniAppManifest.kt、MiniAppHost.kt、MiniAppCapabilityBridge.kt。
- 新增business/workspace工件版本与运行日志接口。
- 参考MobileClaw app_manager/Node runtime实际实现。

**步骤：**

- [ ] 核实可直接运行的Web/Node/Javet路径；选定首版Web资源包+窄能力API，Node型作为独立运行模式验证。
- [ ] 清单声明入口、资源、存储、网络与允许能力；MiniAPP与外网浏览器/控制台隔离。
- [ ] 实现创建/更新/验证/运行/日志/版本回退/导出/删除；Agent使用同一工件API。
- [ ] Node型MiniAPP不得宣称普通进程即安全沙箱；需要更强隔离时单独验证isolated process/远端能力边界。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 生成一个实际可操作MiniAPP，更新后数据保持，越权能力拒绝，坏包旧版可用，卸载清理范围正确。

### T35：原生 AI Page 与页面动作

**阶段：** P11。**依赖：** T34、T30。**复杂度：** L。**功能：** F15、I07。

**拟议写入与核查范围：**

- 新增features/miniapps/.../aipage/AiPageSchema.kt、AiPageRenderer.kt、AiPageActionDispatcher.kt。
- 新增Schema版本与验证fixture。
- 参考MobileClaw AiPageRuntime。

**步骤：**

- [ ] 定义有限组件schema：文本/列表/表单/按钮/图片/状态；复用ui-kit视觉体系。
- [ ] 事件只调用已登记窄能力并绑定页面/任务；不动态安装生成DEX。
- [ ] Schema验证、运行错误、状态恢复、版本更新和页面导出完整。
- [ ] 原生页面与Web MiniAPP分别说明支持范围与限制，工具选择由明确类型决定。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 真实生成页面→表单提交→任务执行→状态更新；坏schema、未知动作、旋转与进程恢复。

### T36：订阅账号、模型能力与生成媒体

**阶段：** P11。**依赖：** T23、T24、T26。**复杂度：** XL。**功能：** H08、H09、H10。

**拟议写入与核查范围：**

- 新增integrations/providers/.../subscriptions/SubscriptionProviderService.kt、CredentialVault.kt。
- 新增media/MediaGenerationService.kt与异步作业适配。
- 原生账号/模型配置页面与Harness provider代理。

**步骤：**

- [ ] 逐provider核对当前受支持认证流程；以公开文档/真实账号验证，不把源码中的历史私有端点当稳定接口。
- [ ] 凭据加密存储、刷新互斥、登出吊销/清理；默认不导入另一App私有凭据。
- [ ] Native路径可通过明确provider adapter或受管宿主代理；同一账号状态的权威源只能有一个。
- [ ] 图像生成/源图编辑/视频/X搜索调用真实服务，图像引用按顺序保留，长任务接JobService。
- [ ] 模型能力/effort/配额来自真实catalog与响应；刷新失败不覆盖已验证配置为虚假成功。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 每个声明支持provider真实登录与请求，至少一次源图编辑与异步媒体工件；过期/额度/取消/退出失败可见。

### T37：界面整合、设置与启动个性化

**阶段：** P11。**依赖：** T20、T21、T26、T31、T35、T36。**复杂度：** L。**功能：** U10、U01。

**拟议写入与核查范围：**

- 修改ui-kit有限扩展与app导航/设置/抽屉。
- 完善features/workbench、roles、extensions、tasks页面。
- 新增中英文资源与无障碍语义。

**步骤：**

- [ ] 将阶段页收敛为对话/工作区/任务/角色/扩展/管理一套完整导航。
- [ ] 统一主题、状态、错误、空态、操作回执、工具卡、工件卡和减少动画偏好。
- [ ] 启动视频等个性化可选且不阻碍启动诊断/恢复；展示安装体积与环境存储。
- [ ] 手机/平板/分屏/大字体/IME/系统返回全链；不留下旧工作台残缺入口。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 用户从新装到建任务/安装环境/操作浏览器/定时/角色/MiniAPP可连贯完成；中英文与辅助功能通过。

### T38：评测框架、故障注入与设备证据

**阶段：** P10/P12。**依赖：** T32、T29、T27、T33、T36。**复杂度：** L。**功能：** F08。

**拟议写入与核查范围：**

- 新增evaluation/任务fixture与模型/预算清单。
- 新增scripts/verify-fusion.mjs、设备验收脚本与证据schema。
- 按需初始化mobile-use评测子模块，保留来源版本。

**步骤：**

- [ ] 固定可重复任务集、成功判据、调用预算、模型版本/参数与设备环境，记录真实事件。
- [ ] 加入失败注入：进程死亡、网络断线、撤权、满盘、旧ref、跨会话取消、坏扩展与坏资产。
- [ ] 测试生成/修改前加载项目test-triage，保留能拦真实回归的测试，不刷镜像实现断言。
- [ ] 证据按buildId/ABI/设备/API/任务/op组织；未执行明确未执行，不能继承源仓PASS。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 完整用例矩阵输出pass/fail/blocked/uncovered四态；任何失败可定位到真实回执与当前构建。

### T39：升级、性能与正式交付闸门

**阶段：** P12。**依赖：** T37、T38、T18、T10。**复杂度：** XL。**功能：** 全局前置/发布条件。

**拟议写入与核查范围：**

- 完善CI/构建脚本与release-manifest。
- 更新README_CN.md、README.md、使用文档与依赖声明。
- 保存升级/恢复/性能/功能覆盖报告。

**步骤：**

- [ ] 从匿名旧版数据样本验证升级后会话/附件/角色/工作区/配置保留；签名与包名连续性单独验证。
- [ ] arm64真机和x86_64模拟器使用同一源码构建，核对所有native组件、源码来源、摘要与许可。
- [ ] 测量冷启动、RSS/PSS、后台idle、浏览器多tab、虚拟屏、Linux与Harness并发；按P0冻结预算验收。
- [ ] 72项功能台账逐项清点，未验收项不得在发布文案中声称支持；用户明确延期才转后续版本。
- [ ] 只准备可评审产物、变更记录、回退说明与验收报告；提交/安装/发布按当前明确指令执行。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 所有release gates通过；旧数据升级成功；无P0/P1阻断问题；用户可依据报告验收完整产品。

### T40：计划模式与长期目标驱动

**阶段：** P7。**依赖：** T04、T06、T23。**复杂度：** L。**功能：** G01、G02。

**拟议写入与核查范围：**

- 新增 agent-runtime/planning/PlanModeService.kt、GoalRecord.kt。
- 新增 business/tasks/goal/GoalDriver.kt。
- 扩展 Agent 状态机与设置页。

**步骤：**

- [ ] 计划产物为结构化步骤，含前置条件、验证条件、预估成本。
- [ ] 计划修改后执行前重新校验，差异需确认或显式策略放行。
- [ ] 目标跨轮持久：进度、预算、完成判据、暂停与终止。
- [ ] 轮次上限与预算耗尽时给终态，不无限续跑。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 计划生成→修改→确认→执行→完成/终止全链；预算耗尽有明确状态。

### T41：会话检索、标题与用量统计

**阶段：** P7。**依赖：** T04、T05、T23。**复杂度：** L。**功能：** G03、G04、G05。

**拟议写入与核查范围：**

- 新增 business/workspace/search/SessionSearchService.kt。
- 新增 app/conversation/SessionTitleJob.kt。
- 新增 business/usage/UsageLedger.kt。

**步骤：**

- [ ] 检索覆盖原生与 Harness 索引，结果带会话/轮次/片段。
- [ ] 标题由内容生成，可手动覆盖，失败回退首句并标记来源。
- [ ] 用量按会话/模型/工具记账，未知值标 unknown 不记 0。
- [ ] 检索与统计均不读取未授权会话。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 跨引擎检索、标题覆盖、用量与真实事件对账；越权检索拒绝。

### T42：子代理派生与跨 CLI 协作

**阶段：** P7。**依赖：** T23、T04。**复杂度：** XL。**功能：** G06、G07。

**拟议写入与核查范围：**

- 新增 business/agent/subagent/SubagentCoordinator.kt。
- 新增 integrations/subagent/CliSubagentAdapter.kt。
- 扩展 AgentManager.createTaskAgent。

**步骤：**

- [ ] 子代理独立上下文、独立预算、可取消、结果带引用。
- [ ] 并行子代理写入范围冲突只建议，不假称文件锁。
- [ ] 跨 CLI 子代理需真实二进制存在；Android ABI 不支持时明确拒绝。
- [ ] 子代理失败不污染父会话，父可决定重试或放弃。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 父子任务并行、取消、结果回收；缺少 CLI 时给出可操作原因。

### T43：程序化工具调用与持久 shell

**阶段：** P7。**依赖：** T06、T16、T23。**复杂度：** L。**功能：** G08、G09。

**拟议写入与核查范围：**

- 新增 agent-runtime/code-mode/ProgrammaticToolRunner.kt。
- 扩展 libterm 会话持久化与 agent-runtime ShellBuiltin。

**步骤：**

- [ ] 批量调用共享上下文，单个失败隔离并回传索引。
- [ ] 程序化调用与直接调用同一权限面，不绕过审批。
- [ ] 持久 shell 保留 cwd/env，进程组可取消，退出码可读。
- [ ] 取消信号透传到子调用，不留孤儿进程。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 批量十次调用含一次失败；持久 shell 跨三次调用保持 cwd。

### T44：后台作业与输出游标增强

**阶段：** P4。**依赖：** T04、T16。**复杂度：** M。**功能：** G10。

**拟议写入与核查范围：**

- 修改 business/tasks/JobService.kt。
- 新增 OutputCursorStore.kt 与 UI 作业面板。

**步骤：**

- [ ] 工具超时可按策略转后台，作业与工具调用共享 ID。
- [ ] 输出按字节游标增量读取，支持截断与完整导出。
- [ ] 作业完成/失败/取消进入通知与任务面板。
- [ ] 父任务取消时按策略终止子作业，不误杀共享会话。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 长命令转后台、增量读取、取消与退出码；跨会话不串输出。

### T45：文件搜索、补丁编辑与 LSP

**阶段：** P7。**依赖：** T05、T06。**复杂度：** L。**功能：** G11、G12。

**拟议写入与核查范围：**

- 新增 agent-runtime/tools/fs/FileSearchTool.kt、PatchEditTool.kt。
- 新增 integrations/lsp/LspSession.kt。
- 扩展工具注册与权限声明。

**步骤：**

- [ ] 搜索有界：路径、文件数、结果数、超时。
- [ ] 补丁编辑先校验上下文，失败不改文件，支持原子替换。
- [ ] LSP 需真实语言服务器；未安装时返回 unavailable 与安装指引。
- [ ] 所有写操作经工作区能力层，记录 before/after 摘要。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 十种补丁冲突场景不产生半截文件；无 LSP 时明确不可用。

### T46：Office 文档与交付物展示

**阶段：** P9。**依赖：** T05、T06。**复杂度：** L。**功能：** G13、G14。

**拟议写入与核查范围：**

- 新增 agent-runtime/tools/office/OfficeTool.kt。
- 新增 app/deliverables/DeliverableCard.kt。
- 复用 Chaquopy Python 文档构建。

**步骤：**

- [ ] docx/xlsx/pptx/pdf 生成后真实打开校验。
- [ ] 大文档落工件，聊天只显示卡片与摘要。
- [ ] 交付物记录来源任务、生成参数、版本。
- [ ] 生成失败保留错误与可复现参数，不产出半截文件。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 四类文档生成并可打开；交付物卡片可定位与导出。

### T47：工作树隔离与 Hooks

**阶段：** P9。**依赖：** T05、T14。**复杂度：** L。**功能：** G15、G16。

**拟议写入与核查范围：**

- 新增 business/workspace/worktree/WorktreeService.kt。
- 新增 integrations/hooks/HookRunner.kt。
- 新增设置页开关与审计。

**步骤：**

- [ ] 每任务独立工作树，基于指定 commit，冲突可见。
- [ ] 合并前做差异检查，失败保留原树。
- [ ] Hooks 支持前置/后置、超时、失败策略（阻断/告警/忽略）。
- [ ] Hook 执行记录脱敏，不执行未声明脚本。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 两任务并行工作树不互相覆盖；Hook 超时按策略收场。

### T48：命令系统与压缩策略

**阶段：** P7。**依赖：** T06、T23。**复杂度：** L。**功能：** G17、G18、G19。

**拟议写入与核查范围：**

- 新增 app/commands/CommandRegistry.kt。
- 扩展 agent-runtime/compaction/CompactPolicy.kt。
- 新增 ImageOffloadPolicy.kt。

**步骤：**

- [ ] 命令注册、参数提示、权限声明、可发现。
- [ ] 压缩阈值可配，压缩前保留可回看原文引用。
- [ ] 工具结果剪枝不破坏调用/结果配对。
- [ ] 大图卸载到工件，上下文只留引用与摘要。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 压缩后工具配对完整；大图卸载后模型仍可引用。

### T49：自动评审与轨迹视图

**阶段：** P10。**依赖：** T23、T32。**复杂度：** L。**功能：** G20、G21。

**拟议写入与核查范围：**

- 新增 business/review/AutoReviewService.kt。
- 新增 app/timeline/TrajectoryScreen.kt。

**步骤：**

- [ ] 评审按规则与模型两层，意见可执行、可忽略。
- [ ] 评审不阻断默认流程，除非用户开启严格模式。
- [ ] 轨迹按轮次展示思考、工具、产物、耗时。
- [ ] 轨迹数据来自权威事件，不重新推断。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 一次任务可回放完整轨迹；评审意见可定位到具体步骤。

### T50：实时共享、语音输入与思考展示

**阶段：** P11。**依赖：** T23、T36。**复杂度：** L。**功能：** G22、G23、G24。

**拟议写入与核查范围：**

- 新增 integrations/liveshare/LiveShareService.kt。
- 新增 app/voice/VoiceInputController.kt。
- 新增 app/chat/ThinkingRenderPolicy.kt。

**步骤：**

- [ ] 共享会话默认关闭，开启需双端确认与冲突规则。
- [ ] 语音输入真实转写、可编辑、错误可改。
- [ ] 思考原文与译文分离，不篡改模型输出。
- [ ] 语音与共享均有明确隐私提示与关闭入口。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 转写可编辑并发送；共享关闭时不产生网络同步。

### T51：联系人与通讯动作

**阶段：** P9。**依赖：** T07、T26。**复杂度：** L。**功能：** M01、M02。

**拟议写入与核查范围：**

- 新增 platform/control/contacts/ContactResolver.kt。
- 新增 platform/control/comms/CommsActions.kt。
- 扩展权限与确认流程。

**步骤：**

- [ ] 联系人消歧：多候选必须选择，不默认第一个。
- [ ] 电话/短信/邮件/IM 真实发送或明确不可用。
- [ ] 发送前确认策略可配，敏感联系人单独提示。
- [ ] 发送结果不可观测时标 unknown，不虚报成功。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 同名联系人要求选择；无 SIM/无权限时明确失败。

### T52：日程、提醒与通知智能

**阶段：** P9。**依赖：** T07、T20。**复杂度：** L。**功能：** M03、M04。

**拟议写入与核查范围：**

- 新增 platform/control/calendar/CalendarActions.kt。
- 新增 business/notification/intel/NotificationSummarizer.kt。

**步骤：**

- [ ] 日历/闹钟/计时器/提醒真实写入系统，权限缺失明确。
- [ ] 通知读取本地处理，摘要不外发。
- [ ] 自动回复需显式规则与联系人白名单。
- [ ] 通知内容不写入全局记忆。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 真实创建日程与闹钟；自动回复仅对白名单生效。

### T53：媒体控制与拍摄录屏

**阶段：** P9。**依赖：** T07、T05。**复杂度：** L。**功能：** M05、M06。

**拟议写入与核查范围：**

- 新增 platform/control/media/MediaController.kt。
- 新增 platform/control/capture/ScreenRecorder.kt。
- 复用现有相机与文件能力。

**步骤：**

- [ ] 播放状态回读真实验证，失败不报成功。
- [ ] 拍照/录像产出真实文件并进工件。
- [ ] 录屏为真实实现，不用模拟回执。
- [ ] 拍摄需前台可见或明确后台限制。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 播放/暂停状态可回读；录屏文件可播放。

### T54：外部服务深链与查询

**阶段：** P9。**依赖：** T06、T12、T26。**复杂度：** L。**功能：** M07、M08、M09、M10。

**拟议写入与核查范围：**

- 新增 platform/control/deeplink/DeepLinkRouter.kt。
- 新增 integrations/services/TravelQuery.kt、CommerceQuery.kt、PaymentGuard.kt。

**步骤：**

- [ ] 智能家居改为可验证深链或明确不做，删除搜索意图冒充。
- [ ] 出行/航班/快递查询真实返回或明确失败。
- [ ] 下单类停在确认页，不自动支付。
- [ ] 支付必须人工确认，结果不可观测标 unknown。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 深链打开目标页；支付路径无自动确认。

### T55：社交平台发布

**阶段：** P10。**依赖：** T36、T54。**复杂度：** L。**功能：** M11。

**拟议写入与核查范围：**

- 新增 integrations/social/SocialPublisher.kt。
- 新增凭据与审计适配。

**步骤：**

- [ ] 仅接真实 API 的平台启用，其余明确不支持。
- [ ] sandbox/mock 凭据不得在生产混用。
- [ ] 发布前预览与确认，排期可取消。
- [ ] 失败保留草稿与错误，不重复发布。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 真实账号发布一条测试内容；mock 凭据被拒绝。

### T56：系统设置与应用管理

**阶段：** P9。**依赖：** T07、T26。**复杂度：** L。**功能：** H12、H13。

**拟议写入与核查范围：**

- 新增 platform/control/settings/SystemSettingsActions.kt。
- 扩展 business/application/AppManager.kt。

**步骤：**

- [ ] 亮度/蓝牙/DND/壁纸真实生效。
- [ ] 受限项跳系统页并说明原因。
- [ ] 安装/卸载/冻结需确认，权限不足明确。
- [ ] 应用列表缓存可刷新，不返回过期结果。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 设置生效可回读；安装未知来源被正确拒绝。

### T57：文件、剪贴板与分享

**阶段：** P9。**依赖：** T05、T13。**复杂度：** M。**功能：** M14、M15。

**拟议写入与核查范围：**

- 新增 business/workspace/files/FileBatchOps.kt。
- 新增 platform/control/share/ShareBridge.kt。

**步骤：**

- [ ] 复制/移动/压缩/解压有界、可取消、不覆盖同名。
- [ ] 剪贴板读取敏感内容时提示。
- [ ] 分享目标显式选择，不静默默认。
- [ ] 文件操作记录来源与结果。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 批量操作中断不留半截；分享到指定应用。

### T58：硬件信息、宏与习惯建议

**阶段：** P9。**依赖：** T07、T27。**复杂度：** L。**功能：** M16、M17、M18。

**拟议写入与核查范围：**

- 新增 platform/control/deviceinfo/HardwareFacts.kt。
- 新增 business/automation/macro/MacroRecorder.kt。
- 新增 business/automation/routine/RoutineAdvisor.kt。

**步骤：**

- [ ] 硬件信息只读，不推断未测能力。
- [ ] 宏录制步骤可编辑，回放失败停在该步。
- [ ] 习惯建议需用户批准，不自动执行。
- [ ] 宏与自动化共用调度器与幂等键。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 宏录制回放成功与失败路径；建议未批准不执行。

### T59：记忆体系与敏感保险库

**阶段：** P10。**依赖：** T30、T25。**复杂度：** XL。**功能：** M19、M20、M21。

**拟议写入与核查范围：**

- 新增 business/memory/MemoryRouter.kt、ScopedMemoryStore.kt。
- 新增 business/security/SensitiveVault.kt。
- 新增 business/profile/UserProfileStore.kt。

**步骤：**

- [ ] 按 scope 与 confidence 分层，冲突按 C-19 规则。
- [ ] 敏感信息加密存储，默认不进提示词。
- [ ] 用户档案显式编辑优先于推断。
- [ ] 可查看来源、可删除、可导出（脱敏）。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 冲突记忆只注入高优先级；保险库内容不出现在导出明文。

### T60：语音唤醒、播报与本地化

**阶段：** P11。**依赖：** T36、T37。**复杂度：** L。**功能：** M22、M23、M24。

**拟议写入与核查范围：**

- 新增 app/voice/WakeWordGate.kt、TtsController.kt。
- 完善 values/values-en 资源。

**步骤：**

- [ ] 唤醒词依赖系统识别时明确标注，不称离线。
- [ ] 播报可打断、可静音、语言可选。
- [ ] 中英文资源完整，无硬编码用户文案。
- [ ] 语音权限缺失给引导，不静默失败。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 唤醒与播报真实可用或明确不可用；切换语言后文案完整。

### T61：角色卡与角色记忆

**阶段：** P10。**依赖：** T30。**复杂度：** L。**功能：** I01、I02。

**拟议写入与核查范围：**

- 新增 business/roles/RoleCardCodec.kt。
- 扩展 RoleService 与角色页面。

**步骤：**

- [ ] 角色卡导入导出带版本与来源。
- [ ] 角色记忆与关系独立存储，不混入全局。
- [ ] 角色删除保留工件，除非用户选择清理。
- [ ] 角色卡字段缺失有默认值与提示。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 导入导出往返一致；角色记忆隔离。

### T62：群聊、游戏与角色 Home

**阶段：** P10。**依赖：** T31。**复杂度：** XL。**功能：** I03、I04、I05。

**拟议写入与核查范围：**

- 新增 business/roles/group/GroupRuntime.kt。
- 新增 business/roles/games/GameDirector.kt。
- 新增 features/role-home/RoleHomeStore.kt。

**步骤：**

- [ ] 群聊发言顺序与可见性由状态机决定。
- [ ] 游戏规则含投票、出局、夜晚行动。
- [ ] 角色 Home 为结构化数据，非散文。
- [ ] 断线恢复后状态一致，隐藏信息不泄漏。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 一局完整游戏可复盘；Home 修改可持久化。

### T63：图像、视频、图标与贴纸生成

**阶段：** P11。**依赖：** T36、T05。**复杂度：** L。**功能：** I08、I09、I10、I12。

**拟议写入与核查范围：**

- 新增 integrations/media/ImageGenTool.kt、VideoGenTool.kt。
- 新增 features/sticker/StickerRepository.kt。

**步骤：**

- [ ] 真实模型调用，源图编辑保留引用顺序。
- [ ] 视频任务异步、可取消、有进度。
- [ ] 图标 512×512 输出并可应用。
- [ ] 贴纸来源与版权标注。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 各生成一次真实产物；取消不留挂起任务。

### T64：文档生成与页面构建

**阶段：** P11。**依赖：** T46、T34。**复杂度：** L。**功能：** I11、I13。

**拟议写入与核查范围：**

- 扩展 integrations/office。
- 新增 features/pagebuilder/PageBuildService.kt。

**步骤：**

- [ ] 文档类型与结构校验，失败给可复现参数。
- [ ] 页面可编辑、预览、回滚。
- [ ] 生成结果进工件并绑定任务。
- [ ] 页面动作只调用登记能力。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 四类文档与一个可交互页面端到端。

### T65：任务回放、配方与宏编排

**阶段：** P10。**依赖：** T27、T31。**复杂度：** L。**功能：** I14、I15。

**拟议写入与核查范围：**

- 新增 business/automation/recipe/RecipeStore.kt。
- 扩展 MacroRecorder 与调度器。

**步骤：**

- [ ] 成功任务沉淀为配方，参数化。
- [ ] 配方执行可重放、可取消、失败停在该步。
- [ ] 宏支持条件与有界循环。
- [ ] 配方含来源任务与版本。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 配方从真实任务生成并重放成功。

### T66：IM 机器人通道

**阶段：** P11。**依赖：** T28、T36。**复杂度：** L。**功能：** I16。

**拟议写入与核查范围：**

- 新增 integrations/im/ImChannelService.kt。
- 新增 webhook 与身份映射。

**步骤：**

- [ ] 飞书/Telegram/Discord 至少一个真实收发。
- [ ] 身份映射到本机会话，权限不越界。
- [ ] 消息内容不进全局记忆。
- [ ] 服务不可用时明确状态。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 外部 IM 发消息触发任务并收到回复。

### T67：主题个性化与技能市场

**阶段：** P11。**依赖：** T24、T37。**复杂度：** L。**功能：** I17、I18。

**拟议写入与核查范围：**

- 扩展 app/theme 与启动个性化。
- 新增 business/extensions/market/MarketClient.kt。

**步骤：**

- [ ] 主题、启动、字体、动画一致且可恢复默认。
- [ ] 市场展示来源、版本、许可、评分。
- [ ] 安装前校验清单与能力声明。
- [ ] 卸载清理登记目录，不动用户数据。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 安装/卸载一个市场技能；主题切换全页一致。

### T68：能力矩阵、审计与权限中心

**阶段：** P9。**依赖：** T07、T26。**复杂度：** L。**功能：** J01、J02、J03。

**拟议写入与核查范围：**

- 新增 app/settings/capabilities/CapabilityMatrixScreen.kt。
- 新增 business/audit/AuditLog.kt。
- 扩展权限设置页。

**步骤：**

- [ ] 每项能力显示可用/受限/未知与原因、来源、观测时间。
- [ ] 外部副作用可按任务与操作追溯。
- [ ] 授权/撤权/到期/作用域一页可见。
- [ ] 页面不缓存过期能力为可用。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 撤权后能力矩阵立即反映；审计可定位一次操作。

### T69：诊断包、安全模式与扩展冲突检查

**阶段：** P9。**依赖：** T24、T26。**复杂度：** L。**功能：** J04、J05、J06。

**拟议写入与核查范围：**

- 新增 platform/runtime/diagnostics/DiagnosticBundle.kt。
- 新增 platform/runtime/safe-mode/SafeModeService.kt。
- 新增 business/extensions/compat/CompatChecker.kt。

**步骤：**

- [ ] 诊断包白名单、脱敏、可分享。
- [ ] 安全模式禁用可疑扩展仍能启动。
- [ ] 版本/依赖/能力冲突可视化并阻止启用。
- [ ] 修复动作留审计与回滚点。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 坏扩展下安全模式可启动；冲突扩展被阻止。

### T70：配额、代理与远程设备管理

**阶段：** P11。**依赖：** T14、T29。**复杂度：** L。**功能：** J07、J08、J09。

**拟议写入与核查范围：**

- 新增 business/storage/QuotaService.kt。
- 新增 platform/network/proxy/ProxyService.kt。
- 扩展 integrations/devices/DeviceFleet.kt。

**步骤：**

- [ ] 只清缓存与登记临时目录，删除前校验路径。
- [ ] 代理/VPN 真实生效或明确仅应用内；不承诺绕过限制。
- [ ] 远程设备列表、租约、连接状态可见。
- [ ] 配额达到时阻止新任务并给清理入口。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 配额满时新任务被拒；设备断连状态正确。

### T71：多租户、备份、崩溃与性能

**阶段：** P9。**依赖：** T04、T26。**复杂度：** XL。**功能：** J10、J11、J12、J13。

**拟议写入与核查范围：**

- 扩展 AgentTenantContext 与资源池。
- 新增 business/backup/BackupService.kt。
- 扩展 CrashRecorder 与性能埋点。

**步骤：**

- [ ] 跨租户资源访问拒绝并审计。
- [ ] 备份导出不含明文凭据，可恢复验证。
- [ ] 崩溃记录脱敏、本地保存、不自动外发。
- [ ] 启动/内存/帧率/耗电有基线对比。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 跨租户访问被拒；备份恢复后会话完整。

### T72：无障碍、键盘与大屏适配

**阶段：** P12。**依赖：** T37。**复杂度：** L。**功能：** J14、J15、J16、J17。

**拟议写入与核查范围：**

- 完善 app/a11y 语义与对比度。
- 新增 app/input/ShortcutRegistry.kt。
- 调整 ui-kit 响应式布局。

**步骤：**

- [ ] TalkBack 可完整操作主流程。
- [ ] 快捷键可发现、可改、不冲突。
- [ ] 平板/折叠/分屏不破版。
- [ ] 深色、大字体、减少动画跟随系统。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 辅助功能扫描无阻断项；三种窗口尺寸回归。

### T73：隐私开关与数据删除

**阶段：** P11。**依赖：** T26、T37。**复杂度：** M。**功能：** J18。

**拟议写入与核查范围：**

- 新增 app/privacy/PrivacyCenter.kt。
- 扩展存储删除与同意记录。

**步骤：**

- [ ] 逐项开关：遥测、通知摘要、语音、共享、记忆。
- [ ] 删除可选择范围并二次确认。
- [ ] 撤回同意后相关功能停用而非静默继续。
- [ ] 删除结果如实报告，未删项列出。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 关闭遥测后无外发；删除后数据不可读。

### T74：媒体与文档处理

**阶段：** P10。**依赖：** T05、T06。**复杂度：** L。**功能：** K01、K02、K03、K04。

**拟议写入与核查范围：**

- 新增 platform/media/image/ImageOps.kt、document/DocumentParser.kt。
- 新增 platform/media/av/Transcoder.kt、code/CodeTools.kt。

**步骤：**

- [ ] 图片裁剪/压缩/OCR 有界，失败保留原图。
- [ ] 文档解析抽取文本与表格，超限截断并标注。
- [ ] 转码与字幕异步、可取消、不覆盖源文件。
- [ ] 二维码生成/识别真实可验证。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 四类真实输入产出可用结果；损坏文件报错不崩溃。

### T75：数据导出与开发工具

**阶段：** P10。**依赖：** T05、T13。**复杂度：** L。**功能：** K05、K06、K07、K08。

**拟议写入与核查范围：**

- 新增 business/workspace/export/DataExporter.kt。
- 新增 integrations/web/extract/Extractor.kt。
- 新增 integrations/dev/http/HttpClientTool.kt、db/DbQueryTool.kt。

**步骤：**

- [ ] 导出编码/分隔符可选，结果可打开。
- [ ] 抓取遵守限速与来源标注。
- [ ] HTTP 工具历史脱敏，禁止保存明文密钥。
- [ ] 数据库查询只读、限行、不暴露凭据表。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 导出文件可解析；越权表查询被拒。

### T76：日志聚合、调试注入与提示词库

**阶段：** P11。**依赖：** T26、T06。**复杂度：** L。**功能：** K09、K10、K11。

**拟议写入与核查范围：**

- 新增 platform/runtime/logs/LogAggregator.kt。
- 新增 integrations/dev/testkit/ToolInjection.kt。
- 新增 business/prompts/PromptLibrary.kt。

**步骤：**

- [ ] 错误按码聚合，可跳到会话与操作。
- [ ] 注入仅 debug 构建可用，release 强制关闭。
- [ ] 提示词版本、差异、回滚。
- [ ] 库变更不影响进行中的回合。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** release 包中注入入口不可用；提示词回滚生效。

### T77：模型对比、评测与预算

**阶段：** P11。**依赖：** T36、T71。**复杂度：** L。**功能：** K12、K13、K14。

**拟议写入与核查范围：**

- 新增 business/models/compare/ModelCompare.kt。
- 新增 business/models/eval/EvalHarness.kt。
- 新增 business/usage/budget/BudgetGuard.kt。

**步骤：**

- [ ] 同题多模型并行，结果并列展示。
- [ ] 评测固定用例与真实调用，记录成本。
- [ ] 预算超限停止并提示，不静默继续。
- [ ] 对比与评测不外发用户内容。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 一次双模型对比；预算耗尽任务停止。

### T78：会话编辑、分支与模板

**阶段：** P11。**依赖：** T41、T65。**复杂度：** L。**功能：** K15、K16、K17。

**拟议写入与核查范围：**

- 新增 app/conversation/branch/BranchDiff.kt。
- 新增 app/conversation/edit/MessageEditService.kt。
- 新增 business/tasks/template/TaskTemplateStore.kt。

**步骤：**

- [ ] 分支树可视化，差异可比较。
- [ ] 编辑重生成保留原记录，可回滚。
- [ ] 模板参数化，导入导出脱敏。
- [ ] 共享模板不含密钥与会话内容。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 分支对比准确；回滚到消息后状态一致。

### T79：插件脚手架与安全合规

**阶段：** P11。**依赖：** T69、T73。**复杂度：** L。**功能：** K18、K19、K20。

**拟议写入与核查范围：**

- 新增 integrations/dev/plugin/PluginScaffold.kt。
- 新增 business/security/monitor/AbuseMonitor.kt。
- 新增 business/compliance/RetentionPolicy.kt。

**步骤：**

- [ ] 脚手架生成可运行最小扩展，热加载失败可见。
- [ ] 敏感操作频率与越权尝试告警留证。
- [ ] 保留期策略可配，到期清理有日志。
- [ ] 按范围导出与删除，结果如实报告。
- [ ] 完成本任务最窄真实验证，检查相邻现有功能，输出差异与未覆盖项，交独立审查。

**验收产物：** 脚手架扩展可加载；保留期到期清理可追溯。

### 新增任务线（T40–T79）

- 编程与知识线：T40 → T41 → T42/T43 → T44 → T45/T46 → T47/T48；T49/T50 在 Harness 与模型治理稳定后接。
- 手机 OS 线：T51/T52/T53 并行起步，T54 接外部服务，T55 依赖社交凭据，T56–T58 接系统与自动化，T59 接记忆，T60 接语音。
- 角色与内容线：T61 → T62；T63 依赖真实媒体账号；T64 依赖文档与 MiniAPP；T65 接配方；T66 接 IM；T67 接市场。
- 治理线：T68/T69 在 T26 之后立即做，T70/T71 接配额与多租户，T72/T73 收口无障碍与隐私。
- 多模态与开发工具线：T74/T75 可并行；T76 依赖日志与调试基础；T77 依赖模型治理；T78 依赖会话检索与配方；T79 依赖安全与合规基础。

硬约束：T79 的合规导出与 T26 的诊断导出共用脱敏实现；T76 的调试注入只允许 debug 构建；T77 的预算守卫必须在工具派发前生效，不能事后记账。

## 实施顺序与并行规则

主依赖链：T00 → T01/T02 → T03 → T04/T05 → T06 → 各能力子系统。

- 设备线：T07 → T08 → T09；T10为独立候选内核验证，不能阻断现有可用控制路径的早期交付，但完整范围收尾时必须给出明确结果。
- 浏览器线：T11 → T12 → T13，与Bionic线可并行。
- 本机环境线：T14 → T15 → T16；Linux线T17 → T18。
- 后台体验线：T19 → T20 → T21。
- Harness线：T22 → T23 → T24的DSH适配部分；T24原生扩展部分只依赖T16/T06，可提前交付。
- 恢复线：T25 → T26；T14已经实现环境事务，不能等T26才做恢复基础。
- 自动化/远程线：T27与T28分别依赖统一能力和后台服务，彼此不阻塞；T29接设备适配。
- 角色线：T30 → T31；视觉执行T32、本地模型T33按依赖并行。
- 应用生成线：T34 → T35；账号/媒体T36可与之并行。
- 收口：T37、T38 → T39；所有范围条目核对通过才可完整发布。

建议人员/代理分工：平台契约与集成、Android设备与虚拟屏、浏览器、运行环境与原生资产、任务与恢复、原生工作台、角色/生成页面、验证。具体并行数受工具和机器资源限制，不假设当前会话具备可启动子代理的工具。

共享写点（settings.gradle.kts、AppServices、Manifest、导航、provider配置、ToolRegistry）由集成负责人串行合并；子任务只提交明确patch与接线需求，禁止多人同时整文件重写。

## 每任务的固定证据包

- 源代码来源与hash/commit、所触文件、合约版本、数据schema变化。
- 使用者入口与完整操作录像或步骤；工具结构化回执和真实工件。
- 代码验证、设备验证、真实模型验证分开；分别记录通过/失败/未执行及原因。
- 取消、失败、资源清理和用户数据保持的证据。
- 代码回退与数据恢复说明；不以git reset代替用户数据恢复。

## 自审与下一步执行

本计划是总体与工作包级实施方案。每个XL任务开始时先围绕本任务已核实接口补齐准确文件清单和少量可独立测试子步骤，不在全局尚未验证时编造最终实现。子计划不得删减本任务功能与验收；需要改变架构时更新ADR与影响范围。

推荐执行方式：先串行完成P0/P1契约和技术验证，再按互不重叠写入范围平行推进。当前用户只要求计划，因此本轮到规划、回读、自审结束；不启动T00之后的源码修改或设备安装。
