# 源码落地状态

更新：2026-11-23。状态：已修改源码，未编译、未运行JVM/Android测试、未安装。最终编译按用户要求交由用户执行。

## 本轮真正接入的调用链

### 1. AI浏览器

- AppServices注册BrowserService，实际实现为AndroidBrowserService；使用AndroidX WebKit 1.12.1。
- BuiltinToolRegistry注册17个browser_*工具，BuiltinToolGroups新增浏览器分组，原有工具开关可管理。
- BrowserBuiltin从当前AgentTenantContext取得owner；模型不能指定其他租户。MCP沿用同一服务与mcp-host归属。
- 工具实现：打开/列出/切换执行目标/关闭分页，导航/前进/后退/刷新，DOM快照/点击/输入，Enter表单提交/Tab焦点切换，滚动/正文/等待/截图/视口档位。
- 抽屉新增AI浏览器，使用现有导航、pageViewModel与Compose MVI。原生查看页可选分页、人工接管/交还、关闭。查看目标不改变Agent执行目标。
- WebView Profile按Agent隔离，页面无JavascriptInterface，不支持MULTI_PROFILE则明确不可用；不回落默认Cookie仓库。
- 快照有随机ref、page generation、DOM变更观察、URL校验、节点连接/禁用/遮挡校验。动作派发前消耗快照，取消或超时不保留可重放引用。
- 人工接管后Agent写操作拒绝；交还后需新快照。非接管状态阻止人工触摸与键盘事件进入网页。
- 页面按固定逻辑视口布局并等比显示，处理密度映射与Activity上下文释放。
- AgentSessionEngine新建、打开其他会话、关闭时回收所属分页；MCP停机后回收MCP分页。手动工作台分页由页面VM清理。

**真实边界：** 仍需Android设备验证。截图要求分页已显示且有尺寸，不返回后台空白图；不支持下载/文件上传、任意键盘语义、iframe/shadow DOM穿透、UA-CH档位。ServiceWorker网络默认关闭。本地IP/带凭据URL禁止，但这只是URL准入，不是防DNS重绑定的网络防火墙。浏览器状态暂不跨进程重启持久化。

### 2. 本地工具重复调用抑制

- LocalToolExecutor实际调用ToolCallLedger，再进入原本Builtin/Python执行与结果解码。
- 使用框架ToolCallContext.id；相同ID换工具或参数拒绝，相同ID重复返回原始缓存结果，在途拒绝重复派发。
- 取消/异常后以UNKNOWN封存；已派发的操作不因重试再次执行。
- 每执行器4096条记录容量、8MiB结果缓存；容量不足明确拒绝，结果被回收时不自动重做外部副作用。
- ToolRegistrySynchronizer在修改注册表之前检查Builtin/Python名称冲突；动态Python注册失败不留下半注册内存项。

**真实边界：** 只覆盖本地Builtin与Python路径；不覆盖Okia远端MCP的模型调用。日志是进程内，不承诺重启exactly-once，也没有完成持久TaskService。

### 3. 手机屏幕操作冲突保护

ScreenOperationAccessibilityBuiltin与ScreenOperationShellBuiltin实际进入同一个ScreenOperationCoordinator。观察/动作/等待/回读周期互斥；其他并发调用收到SCREEN_BUSY，不阻塞到执行过期动作。此入口也被MCP复用。

**真实边界：** 这不是跨App/任意shell的OS级锁，不覆盖其他应用或自行执行shell命令。虚拟屏、屏幕范围与长期任务租约尚未移植。

### 4. 修复上一批判定代码

- ToolNamespace多级provider从最后一个分隔点解析。
- ResourceLease原子维护槽位和反向索引；校验资源id；过期/抢占回收反向索引；保留代次栅栏，旧generation不能夺回新资源；显式retire才解除栅栏。
- ScreenLease复用同一资源租约内核，补owner回收和可信alias retire。
- ApprovalRace结算读具备可见性，已结算记录到期也可回收，校验ID与TTL边界。
- OperationJournal检查deadline、相同operationId参数绑定、派发/结算一致性、容量与owner回收；不再无限追加幂等键索引。
- SemVer校验前导零/空标识/超大数字预发布顺序，支持忽略build metadata；VersionRange拒绝倒置区间。
- SchedulerDedup禁止标识含分隔符，避免不同自动化生成相同键。
- 旧测试的journal时钟改为显式假时钟，避免固定deadline已过期导致全部测试错误。

其中EngineRouting、ExtensionCompat、完整ScreenLeaseRegistry仍未接完整业务；不能把所有纯逻辑类都算作功能交付。

### 5. 现有确定性资源阻断

原有gemini.png删除保持不动，Google provider改引用新增ic_google_provider.xml矢量；其余原有资源删除保持原样。

## 本轮已执行验证

| 检查 | 结果 |
|---|---|
| scripts/verify-browser-scripts.mjs | 12项通过；执行实际Kotlin文件里的JS脚本体，使用受控DOM替身 |
| 仓内.githooks/check.py规则扫描 | 覆盖已修改及未跟踪Kotlin；0项阻断，存在泛化异常等警告，详见本轮工具日志 |
| browser_strings.xml中英对齐 | XML可解析，资源键一致 |
| 新增/修改XML | 可解析 |
| git diff --check | 通过 |
| Kotlin/JVM测试 | 未执行 |
| Android编译/APK/设备验证 | 未执行，交由用户编译；未声称通过 |

回归测试已补：工具重试/换参/并发/取消UNKNOWN、屏幕冲突、旧代次抢占、跨资源id校验、journal容量/owner回收、审批回收、SemVer畸形、URL准入。遵循test-triage，测试的拦截对象是具体副作用/状态错误，不钉UI文案。

## 编译与验证入口

以下是建议命令，本轮没有执行：


gradlew :business:api:test
gradlew :agent-runtime:testDebugUnitTest
gradlew :app:assembleDebug

JS逻辑检查：node scripts/verify-browser-scripts.mjs。

## 剩余范围

176项计划没有全部实现。Linux/Bionic/PTY资产链、Harness、虚拟屏、持久任务、角色群聊、扩展与恢复等仍在计划中；本轮交付是已接线的浏览器第一批与真实执行冲突防护，不把未完成范围标成完成。任务台账仍保持planned，设备验收后再按实际粒度推进。
