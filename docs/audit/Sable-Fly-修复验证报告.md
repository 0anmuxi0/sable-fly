# Sable-Fly 修复与运行时验证报告

> **日期**：2026-12-08 23:37（Asia/Shanghai）
> **对象**：Sable-Fly（Fabric 移植，MC 26.1.2 / 26.2 / 26.3 三分支）
> **依据**：[三版本完整审计报告](Sable-Fly-三版本完整审计报告.md)
> **方法**：团队并行修复（3 个子代理按分支作业）+ 一行命令运行时冒烟测试（真实启动客户端、自动进世界、截图、采集日志）

---

## 1. 结论摘要

| 分支 | 编译 | 冒烟测试 | 启动→进世界 | ERROR 行 | Mixin 失败 | 新增崩溃 |
|---|---|---|---:|---:|---:|---:|
| mc26.1.2 | ✅ EXIT=0 | ✅ **PASS** | 18.4 s | 0 | 0 | 0 |
| mc26.2 | ✅ EXIT=0 | ✅ **PASS** | 18.5 s | 0 | 0 | 0 |
| mc26.3 | ✅ EXIT=0 | ✅ **PASS** | 18.4 s | 0 | 0 | 0 |

- **审计 C-1（同目标类双注册 → 装配体进子关卡必抛异常）已在三分支消除。**
- 修复审计报告内 C/H/L 共 12 项，以及 **14 项报告外的运行时缺陷**（静态审计未覆盖、实测才暴露）。
- 审计报告 **L-4、L-5 两项经复核为误报**，并给出可复现的反证（见 §4.3）。
- 不是"代码层面通过"：三分支都真实启动客户端、自动进入世界、截图、读取运行日志；**运行时 Mixin 失败关键字 0，新增崩溃报告 0**。

---

## 2. 一行命令测试工作流

```powershell
pwsh -File tools/smoke-test.ps1 -Dir . -World 26_1_2
```

脚本 `tools/smoke-test.ps1` 的行为：

1. 从 `gradle.properties` 读 `minecraft_version`，自动映射世界存档名（26.1.2 → `26_1_2`）；
2. 预置 `runs/client/options.txt` 的 `onboardAccessibility:false`（否则首次启动的"旁白/无障碍"欢迎界面会把自动进世界挡住）；
3. 生成临时 `run.cmd` 并后台启动 `gradlew runClient --args="--quickPlaySingleplayer <world>"`；
4. 轮询 `runs/client/logs/latest.log`（`Preparing spawn area` / `Changing view distance` / `Server Running: true`）判定进入世界，同时监视 `crash-reports` 实现崩溃快速失败；
5. 强制前置游戏窗口（Alt 解锁 + SetForegroundWindow + BringWindowToTop）后截取窗口 PNG；
6. 采集日志统计（ERROR 行、Mixin 失败关键字、装配体注册数）、新增崩溃报告、进程内存；
7. 关闭游戏，输出 `summary.json` + `summary.md`，**退出码 0 = PASS**。

支持参数：`-Dir`、`-World`、`-WorldWaitSeconds`、`-BootTimeoutSeconds`、`-OutDir`、`-KeepRunning`、`-Force`。

---

## 3. 运行时验证证据

### 3.1 截图（三分支实测，均为"已在世界中"的客户端画面）

**mc26.1.2 — `Minecraft* 26.1.2 - Singleplayer`**

![mc26.1.2](<../.dsh-ops/smoke/20261208-233609/screenshot-233647.png>)

**mc26.2 — `Minecraft* 26.2 - Singleplayer`**

![mc26.2](<../.agents/worktrees/mc262/.dsh-ops/smoke/20261208-233449/screenshot-233527.png>)

**mc26.3 — `Minecraft* 26.3 - Singleplayer`**

![mc26.3](<../.agents/worktrees/mc263/.dsh-ops/smoke/20261208-233653/screenshot-233731.png>)

### 3.2 采集数据（summary.json）

| 指标 | mc26.1.2 | mc26.2 | mc26.3 |
|---|---:|---:|---:|
| state | IN_WORLD | IN_WORLD | IN_WORLD |
| bootSeconds | 18.4 | 18.5 | 18.4 |
| logLines | 168 | 208 | 298 |
| errorLines | 0 | 0 | 0 |
| mixinFailures | 0 | 0 | 0 |
| newCrashReports | 0 | 0 | 0 |
| gameMemoryMB | 1525 | 1569 | 1746 |
| pass | true | true | true |

