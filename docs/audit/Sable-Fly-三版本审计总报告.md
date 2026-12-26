# Sable-Fly 三版本审计总报告

> **审计日期**：2026-11-27 ~ 2026-11-28
> **审计对象**：Sable-Fly（上游 `ryanhcode/sable` 的 Fabric + MC 26.x 移植分支）
> **被审计分支**：`mc26.3` / `mc26.1.2` / `mc26.2`
> **功能基准**：上游官方 [ryanhcode/sable](https://github.com/ryanhcode/sable) `main`（MC 1.21.1 / NeoForge / Veil 4.3.2 / Create 6.0.10）
> **参考源码基准**：Create 上游 `mc1.21.1/dev` + Create-Fly `26.1/26.2/26.3` + MC 26.1.2/26.2/26.3 反编译源码
> **审计团队**：lead（下载与独立验证）+ parity-auditor（功能对标）+ api-auditor（API 差异）

---

## 0. 执行摘要

### 0.1 一句话结论

**三个分支都能编译、能启动、无加载期崩溃，但都存在「核心子系统整体缺失」的问题；
`mc26.3` 是唯一具备可用 Create 集成与 Flywheel 集成的分支，`mc26.1.2` / `mc26.2` 的 Create 兼容层仅完成约 10%。**

### 0.2 客观基线（全部实测）

| 指标 | mc26.3 | mc26.1.2 | mc26.2 |
|---|---|---|---|
| `gradlew compileJava --offline` | ✅ EXIT=0 | ✅ EXIT=0 | ✅ EXIT=0 |
| 运行时 mixin 异常（9 类） | 全 0 | — | — |
| 注入点 javap 核对覆盖率 | 545/545 (100%) | 374/374 (100%) | 379/379 (100%) |
| mixin 注册表「已注册但文件缺失」 | 0 | 0 | 0 |
| Java 源文件数 | 751 | 601 | 599 |
| Create 兼容层 mixin | 143（92%） | 26（**10%**） | 26（**10%**） |
| Flywheel 兼容层 | 10 个（5 个未注册） | **无** | **无** |
| Rapier Rust 源码 | 19 个 `.rs`（与上游逐字节一致） | **0**（仅 .l4z） | **0**（仅 .l4z） |
| Sodium 渲染路径 | 有 | **无** | **无** |

> 运行时日志：`runs/client/logs/debug.log`（2026-11-22 22:34，mc26.3）
> `Preparing sable.mixins.json (360)` / `Preparing sable-fabric.mixins.json (5)`，
> InvalidInjectionException / InvalidMixinException / MixinApplyError / MixinTransformerError /
> ClassCastException / NoSuchMethodError / NoSuchFieldError / NoClassDefFoundError / MixinInitialisationError **全为 0**，可进主菜单。

### 0.3 分级总表

| 等级 | mc26.3 | mc26.1.2 | mc26.2 | 说明 |
|---|---:|---:|---:|---|
| **C（致命）** | 5 | 6 | 6 | 核心子系统整体缺失 / 注册表引用不存在的文件 |
| **H（高）** | 16 | 22 | 22 | 严重行为错误、静默失效、物理/视觉错乱 |
| **M（中）** | 17 | 19 | 19 | 功能退化、有条件生效 |
| **L（低）** | 5 | 5 | 6 | 一致性、代码质量、注释过时 |
| **合计** | **43** | **52** | **53** | |

**API 层面**（注入点精确核对）：C=0 / H=2（均在 mc26.3） / M=3 / L=3。

### 0.4 最需要立刻处理的 5 件事

1. **【H-1，三版本】`VecHelper` 包路径迁移遗漏 2 处** — 改 2 个字符串即可，零风险
2. **【H-2，mc26.3】`DepotRendererMixin` 注入点已随 Create 26.3 渲染重构消失** — 参照同分支 `BeltRendererMixin` 的既有范式删除
3. **【C-6，mc26.3】17 个 mixin 未注册** — 纯 JSON 改动，立刻恢复 15 个 Flywheel + Create 渲染修复
4. **【C-1，三版本】UDP 连接层 4 个 mixin 全缺** — mc26.3 是硬转型会真崩，26.1.2/26.2 优雅降级
5. **【C-4，26.1.2/26.2】Create 兼容层仅 10%** — 决定这两个分支能否实际使用 Create 机器

---

## 1. 参考源码落地情况（本轮任务交付物）

### 1.1 目录结构

每个分支的 worktree 根目录下新增 `reference/`，已通过 `.gitignore` 的 `reference/` 规则排除 git 跟踪（实测 `git status` 中 0 条 reference 条目）。

```
reference/
├── create/                Create 上游 mc1.21.1/dev（对照基准）
├── create-fly/            ZurrTum/Create-Fly 对应分支（本项目实际依赖）
├── minecraft/             MC 26.1.2 / 26.2 / 26.3 反编译源码
│   ├── 26.1.2/            6882 个 .java
│   ├── 26.2/              7055 个 .java
│   └── 26.3/              7301 个 .java
├── sable/                 上游 sable main（功能基准）
└── simulated-project/     Creators-of-Aeronautics/Simulated-Project
```

### 1.2 实测统计

| 分支 | create | create-fly | minecraft | sable | simulated-project | 合计体积 |
|---|---:|---:|---:|---:|---:|---:|
| mc26.3 | 11761 | 16184 (26.3) | 80982 | 949 | 15 | ~220 MB |
| mc26.1.2 | 11761 | 10519 (26.1) | 80988 | 949 | 15 | ~220 MB |
| mc26.2 | 11761 | 16008 (26.2) | 80988 | 949 | 15 | ~220 MB |

### 1.3 Create-Fly 分支映射已核对

| worktree | 分支 | `gradle.properties` 的 `minecraft_version` |
|---|---|---|
| mc26.3 | `26.3` | `26.3` ✅ |
| mc26.1.2 | `26.1` | `26.1.2` ✅ |
| mc26.2 | `26.2` | `26.2` ✅ |

### 1.4 MC 源码获取方式（mcsrc.dev 同款流程）

mcsrc.dev 的前端 JS 已逆向确认其工作原理：
从 `https://piston-meta.mojang.com/mc/game/version_manifest_v2.json` 取版本清单 →
下载 Mojang 官方 `client.jar` → 用映射反混淆 → **在浏览器里用 Vineflower 反编译**（不托管任何 MC 代码）。

本轮等效流程（已实测成功）：
1. 取 Mojang 官方 client.jar
   - 26.1.2 `sha1=4e618f09a0c649dde3fdf829df443ce0b8831e65`
   - 26.2 `sha1=2dc72797acbc1b63fc16a11c4ac393605f453754`
   - 26.3 `sha1=e877b6a07acd633fb3bb475002175cec036e7b87`
2. 用本机 Loom 缓存中已存在的 yarn 26.2+build.11 反混淆 jar（`minecraft-merged-deobf-<ver>.jar`）
3. `java -Xmx3G -jar vineflower-1.11.2.jar <deobf.jar> <outdir>` 反编译
4. 产出可直接阅读的 yarn 命名 Java 源码，供 javap 与源码双向交叉验证

### 1.5 两点说明

- **Create 官方仓库没有 26.x 分支**：全量分支止于 `mc1.21.1/*`，也无任何 26.x tag。
  Create-Fly 是 MC 26.x 上**唯一**的 Create 实现 → Create→Create-Fly 的差异只能以 Create 1.21.1 dev 为基准做**语义**对比。
- **Simulated-Project 真实源码未公开**：其 `main` 分支仅含 `aeronautics-bundled` 聚合包（15 个文件），
  实际模块位于 `dev.simulated_team` 命名空间下的未公开仓库 → reference 中只有 15 个文件属正常，非下载失败。

---

## 2. C 级（致命）

| # | 发现 | mc26.3 | 26.1.2 | 26.2 | 证据 |
|---|---|:-:|:-:|:-:|---|
| C-1 | **UDP 连接层 mixin 全缺**（协议层已移植，连接层无注入点） | ✅ | ✅ | ✅ | 上游 `mixin/udp/` 4 文件；分支该目录不存在，`implements ConnectionExtension` 零命中；`network/udp/` 9 个协议类全在 |
| C-2 | **SkyLightShadow 子系统整体缺失** | ✅ | ✅ | ✅ | 上游 `render/sky_light_shadow/SableSkyLightShadows.java:49`（Veil `AdvancedFbo` 入口）；分支无该目录 |
| C-3 | **Fancy 渲染管线整体缺失 + 遗留死 shader** | ✅ | ✅ | ✅ | 上游 `sublevel/render/fancy/`(9)+`staging/`(2)+`dispatcher/`(3)；分支全无，但 `fancy_sublevel_vertex.glsl` 仍存在且零引用 |
| C-4 | **Create 兼容层仅 10%** | — | ✅ | ✅ | 上游 neoforge 135 文件/133 简单名；分支仅 26 个，缺 120 个 |
| C-5 | **Create/Flywheel mixinterface 扩展接口整体缺失** | — | ✅ | ✅ | 上游 `mixinterface/compatibility/create/` 7 + `flywheel/` 2；分支 `mixinterface/compatibility/` 仅 `iris/` |
| C-6 | **未注册 mixin（静默失效的死代码）** | 17 | 1 | 2 | 见下表 |
| C-7 | **注册表重复注册** | 3 处 | 2 处 | 0 | 见下表 |

### C-6 未注册 mixin 明细

**mc26.3（17 个）—— 恰好集中在最有价值的移植成果上：**
```
mixin/compatibility/flywheel/{EngineImpl,EnvironmentStorage,LightStorageAccessor,MatrixBuffer,ShaderSources}Mixin.java
mixin/compatibility/create/FlywheelCompat{AbstractBlockEntityVisual,BlockEntityStorage,EntityStorage,RenderDispatcher}Mixin.java
mixin/compatibility/create/render_fixes/{BeltRenderer,BlockClusterOutline,ChainConveyorRenderer,ChasingAABBOutline,LineOutline,ValueBox}Mixin.java
mixin/compatibility/create/super_glue/SuperGlueSelectionHandlerMixin.java
fabric/mixin/entities_stick_sublevels/effects/LivingEntityMixin.java
```
> **根因**：包路径迁移后忘补注册。已注册的是**旧路径版本**，且内容 **DIFFERS**
> （BlockClusterOutline 2637B vs 2845B；ChainConveyorRenderer 1676B vs 1181B；
> LineOutline 1849B vs 2659B；ValueBox 2133B vs 1699B）→ **新实现全部失效、旧实现继续生效**。
> 其中 `ChasingAABBOutlineMixin` 的目标类与方法在 Create-Fly 26.3 中**均存在** → 本该生效。

**mc26.1.2（1 个）**：`mixin/entity/entities_stick_sublevels/PhysicsBlockOutlineMixin.java`
**mc26.2（2 个）**：上述 + `mixin/compatibility/etched/StopListeningSoundMixin.java`

### C-7 重复注册

| 分支 | 条目 | 位置 | 次数 |
|---|---|---|---:|
| mc26.3 | `compatibility.jade.BlockAccessorImplMixin` | `sable.mixins.json` mixins×2 + client×1 | 3 |
| mc26.1.2 | `entity.entity_rendering.shadows.EntityRenderDispatcherMixin` | client 数组 line 18 / line 63 | 2 |

---

## 3. H 级（高）

### 3.1 API 层（javap 逐条核对确证，mc26.3 独有）

#### H-1 `VecHelper` 包路径迁移遗漏（**三版本全部成立**）

Create-Fly 26.x 把 `VecHelper` 从 `com.zurrtum.create.math` 迁到 `com.zurrtum.create.catnip.math`。
zip 扫描三个 jar：`com/zurrtum/create/math/VecHelper.class` **三版本均不存在**，`catnip/math/VecHelper.class` 均存在；
方法签名未变（`com/zurrtum/create/catnip/math/VecHelper.java:106 public static Vec3 getCenterOf(Vec3i pos)`）。

| 文件:行号 | 现状 |
|---|---|
| `mixin/compatibility/create/funnels/FunnelBlockMixin.java:32` | `Lcom/zurrtum/create/math/VecHelper;getCenterOf(...)` ← 旧路径 |
| `mixin/compatibility/create/turntable/TurntableBlockMixin.java:38` | `Lcom/zurrtum/create/math/VecHelper;getCenterOf(...)` ← 旧路径 |

**同分支另外 5 处已正确迁移**（`NozzleBEFixesMixin:54/59/64`、`PlacementClientMixin:32`、
`BlockBreakingMovementBehaviourMixin:41`）→ 证明是**遗漏**而非设计差异。

**影响**：两处都带 `require = 0` → **不崩溃但静默失效**，运行时日志无警告。
漏斗 `entityInside` 的实体捕获判定、子关卡内转盘带动实体的位置计算失效。

**修法**（改 2 个字符串）：
```java
target="Lcom/zurrtum/create/catnip/math/VecHelper;getCenterOf(Lnet/minecraft/core/Vec3i;)Lnet/minecraft/world/phys/Vec3;"
```

> **全量扫描佐证**：对 mc26.3 全部源码提取 `L(com/zurrtum/create/...)` 类引用，
> 与 create-fly-26.3 jar 的 4772 个 class 逐一比对 → **唯一失效类就是 `com/zurrtum/create/math/VecHelper`**。

#### H-2 `DepotRendererMixin` 注入点已随 Create 26.3 渲染重构消失（mc26.3）

**双重失效证据**：

```
# 证据 A：MC 侧方法已改名（javap 三版本一致）
$ javap -p -classpath minecraft-merged-deobf-26.3.jar net.minecraft.client.Camera
  public net.minecraft.world.phys.Vec3 position();        ← 26.x 正确名
  （26.1.2 / 26.2 / 26.3 三版本均无 getPosition()）

# 证据 B：Create 侧调用点已整体重构（reference/create-fly 源码）
DepotRenderer.java:205
  public static void renderItem(SubmitNodeCollector queue, PoseStack ms, int light,
      ItemStackRenderState state, int angle, boolean upright, boolean box, int count,
      @Nullable Random r, Vec3 itemPosition, Vec3 cameraPos, boolean alwaysUpright)
```
且对 Create-Fly 26.3 全源码搜索 `Camera;getPosition` / `camera.getPosition()` → **0 处命中**。

**影响**：`mixin/compatibility/create/depot/DepotRendererMixin.java:27` 的
`@ModifyExpressionValue` 静默失效 → **子关卡内 Depot 物品渲染不再做相机坐标逆变换**，物品位置算错（悬浮错位）。

**关键对照**：同分支 `mixin/compatibility/create/belt/BeltRendererMixin.java` **已正确处理**同一问题
（javadoc 写明「Create 26.3 改为 RenderState 体系，`renderItem` 不再引用 `Camera.getPosition()`」，并注释掉了原注入）
→ **Depot 是遗漏，不是有意设计**。

**修法**：删除该注入（参照 BeltRendererMixin），或改为对新签名 `cameraPos` 参数做 `@ModifyArg` / `@ModifyVariable`。

### 3.2 功能层

| # | 发现 | mc26.3 | 26.1.2 | 26.2 | 证据 |
|---|---|:-:|:-:|:-:|---|
| H-1 | UDP 服务端查询恒返回 null | ✅ | ✅ | ✅ | `network/udp/SableUDPServer.java:47` |
| H-2 | UDP 通道处理器无实现类 | ✅ | ✅ | ✅ | `SableUDPChannelHandlerClient.java:31` 硬转 `(ConnectionExtension)` → 真崩；26.1.2/26.2 有 instanceof → 降级 TCP |
| H-3 | 水体遮挡 GPU pass 降级为 CPU | ✅ | ✅ | ✅ | `WaterOcclusionRenderer.java:14-20` 自述 Veil 缺失 |
| H-4 | 动态方向性着色整包缺失 | 🟡 仅基类 | ❌ | ❌ | 26.3 独有 `getDirectionalBrightness(CardinalLighting,BakedQuad,Direction)`；另两分支无 `render/dynamic_shade/` |
| H-5 | Staging 缓冲缺失 | ✅ | ✅ | ✅ | 三分支无 `sublevel/render/staging/` |
| H-6 | Create mixinterface 扩展缺失 | ✅ | ❌ | ❌ | 26.1.2/26.2 仅 `iris/` |
| H-7 | Flywheel 兼容层 mixin 缺失/未注册 | 🟡 10 在 5 未注册 | ❌ | ❌ | 26.1.2/26.2 无 `mixin/compatibility/flywheel/` |
| H-8 | Flywheel mixinterface 缺失 | ✅ | ❌ | ❌ | 三分支无 `mixinterface/compatibility/flywheel/` |
| H-9 | Flywheel 着色器资源 `assets/flywheel/` 缺失 | ✅ | ✅ | ✅ | 三分支 assets 仅 3 个 sable 文件 |
| H-10 | Create render_fixes 缺失/未注册 | 🟡 9 在 6 未注册 | ❌ | ❌ | mc26.3 注册条目数 = 0 |
| H-11 | Sodium 渲染路径缺失 | ✅ 有 | ❌ | ❌ | 26.1.2/26.2 `impl/` 仅 `vanilla/` |
| H-12 | Rapier Rust 源码缺失 | ✅ 19 个 | ❌ 0 | ❌ 0 | `.l4z` 9,046,307B ≠ 上游 9,072,872B |
| H-13 | scalablelux 服务端崩溃风险 | ✅ 已修 require=0 | ❌ | ❌ | `BlockStarLightEngineMixin.java:16,26` 无 require=0 |
| H-14 | Create 基础 mixin（40+ 子目录）缺失 | — | ✅ | ✅ | chain_conveyor/frogports/schematics/nozzle/saw/tracks 全缺 |
| H-15 | 维度物理同步包缺失 | ✅ | ✅ | ✅ | `ClientboundDimensionPhysicsPacket.java` |
| H-16 | `plot/lighting/BlockAndTintGetterMixin` + `plot/container/*` 缺失 | ✅ | ✅ | ✅ | 三分支均缺 |
| H-17 | `water_occlusion/GameRendererMixin` 缺失 | ✅ | ✅ | ✅ | 三分支均缺 |
| H-18 | `sublevel_render/RenderSectionAccessor` 缺失 | ✅ | ✅ | ✅ | 三分支均缺 |
| H-19 | 客户端命令补全无 Sable 候选 | ✅ | ✅ | ✅ | `mixin/command/ClientSuggestionProviderMixin` 缺失 |
| H-20 | Iris compat 接入层缺失 | ✅ | ✅ | ✅ | `compatibility/SableIrisCompat.java` |
| H-21 | 子关卡跟随实体渲染器缺失 | ✅ | ✅ | ✅ | `entity/entity_rendering/LevelRendererMixin` 等 3 个 |

---

## 4. M 级（中）

| # | 发现 | mc26.3 | 26.1.2 | 26.2 |
|---|---|:-:|:-:|:-:|
| M-1 | **Veil 依赖彻底切断**（上游 53 文件 → 分支 1→0），无任何 GPU pass 重建 | ✅ | ✅ | ✅ |
| M-2 | Staging 缓冲缺失 | ✅ | ✅ | ✅ |
| M-3 | Iris 只有 mixin 无接入层 | ✅ | ✅ | ✅ |
| M-4 | vista / computercraft / shouldersurfing 完整版 / debug-gizmo / loaded_chunk_debug / gizmo 网络包 / 子关卡碰撞常量 全缺 | ✅ | ✅ | ✅ |
| M-5 | 命令建议提供者被重构为单文件，`ClientSuggestionProviderMixin` 缺失 | ✅ | ✅ | ✅ |
| M-6 | Create 兼容层缺 11 个上游单元名（AllBlockEntityTypesMixin / CapManipulationBehaviourBaseMixin / ContraptionControlsRendererMixin / EntityHatsMixin / FilteringRendererMixin / GhostBlockValueBoxMixin / HosePulleyFluidHandlerMixin / LinkRendererMixin / RedstoneContactBlockMixin / SafeBlockEntityRendererMixin / SchematicRendererMixin） | ✅ | ✅ | ✅ |
| M-7 | mc26.1.2/26.2 动态方向光照死代码残留（`sable$onSubLevel` 写入但无消费方） | — | ✅ | ✅ |

---

## 5. L 级（低）

| # | 发现 | mc26.3 | 26.1.2 | 26.2 |
|---|---|:-:|:-:|:-:|
| L-1 | **151 个 CFR 反编译产物直接混入源码树**（文件头 `Decompiled with CFR 0.152.`，142 个附带 `Could not load the following classes:` 警告块）。实测缺失引用 = 0，能编译运行；但丢失泛型/注解语义且不可维护 | ✅ | 0 | 7 |
| L-2 | `FlywheelCompatNeoForge` 文件名带 NeoForge 但项目是 Fabric-only（内容已是 Fabric 写法，仅命名误导） | ✅ | — | — |
| L-3 | access widener 条目缺口 | 3 | 2 | 2 |
| L-4 | `SubLevelContainerInspector` / `SingleBlockSubLevelWrapper` 缺失 | ✅ | ✅ | ✅ |
| L-5 | Create-Fly 与本项目 6 处「同目标方法双重注入」→ `@WrapOperation` 链顺序敏感风险 | ✅ | ✅ | ✅ |

---

## 6. 已验证无问题的关键项（勿重复排查）

| 项 | 验证方式 |
|---|---|
| `BlockModelLighter.getLightCoords(BlockState,BlockAndTintGetter,BlockPos)` | javap 三版本一致 |
| `BlockModelLighter.getDirectionalBrightness(CardinalLighting,BakedQuad,Direction)` | 仅 26.3 有；`AmbientOcclusionFaceMixin` 注入正确（字节码 invokevirtual #414 确认） |
| `SectionCompiler.compile(...)` 四参签名 | 逐项匹配 |
| `EntityRenderState.ShadowPiece(relativeX,relativeY,relativeZ,shapeBelow,alpha)` | 26.3 源码 `:62` record 签名匹配 |
| `EntityRenderDispatcher.extractEntity(Entity,float)` | 26.3 源码 `:130` 匹配；本项目用 `@ModifyReturnValue`（非 @Inject） |
| `Camera.getFluidInCamera()` | javap 三版本一致 |
| `FogRenderer` / `BlockModelLighter` 新包路径 | 本项目已同步（`renderer.fog` / `renderer.block`） |
| `SubmitNodeCollector.submitBreakingBlockModel(PoseStack,List,int,boolean)` | 26.3 源码 `:186` 逐项匹配 |
| `SeatBlock.onEntityMovement(Level,Entity)` | 已从 1.21.1 的 `updateEntityAfterFallOn` 正确迁移 |
| `PackagePortTarget.getExactTargetLocation(...)` | 存在（源码 `:56`） |
| `AbstractContraptionEntity` 命名 | 上游 Create **1.21.1** 就已如此（无 `ContraptionEntity`）→ 本项目命名正确，非移植缺陷 |
| `com.simibubi` 残留 | Create-Fly 三 jar 与本项目 src 均为 **0** |
| MC 侧类引用全量 | `L(net/minecraft/...)` vs 34225 个 class → 唯一命中 `MultiBufferSource` **仅出现在注释**中 |

### 误报排除清单（继承 / 第三方 mod / JDK）

| 类别 | 数量 | 处理 |
|---|---|---|
| 方法在父类/父接口上（`Entity.getX/position/getLookAngle`、`EntityGetter.getEntitiesOfClass`、`VoxelShape.clip`、`AbstractContraptionEntity.getBoundingBox` 等） | 26.3: 23 / 26.1.2: 16 / 26.2: 16 | 排除 |
| Create-Fly 侧方法确实存在（`PackagePortTarget.getExactTargetLocation`、`ArmBlockEntity.isAreaActuallyLoaded`、`ToolboxHandler.distance`、`BezierConnection.getBounds` 等） | 同上 | 排除 |
| 构造器注入（`<init>`/`<clinit>`，共 13 类） | 同上 | 排除（javap 确认构造器存在） |
| 内部类（`ClientboundMoveEntityPacket$Pos/$PosRot`、`SectionRenderDispatcher$RenderSection`） | 同上 | 排除（jar 内存在） |
| JDK / Brigadier / 第三方库目标 | 26.3: 8 / 26.1.2: 6 / 26.2: 6 | 排除 |
| 第三方 mod 目标（exposure / shouldersurfing / scalablelux / vista / iris / sodium / indigo） | 26.3: 13 / 26.1.2: 11 / 26.2: 12 | 条件性兼容，排除 |

---

## 7. 修复路线建议

### 7.1 立即可做（零风险，改 JSON / 改字符串）

1. **补注册 17 个未注册 mixin**（mc26.3）— 恢复 15 个 Flywheel + Create 渲染修复
2. **修 H-1 的 2 处 `VecHelper` 路径**（三版本）
3. **删 H-2 的 `DepotRendererMixin` 注入**（mc26.3）
4. **去重复注册**（mc26.3 jade ×3、mc26.1.2 shadows ×2）
5. **mc26.3 UDP 硬转型改 `instanceof`**（消除 ClassCastException 风险）

### 7.2 短期（补齐移植成果）

6. **移植 UDP 4 个 mixin**（上游源码现成）
7. **mc26.1.2/26.2 补 `require=0`**（scalablelux，消除第三方用户服务端崩溃）
8. **mc26.1.2/26.2 补 Create/Flywheel mixinterface 9 个**
9. **mc26.1.2/26.2 补 Flywheel 兼容层**（mixin 10 + mixinterface 2 + `assets/flywheel/` 着色器）
10. **mc26.1.2/26.2 补 Sodium 渲染路径**（`AbstractSableMixinPlugin.java:52-55` 的 sodium 判断当前空转）
11. **mc26.1.2/26.2 回填 Rapier Rust 源码**（mc26.3 已有 19 个 `.rs`，直接复制）
12. **mc26.1.2/26.2 补 Create 兼容层第一批**（contraptions/belt/ejector/nozzle/saw/schematics/tracks）

### 7.3 中期

13. **26.1.2/26.2 补 `render/dynamic_shade/` + `dynamic_directional_shading` mixin**
    （注意：这两版本无 `getDirectionalBrightness`，应改走 `BlockAndTintGetter.getShade` 路径）
14. **SkyLightShadow 子系统重建**（原生 `RenderTarget` 替代 Veil `AdvancedFbo`）
15. **Fancy 渲染管线重建**（或删除死 shader 明确放弃）
16. **重写 mc26.3 的 151 个 CFR 反编译产物**为规范 Java（对照 `reference/create-fly/` 与 `reference/sable/` 上游源码）

### 7.4 分支选型建议

- 需要完整 Create / 装配体 / 联机 → **mc26.3**（先做 7.1 的 5 项）
- **mc26.2 相对 mc26.1.2 是功能回退**（少了 `entity_rotations_and_riding/{BlockMixin,ServerEntityMixin}`，且 etched 变未注册）
- 若只做 26.1.2 / 26.2 的维护，**先补 Create 兼容层**，否则这两个分支的 Create 机器在子关卡内基本不工作

---

## 8. 配套报告索引

| 报告 | 文件 | 内容 |
|---|---|---|
| API 差异 · mc26.3 | `.audit/findings/api-diff-mc26.3.md` | 545 注入点逐条 javap 核对、Create→Create-Fly 差异、MC 26.3 API 迁移表 |
| API 差异 · mc26.1.2 | `.audit/findings/api-diff-mc26.1.2.md` | 374 注入点逐条 javap 核对 |
| API 差异 · mc26.2 | `.audit/findings/api-diff-mc26.2.md` | 379 注入点逐条 javap 核对 |
| 功能对标 · mc26.3 | `.audit/findings/feature-parity-mc26.3.md` | 60 项功能矩阵 + 17 项未注册清单 + 上游 77 个缺失文件全清单 |
| 功能对标 · mc26.1.2 | `.audit/findings/feature-parity-mc26.1.2.md` | 59 项矩阵 + 120 个缺失 Create mixin 全清单 |
| 功能对标 · mc26.2 | `.audit/findings/feature-parity-mc26.2.md` | 59 项矩阵 + 120 个缺失 Create mixin 全清单 |
| 功能对标 · 汇总 | `.audit/findings/feature-parity-summary.md` | 三版本横向对比表 + 5 阶段路线 |
| Lead 独立核查 | `.audit/findings/lead-independent-findings.md` | javap + 反编译源码 + 编译 + 运行时日志四路交叉验证；含 VecHelper / DepotRenderer 深挖与误报排除 |
| 参考源码说明 | `reference/minecraft/README.md` | MC 源码获取方式（mcsrc.dev 同款流程）与校验信息 |

---

## 9. 审计方法与可信度

### 9.1 四路交叉验证

| 手段 | 用途 | 覆盖 |
|---|---|---|
| **javap 字节码** | 权威判据：类/方法/签名是否真实存在 | 545 / 374 / 379 注入点 100% |
| **Vineflower 反编译源码** | 读语义（签名在但含义变了）、定位真实 API | 21238 个 .java |
| **Gradle 离线编译** | 排除编译期问题 | 三分支 EXIT=0 |
| **运行时 debug.log** | 排除加载期崩溃 | 9 类异常全 0 |
| **类清单全量比对** | 排除包路径漂移 | MC 34225 + Create-Fly 4772 class |

### 9.2 误报治理（本轮关键收获）

初筛脚本产生 69 条候选，**人工复核后真缺陷仅 2 条**。误报来源与排除规则：

1. **继承/接口默认方法** —— `Entity.getX()` 在 `Entity.java:3885` 定义但 `Player` 里搜不到；
   `EntityGetter.getEntitiesOfClass` 是接口 default 方法（`:23`）→ 必须沿继承链判定
2. **javap 参数类型已擦除** —— mixin target 写 `List<BlockStateModelPart>`，javap 输出是 `java.util.List`
   → 只能按「方法名 + 参数个数」宽松匹配
3. **抽象方法与内部类** —— `PackagePortTarget.getExactTargetLocation` 是 abstract；
   `ClientboundMoveEntityPacket$Pos` 是内部类 → 脚本需处理 `$` 与 `abstract`
4. **构造器注入** —— `<init>`/`<clinit>` 不是普通方法名，需单独判定
5. **JDK / Brigadier / 第三方库** —— 不在 MC jar 内，不是缺陷
6. **第三方 mod 目标** —— `[ext:...]` 标记，条件性兼容

### 9.3 未核对范围（诚实声明）

- 参数级描述符全量比对未做（javap 擦除 vs mixin 泛型）→ 同名但参数个数不同的情况可能漏报
- Create → Create-Fly 的**语义**差异只做了重点类人工对比，未做全量 API diff（官方无 26.x 对照物）
- Create-Fly 自带 139 个 mixin 的交叉只做到方法级求交，未做 `@WrapOperation` 链顺序的运行时验证
- Iris / Sodium / Indigo 未针对具体版本核对签名
- **静态审计，未做运行时行为验证**（无 MC 实例）

### 9.4 关键背景事实

1. **Create 官方仓库无 26.x 分支** → Create-Fly 是唯一实现，只能语义对比
2. **Create-Fly 内置 Flywheel**（`com/zurrtum/create/client/flywheel/{api,backend,impl,lib}`），上游 sable 依赖独立 mod `flywheel 1.0.6` → API 面与生命周期均不同
3. **MC 26.x 渲染管线整体重写**（提交式）：
   `LightTexture`→`Lightmap`、`SectionRenderDispatcher` 移入 `chunk/`、`FogRenderer` 移入 `fog/`、
   新增 `ViewArea`/`SubmitNodeCollector`/`SectionOcclusionGraph`；`VertexFormat` 迁至 `com.mojang.renderpearl.api.vertex`
4. **上游 sable 深度耦合 Veil**（network 19 + sublevel 15 个文件引用）→ 切断 Veil 后须重建 GPU pass，否则 C-2/H-3
5. **Simulated-Project 真实源码未公开** → reference 中 15 文件属正常