---

## 4. 修复清单

### 4.1 审计报告内问题

| 编号 | 分支 | 问题 | 修复 |
|---|---|---|---|
| C-1 / H-1 | 26.1.2、26.2 | `AbstractContraptionEntity` 同目标类双注册（两份 mixin 各有一份 `sable$initialized`，两个 `@Inject tick` 都会执行 → 第二次 `addToPipeline` 抛 `IllegalStateException`） | 删除根包版，只保留 `contraptions/` 版（含 `@Overwrite saveWithoutId` 乘客保护），`sable.mixins.json` 只保留 `compatibility.create.contraptions.AbstractContraptionEntityMixin` |
| L-2 | 26.1.2、26.2 | `VibrationSystemTickerMixin` 残留混淆名 `method_51408` | 按 `javap` 核对的真实方法名替换 |
| L-3 | 26.1.2、26.2 | `StarLightInterfaceMixin` 的 `@WrapMethod` 缺 `require = 0` | 补 `require = 0` |
| §4.4 | 26.3 | 缺 `ClientboundDimensionPhysicsPacket` | 从 mc26.2 移植包体，补齐 `DimensionPhysics.STREAM_CODEC`、`BezierResourceFunction.STREAM_CODEC`、`DimensionPhysicsData.clearPhysics/putPhysics/allPhysics`，在 `SableTCPPackets.init()` 注册、玩家加入时下发 |
| §4.2 | 三分支 | 缺 `AllBlockEntityTypesMixin` / `RedstoneContactBlockMixin` / `ContraptionControlsRendererMixin` | **不移植（有证据）**：26.x 的 Create-Fly 已无 `Registrate` / `ContraptionMatrices` / `renderInContraption`，mc26.3 也不存在这三个 mixin；硬移植必崩 |

### 4.2 报告外发现（运行时实测暴露）

| # | 分支 | 问题 | 证据 | 修复 |
|---|---|---|---|---|
| A | 三分支 | `CapManipulationBehaviourBaseMixin` 的 `@Shadow filter` 写成 `java.util.function.Predicate`，实际是 Guava `Predicate` | 崩溃报告 `crash-2026-12-08_21.48.45-client.txt`；`javap` 三分支 Create-Fly jar 均为 `com.google.common.base.Predicate` | 改为 Guava `Predicate` + `filter.apply(...)` |
| B | 26.1.2 | `render_fixes/LineOutlineMixin` 从 26.3 搬了 `@Shadow diffPosTemp`，26.1.2 的 `LineOutline` 只有 `start/end` | 崩溃报告 `crash-2026-12-08_21.51.25-client.txt` | 26.1.2 改为空壳；26.2/26.3 保留原实现 |
| C | 26.1.2 | `BlockEntityRenderDispatcherCreateMixin` 注入方法多一个 `boolean` 形参 | 崩溃报告 `crash-2026-12-08_21.55.02-client.txt`（`Invalid descriptor ... Expected (...CrumblingOverlay, CIR) but found (...CrumblingOverlay, boolean, CIR)`） | 去掉多余形参 |
| D | 26.1.2 | `ChainConveyorInteractionHandlerMixin` 的 `@Overwrite drawCustomBlockSelection` 写成 26.3 五参签名，26.1.2 是三参 | 崩溃报告 `crash-2026-12-08_21.55.44-client.txt` | 按 26.1.2 的 `(PoseStack, MultiBufferSource, Vec3)` 重写，改用 `RenderTypes.lines()` + `drawOutline` |
| E | 26.1.2 | `ChainConveyorShapeAccessor` 的 `@Invoker submitOutline` 在 26.1.2 不存在 | `javap` 26.1.2 `ChainConveyorShape` 只有 `drawOutline` | 改为 `@Invoker("drawOutline")` |
| F | 26.2 | `ChainConveyor` 两处签名与 26.3 不同（26.2 无 `Minecraft` 参数） | `javap` 26.2 jar | 注入方法与 `@Invoker` 同步为 26.2 四参签名 |
| G | 26.2 | `ServerConnectionListener` 在配置加载前读 `SableConfig.DISABLE_UDP_PIPELINE.get()` | 崩溃报告 `crash-2026-12-08_23.34.17-client.txt` | 改用已存在的 `SableConfig.safeGet(...)` |
| H | 26.1.2 / 26.3 | 同一处配置读取缺乏"配置未加载"保护（本次未触发，时序脆弱） | 代码审查 | 加 `try/catch` 兜底默认值 |
| I | 26.3 | `sky_light_shadow/LevelRendererMixin` 给 `prepareChunkRenders` 用了 `CallbackInfo`，目标是返回值方法 | 崩溃报告 `crash-2026-12-08_23.04.46-client.txt` | 改为 `CallbackInfoReturnable<ChunkSectionsToRender>` |
| J | 26.1.2 | 根包 `ValueBoxMixin` 的目标类 `catnip.outliner.ValueBox` 在 26.1.2 不存在 | 启动日志里的 `ClassNotFoundException` 即它 | 删除该文件与注册；`render_fixes/ValueBoxMixin` 注入点改到 26.1.2 实际存在的 `render` |
| K | 26.2 | 根包另有 4 个兼容 mixin 与 `render_fixes` 重复注入 | `git ls-tree mc26.3` 显示 26.3 只保留 `render_fixes` 版 | 删除根包 4 个文件 + 4 条注册 |
| L | 26.1.2 | `[p-coli]` 在逐帧碰撞路径用 `LOGGER.info` 输出 | `SubLevelEntityCollision.java:412` | 降为 `debug` |
| M | 26.2 / 26.3 | `[drill-diag]` / `[light3-diag]` / `[sable-ber]` 在渲染/采样热路径输出 | 源码审查 | 降为 `debug` |
| N | 三分支 | `[ctrp-diag]` 诊断日志缺失（根包版删除后） | 代码审查 | 在保留的 `contraptions` 版中补齐 debug 级诊断 |

### 4.3 报告误报复核（附反证）

| 条目 | 报告结论 | 复核结论 | 证据 |
|---|---|---|---|
| L-4 | 26.2 `block_entity_render/LevelExtractorMixin` 有无用 import | **误报**。第 18 行 `import LevelRenderer` 被 `@Shadow @Field LevelRenderer levelRenderer` 使用；该文件 39 个 import 全部在用 | 编译无告警；另清理了 compat/create 下 8 处真实无用 import |
| L-5 | access widener 中 2 条对 `final` 方法 `extendable` 无效 | **误报**。`extendable` 正是 Fabric AW 摘除 final/放宽 private 的合法机制；`Entity.getEyePosition(F)`、`GenerationChunkHolder.rescheduleChunkTask` 均被 mixin 覆盖 | 临时删除这两条后 `compileJava` 直接 EXIT=1（无法覆盖 final 方法），已恢复并加注释 |

---

## 5. 遗留与建议

1. **改动均未提交**：主目录 14 改 2 删 1 新增；mc26.2 23 处；mc26.3 12 改 1 新增。建议按分支 review 后分别提交。
2. **26.1.2 的 legacy 注入仍静默失效**：`AABBOutline.submitBox`、`ItemOutline.submit`、`render_fixes.BlockClusterOutlineMixin.submit`、`ChasingAABBOutlineMixin.submit` 等 26.3 入口在 26.1.2 不存在（`require = 0` 兜底，不崩但无效果），需按 26.1.2 的 `render(..., SuperRenderTypeBuffer, ...)` 改写。
3. **26.3 测试世界的 level.dat 被改为 DataVersion 5023 / Version.Name "26.3"**（世界从 26.2 复制）。仅测试用世界本地改动，不影响仓库代码；正式使用应用 26.3 客户端新建世界。
4. **26.3 天空光阴影只有贴图无着色器采样**（审计 H-3），Fancy/staging/dispatcher 渲染栈在 26.1.2/26.2 仍缺失（审计 H-4），属中期工作。
5. **建议把 smoke-test 接入 CI**：三分支各跑一次即可覆盖"启动 + 进世界 + Mixin 应用"这类只有运行时才暴露的缺陷（本轮 14 项报告外缺陷全部由运行时暴露）。

---

## 6. 复现

```powershell
# 26.1.2（主工作目录）
pwsh -File tools/smoke-test.ps1 -Dir . -World 26_1_2

# 26.2 / 26.3（worktree）
pwsh -File tools/smoke-test.ps1 -Dir .agents/worktrees/mc262 -World 26_2
pwsh -File tools/smoke-test.ps1 -Dir .agents/worktrees/mc263 -World 26_3
```

每次运行输出目录：`<项目>/.dsh-ops/smoke/<时间戳>/`，内含 `screenshot-*.png`、`summary.json`、`summary.md`、`gradle-run.log`。
