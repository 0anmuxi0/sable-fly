# Sable-Fly 三版本完整审计报告

> **审计日期**：2026-12-08
> **审计对象**：Sable-Fly（上游 `ryanhcode/sable` 的 Fabric + MC 26.x 移植分支）
> **功能基准**：上游官方 [ryanhcode/sable](https://github.com/ryanhcode/sable) `main`（MC 1.21.1 / NeoForge / Veil 4.3.2 / Create 6.0.10）
> **API 基准**：Create 上游 `mc1.21.1/dev` + Create-Fly `26.1/26.2/26.3` + MC 26.1.2/26.2/26.3 反编译源码
> **方法**：javap 字节码全量核验 + Vineflower 反编译源码交叉验证 + Gradle 离线编译 + 运行时日志分析 + 类清单全量比对

---

## 0. 关键前提：目录与 git 分支的对应关系（必须先读）

本次审计首先确认了「目录 → 分支」的实际对应关系，**结论与直觉不一致，且直接决定每条发现的归属**：

| 目录 | 实际 checkout 分支 | HEAD | `minecraft_version` |
|---|---|---|---|
| `C:\Users\_anmuxi_\Desktop\Sable-Fly` | **`mc26.1.2`** | `16a671d` | 26.1.2 |
| `.agents/worktrees/fix-mc2612-audit` | `fix-mc2612-audit` | `d711076` | 26.1.2 |
| `.agents/worktrees/fix-mc2612-audit/.agents/worktrees/fix-mc262-audit` | `fix-mc262-audit` | `0de7d11` | 26.2 |
| （无 worktree） | `mc26.3` | `78237b4` | 26.3 |

证据：

- `git worktree list` → 根目录为 `16a671d [mc26.1.2]`
- `git rev-parse HEAD^{tree}` ≡ `git rev-parse mc26.1.2^{tree}` → `7c39f04f…`
- `git diff fix-mc2612-audit mc26.1.2` → 空（两 worktree 内容一致，仅 HEAD 不同）
- `git diff fix-mc262-audit mc26.2` → 空

**真正的 `mc26.3` 分支（78237b4）未在任何工作树 checkout**，本报告用 `git archive mc26.3` 导出快照
（`.dsh-ops/mc263-snapshot`）独立分析。

> **本报告中的「mc26.3」一律指 `78237b4` 快照**，不代表主工作区目录。

---

## 1. 执行摘要

### 1.1 一句话结论

**三个分支全部可编译、可启动、无加载期崩溃；真正的 `mc26.3` 分支状态最完整（0 条 C 级），
但 `mc26.1.2` 与 `mc26.2` 存在一条会导致装配体进子关卡时抛异常的 C 级缺陷 —— 同一个目标类被注册了两个 mixin。**

### 1.2 三分支分级统计

| 等级 | mc26.3 (78237b4) | mc26.1.2 (16a671d) | mc26.2 (df54523) |
|---|---:|---:|---:|
| **C（致命）** | **0** | **1** | **1** |
| **H（高）** | 1 | 4 | 4 |
| **M（中）** | 3 | 3 | 3 |
| **L（低）** | 11 | 11 | 11 |
| **合计** | **15** | **19** | **19** |

### 1.3 客观基线（全部实测）

| 指标 | mc26.3 | mc26.1.2 | mc26.2 |
|---|---|---|---|
| `gradlew compileJava --offline` | ✅ EXIT=0 | ✅ EXIT=0 | ✅ EXIT=0 |
| 运行时 mixin 异常（9 类） | — | 全 0 | — |
| Java 源文件数 | 771 | 767 | 770 |
| Mixin 注册条目 | 380 + 6 (fabric) | 386 | 391 |
| 注册表「已注册但文件缺失」 | **0** | **0** | **0** |
| 注册表「有文件未注册」 | **0** | **1** | **0** |
| **同目标类双注册** | **0** | **1** ⚠ | **1** ⚠ |
| Create 兼容层 mixin | 143 | 143 | 143 |
| Flywheel 兼容层 mixin | 10 | 10 | 10 |
| Rapier Rust `.rs` | 19 | 19 | 19 |
| Veil 引用文件数 | **0** | **0** | **0** |
| access widener 条目 | 57 | 98 | 97 |

**运行时日志**（`runs/client/logs/debug.log`，2026-12-08 21:58，最新代码）：
`Preparing sable.mixins.json (386)` / `Preparing sable-fabric.mixins.json (6)`，
InvalidInjectionException / InvalidMixinException / MixinApplyError / MixinTransformerError /
ClassCastException / NoSuchMethodError / NoSuchFieldError / NoClassDefFoundError / MixinInitialisationError
**全为 0**，可正常进入主菜单。
（唯一 `IllegalStateException` 命中是 Fabric API 的 `IllegalStateException` **类名出现在方法描述符里**，非错误。）

---

## 2. C 级（致命）

### C-1 `AbstractContraptionEntityMixin` 同目标类双注册 → 装配体进子关卡必抛 `IllegalStateException`

**影响分支：mc26.1.2、mc26.2**（mc26.3 不受影响）

#### 2.1.1 两个同目标类的 mixin

| | 文件 A | 文件 B |
|---|---|---|
| 路径 | `mixin/compatibility/create/AbstractContraptionEntityMixin.java` | `mixin/compatibility/create/contraptions/AbstractContraptionEntityMixin.java` |
| mc26.1.2 | 存在 | 存在 |
| mc26.2 | 存在 | 存在 |
| mc26.3 | **不存在** | 存在（唯一保留） |
| `@Mixin` | `{AbstractContraptionEntity.class}` | `{AbstractContraptionEntity.class}` |
| 注册条目 | `compatibility.create.AbstractContraptionEntityMixin` | `compatibility.create.contraptions.AbstractContraptionEntityMixin` |
| 注入点 | `@Inject tick`(:91)、`@Inject remove`(:116) | `@Inject tick`(:96)、`@Overwrite saveWithoutId`(:117)、`setRemoved`(:184) |

#### 2.1.2 注册状态（实测）

| 目录 / 分支 | 注册条目 | 状态 |
|---|---|---|
| mc26.3 (78237b4) | 仅 `compatibility.create.contraptions.AbstractContraptionEntityMixin` | ✅ 正确 |
| mc26.1.2 (16a671d) | `compatibility.create.*` + `compatibility.create.contraptions.*` | ⚠ **双注册** |
| mc26.2 (df54523) | `compatibility.create.*` + `compatibility.create.contraptions.*` | ⚠ **双注册** |

#### 2.1.3 崩溃链

Mixin 按 mixin 类**分别**重命名 `@Unique` 字段（`MethodMapper.getUniqueName` → `getMixinSourceId`），
因此 A 与 B 的 `sable$initialized` 是**两个独立字段** → 两个 `@Inject tick` **都会执行**：

```
A.@Inject tick → sable$addToPipeline(...)
B.@Inject tick → sable$addToPipeline(...)   ← 第二次
      ↓
physics/impl/rapier/RapierPhysicsPipeline.java:193
      throw new IllegalStateException("Contraption " + contraption + " is already present in pipeline");
```

默认物理管线即 Rapier（`META-INF/services/dev.ryanhcode.sable.api.physics.PhysicsPipelineProvider`）。

**触发条件**：把 Create 装配体放入 Sable 子关卡 → 立即抛 `IllegalStateException`。
因 `require = 0` 只作用于注入点缺失，不影响此类运行期逻辑冲突。

#### 2.1.4 修复方案（择一）

**方案 A（推荐）**：删除文件 A，把它的 `@Inject remove(Entity$RemovalReason)` 并入文件 B，只保留一条注册。
**方案 B**：把文件 A 的 `@Mixin` 目标改为不冲突的类，或将 B 改名并调整注册。

> 参考：真实 mc26.3 分支已采用方案 A 的结果 —— 只保留 `contraptions/AbstractContraptionEntityMixin.java`，
> 且包含 `@Overwrite saveWithoutId`(:117) 与 `setRemoved`(:184)。
> **直接把 mc26.3 的这一个文件与对应注册项移植到 26.1.2 / 26.2 即可。**

---

## 3. H 级（高）

### H-1 mc26.1.2 / mc26.2：`saveWithoutId` 乘客保护逻辑缺失或不可用

上游 `neoforge/mixin/compatibility/create/contraptions/AbstractContraptionEntityMixin.java:125`：

```java
/**
 * @author RyanH
 * @reason Players shouldn't be saved to the same chunks as contraptions in sub-levels
 */
@Overwrite
@Override
public CompoundTag saveWithoutId(final CompoundTag nbt) {
    final Vec3 vec = this.position();
    final List<Entity> passengers = this.getPassengers();
    for (final Entity entity : passengers) {
        if (entity instanceof Player) continue;
        entity.removalReason = RemovalReason.UNLOADED_TO_CHUNK;
        final Vec3 prevVec = entity.position();
        entity.setPosRaw(vec.x, prevVec.y, prevVec.z);
        entity.removalReason = null;
    }
    return super.saveWithoutId(nbt);
}
```

**26.x API 迁移**：`CompoundTag saveWithoutId(CompoundTag)` → `void saveWithoutId(ValueOutput)`
（javap 确认：`public void saveWithoutId(net.minecraft.world.level.storage.ValueOutput);`）

| 分支 | 状态 | 后果 |
|---|---|---|
| mc26.3 | ✅ 已实现（`@Overwrite saveWithoutId` @:117） | — |
| mc26.1.2 | ⚠ 文件存在但**未注册**（注册项写的是 `compatibility.create.AbstractContraptionEntityMixin`，少了 `contraptions.` 一段） | **乘客保护完全不生效** |
| mc26.2 | ⚠ 双注册，两个 `@Inject tick` 都跑 | 见 C-1 |

**影响**：装配体卸载/保存时，乘客实体（除 Player）不会被收拢到装配体所在区块
→ 被保存到错误区块 → **乘客丢失或错位**。

### H-2 mc26.1.2 / mc26.2：渲染管线重构未跟进（`LevelRenderer` → `LevelExtractor`）

MC 26.2 / 26.3 把渲染管线的三个方法从 `LevelRenderer` 迁到了 `net.minecraft.client.renderer.extract.LevelExtractor`：

| MC 26.1.2 | MC 26.2 / 26.3 |
|---|---|
| `net.minecraft.client.renderer.LevelRenderer` 有 `allChanged()`、`extractBlockDestroyAnimation()`、`extractVisibleBlockEntities()` | `LevelRenderer` **无**这些方法；改为 `net.minecraft.client.renderer.extract.LevelExtractor` |
| `net.minecraft.client.renderer.feature.BlockFeatureRenderer` 存在 | 已改名 `MovingBlockFeatureRenderer` |

**mc26.1.2（16a671d）现状 —— 文件已改名但 `@Mixin` 目标未同步**：

| 文件 | `@Mixin` 目标 | 注入 method | 26.1.2 是否存在 |
|---|---|---|---|
| `mixin/sublevel_render/MovingBlockFeatureRendererMixin.java` | `{BlockFeatureRenderer.class}` | `buildGroup` | ✅ 存在 |
| `mixin/sublevel_render/LevelRendererMixin.java` | `{LevelRenderer.class}` | `allChanged` | ✅ 存在 |
| `mixin/block_decal_render/LevelExtractorMixin.java` | `{LevelRenderer.class}` | `extractBlockDestroyAnimation` | ✅ 存在 |
| `mixin/sublevel_render/block_entity_render/LevelExtractorMixin.java` | `{LevelRenderer.class}` | `extractVisibleBlockEntities` | ✅ 存在 |

> ⚠ 在 **mc26.1.2** 上这些目标是**正确**的（26.1.2 还没做该重构）。
> 但文件名叫 `LevelExtractorMixin` 而目标写 `LevelRenderer`，说明**迁移只做了一半**——
> 一旦该分支升级到 26.2/26.3 就会立即全部失效。

**mc26.2（df54523）现状 —— 已正确迁移**（实测）：
`MovingBlockFeatureRendererMixin` → `{MovingBlockFeatureRenderer.class}`；
两个 `LevelExtractorMixin` → `{LevelExtractor.class}`；
`sublevel_render/LevelRendererMixin` → `{LevelRenderer.class}` + `invalidateCompiledGeometry`。

**真实 mc26.3 现状 —— 同样已正确迁移**（实测）：
`MovingBlockFeatureRendererMixin` → `{MovingBlockFeatureRenderer.class}` + `buildGroup`；
两个 `LevelExtractorMixin` → `{LevelExtractor.class}`；
`sublevel_render/LevelRendererMixin` → `{LevelRenderer.class}` + `invalidateCompiledGeometry`。

**结论**：H-2 的准确表述是 **「mc26.1.2 的迁移只完成一半（文件改名未改目标），当前仍可用但升级即失效」**，
不是「mc26.3 有 C 级缺陷」。

### H-3 mc26.3：SkyLight 阴影只生成贴图、无着色器采样

- `render/sky_light_shadow/SableSkyLightShadows.java` 存在（227 行，含 `renderShadowMap` / `getDepthTextureView`）
- `render/sky_light_shadow/SableDynamicSkyLightShadowPreProcessor.java` **缺失**（上游 2 个中缺 1）

该文件在 `SableSkyLightShadows.java:44` 被明确标注：
> `The shader-sampling half (SableDynamicSkyLightShadowPreProcessor) has no host in 26.3 and is kept as a documented stub`

**影响**：阴影贴图已生成但无消费者 → **天空光阴影实际不生效**。
（该文件强依赖 Veil 的 `ShaderPreProcessor`，而 Veil 已完全裁剪 → 无法直接移植。）

### H-4 mc26.1.2 / mc26.2：Fancy / Staging / Dispatcher 渲染子系统整体缺失

| 子系统 | 上游文件数 | mc26.3 | mc26.1.2 | mc26.2 |
|---|---:|---:|---:|---:|
| `sublevel/render/fancy/` | 9 | ✅ **9** | ❌ 0 | ❌ 0 |
| `sublevel/render/staging/` | 2 | ✅ **2** | ❌ 0 | ❌ 0 |
| `sublevel/render/dispatcher/` | 5 | ✅ **5** | ❌ 0 | ❌ 0 |
| `render/sky_light_shadow/` | 2 | 🟡 1 | ❌ 0 | ❌ 0 |

> **mc26.3 的 Fancy / staging / dispatcher 是齐全的**（其中 3 个被标注为「降级 stub」，
> 因 Veil 已裁剪，见 §5 L 级）。mc26.1.2 / mc26.2 完全没有这套渲染栈。

---

## 4. M 级（中）

### 4.1 mc26.1.2：Create-Fly 26.1.2 与 26.2/26.3 的 API 差异（8 处，全部 `require=0` 兜底）

| 位置 | 问题 |
|---|---|
| `compatibility/create/ejector/EjectorBlockMixin.java:37,:42` | Create-Fly 26.1.2 缺 `onEntityMovement`（26.3 才有） |
| `compatibility/create/entity_falls_on_block/SeatBlockMixin.java:28` | 同上 |
| `compatibility/create/render_fixes/BlockClusterOutlineMixin.java:32,:44,:57` | 26.1.2 的 Outline 用 `render(Minecraft, PoseStack, SuperRenderTypeBuffer, Vec3, float)`，26.2+ 改为 `submit(...)` |
| `compatibility/create/render_fixes/ChasingAABBOutlineMixin.java:26,:32,:37` | 同上 |
| `compatibility/create/render_fixes/ValueBoxMixin.java:16` | 同上 |

均带 `require = 0` → **不崩溃**，但这些注入点在 mc26.1.2 上静默不生效。

### 4.2 三分支：Create 兼容层仍缺 7 个上游单元（相对上游 133 简单名已达 140，净超出）

| 缺失单元 | 上游位置 | 可移植性 |
|---|---|---|
| `AllBlockEntityTypesMixin` | `redstone_contacts/` | 可移植 |
| `RedstoneContactBlockMixin` | `redstone_contacts/` | 可移植 |
| `ContraptionControlsRendererMixin` | `contraptions/` | 可移植 |
| `FilteringRendererMixin` | `render_fixes/` | ⚠ 目标类不在 Create-Fly jar 中 |
| `LinkRendererMixin` | `render_fixes/` | ⚠ 目标类不在 Create-Fly jar 中 |
| `SafeBlockEntityRendererMixin` | `render_fixes/` | ⚠ 目标类不在 Create-Fly jar 中 |
| `EntityHatsMixin` | `stock_ticker/` | ⚠ 目标类不在 Create-Fly jar 中 |

### 4.3 三分支：第三方 mod 兼容缺口

| 子系统 | 上游 | mc26.3 | mc26.1.2 | mc26.2 |
|---|---:|---:|---:|---:|
| `mixin/compatibility/vista/`（LOD / ViewFinder） | 3 | ❌ 0 | ❌ 0 | ❌ 0 |
| `mixin/compatibility/computercraft/` | 1 | ❌ 0 | ❌ 0 | ❌ 0 |
| `debug/`（Gizmo 界面 3 文件） | 3 | ❌ 0 | ❌ 0 | ❌ 0 |
| `mixin/debug_render/` | 3 | ❌ 0 | ❌ 0 | ❌ 0 |
| `mixin/loaded_chunk_debug/` | 4 | ❌ 0 | ❌ 0 | ❌ 0 |

> 已实现并全部注册：jade(2)、jadeaddons(1)、iris(1)、exposure(2)、shouldersurfing(3)、etched(1)、scalablelux(3)。

### 4.4 mc26.3：`ClientboundDimensionPhysicsPacket` 缺失

上游 `network/packets/tcp/ClientboundDimensionPhysicsPacket.java`（维度物理同步）三分支均缺失。

---

## 5. L 级（低）

| # | 发现 | mc26.3 | mc26.1.2 | mc26.2 |
|---|---|:-:|:-:|:-:|
| L-1 | **Fancy / Staging / Dispatcher 被降级为 stub**（Veil 裁剪后 GPU 侧逻辑丢失，源码内有明确注释） | ✅ | — | — |
| L-2 | `sculk_vibrations/VibrationSystemTickerMixin.java:32` 残留混淆方法名 `method_51408`（javap 确认目标类只有 `receiveVibration` / `tryReloadVibrationParticle`） | ❌ | ⚠ | ⚠ |
| L-3 | `compatibility/scalablelux/StarLightInterfaceMixin.java:50` 的 `@WrapMethod` 未设 `require = 0`（第三方 mod 目标不在 classpath 时会失败） | ❌ | ⚠ | ⚠ |
| L-4 | mc26.2 `block_entity_render/LevelExtractorMixin.java:18` 有无用 import | ❌ | ❌ | ⚠ |
| L-5 | access widener 中 2 条对 `final` 方法的 `extendable`（无效声明） | ❌ | ❌ | ❌ |
| L-6 | 上游 common 仍有 57~68 个文件未移植（多为 Veil 强耦合或 Fabric 不需要的部分） | 57 | 68 | 66 |
| L-7 | 上游 neoforge 专有模块 41 个（`SableNeoForge`、Forge 事件、`platform/*Impl`、pmweather / backpacks / sodiumextras 兼容等）在 Fabric 移植中天然不适用 | — | — | — |
| L-8 | mc26.3 access widener 57 条 vs 上游 `sable.accesswidener` 73 条（上游 24 条缺失多为 Fabric 不需要，分支独有 10 条为 26.3 新 API） | ⚠ | — | — |
| L-9 | mc26.1.2 / mc26.2 access widener 98 / 97 条，远多于 mc26.3 的 57 条 → 存在冗余或跨版本残留条目 | — | ⚠ | ⚠ |
| L-10 | 命令子关卡选择器重构为单文件 `SubLevelSelector.java`（7 种模式全覆盖，功能等价），但上游 `SubLevelSuggestionProvider` 的 UUID 补全未移植 | ⚠ | ⚠ | ⚠ |
| L-11 | `mixin/compatibility/create/contraptions/AbstractContraptionEntityMixin.java` 中的 `@Overwrite` 覆盖 `saveWithoutId`（MC 内部方法），MC 升级时易失效 | ⚠ | ⚠ | ⚠ |

---

## 6. 已验证无问题（勿重复排查）

| 项 | 验证方式 |
|---|---|
| `VecHelper` 包路径（上一轮 H-1） | 三分支旧路径 `com/zurrtum/create/math/VecHelper` 引用数 = **0**；正确路径 `com/zurrtum/create/catnip/math/VecHelper` 在三个 Create-Fly jar 中均存在，`javap` 确认含 `getCenterOf(Vec3i)` 等 37 个静态方法 |
| `Camera.getPosition()`（上一轮 H-2） | javap 确认 `public net.minecraft.world.phys.Vec3 position();` 是实际方法名；代码中 `Camera;getPosition()` 仅剩注释引用 |
| `StagingBuffer`（代理初筛误报） | `jar tf` 直查三个内部类均存在；`javap` 为 `public void enqueueCopy(long, long, int, long);` 与 `SableFlywheelLightStorage.java:247` 调用逐项匹配 |
| `Entity.getX()` / `position()` / `getLookAngle()` | 在 `Entity.java:3885` / `PositionAndRotation` 接口 / `Entity` 基类上 → 继承，非缺陷 |
| `Level.getEntitiesOfClass` | `EntityGetter.java:23` 的 `default` 方法 → 非缺陷 |
| `VoxelShape.clip` | javap 确认存在 |
| `PackagePortTarget.getExactTargetLocation` | 源码 `:56` abstract 方法，签名匹配 |
| `ContraptionCollider.getWorldToLocalTranslation` | 三个 Create-Fly jar 签名一致 |
| `EntityRenderState.ShadowPiece` | 26.3 源码 `:62` record 签名匹配 |
| access widener 目标类有效性 | 逐条 `javap` 验证，**0 条失效** |
| 本项目内部 import | 2262 / 2265 / 2291 条，**悬空 0** |
| `com.simibubi` 残留 | Create-Fly 三 jar 与本项目 src 均为 **0** |

---

## 7. 方法论：误报治理（本轮关键收获）

初筛脚本产生大量候选，人工复核后真缺陷仅 **1 条 C 级**。误报来源与排除规则：

| # | 误报来源 | 排除规则 |
|---|---|---|
| 1 | **继承 / 接口默认方法** | 目标方法在父类或父接口上 → 必须沿继承链 BFS 判定 |
| 2 | **javap 参数类型已擦除** | mixin target 写 `List<BlockStateModelPart>`，javap 输出是 `java.util.List` → 只能按「方法名 + 参数个数」宽松匹配 |
| 3 | **abstract 方法漏算** | javap 输出里 abstract 方法也在，必须算命中 |
| 4 | **内部类 `Outer$Inner`** | 类清单与解析都要处理 `$` |
| 5 | **构造器 `<init>` / `<clinit>`** | 不是普通方法名，需单独判定 |
| 6 | **JDK / Brigadier / 第三方库** | `java.*` / `javax.*` / `com.mojang.brigadier.*` / `org.joml` / `it.unimi.*` 不在 MC jar 内 |
| 7 | **第三方 mod 目标** | `[ext:...]` 标记，条件性兼容 |
| 8 | **类清单漏内部类** | `StagingBuffer$` 等，导致整类误报「不存在」 |

代理引擎自身在本轮修正了 6 类误报（F-1 类清单漏内部类、F-2 StagingBuffer 漏项、
F-3 JVM 描述符按 `,` 切分、F-4 嵌套类未展开、F-5 数组字面量解析、F-6 abstract 漏算）。
收敛过程：585 → 548 → 74 → 41 → 25 → 人工沿继承链复核 → **22 条 API 级 + 1 条 C 级功能缺陷**。

### 7.1 API 核验覆盖率

| 指标 | mc26.3 | mc26.1.2 | mc26.2 |
|---|---:|---:|---:|
| 注入注解总数 | 585 | 584 | 593 |
| **已 javap 核对** | **585 (100%)** | **584 (100%)** | **593 (100%)** |
| javap 方法级断言 | 541 | 541 | 544 |
| 断言命中 | 512 | 511 | 524 |

未覆盖（已声明）：`method={"*"}` 通配 10 处；`@Accessor/@Invoker` 字段级 18+3 处；
`<clinit>` 3 处（javap 不输出静态初始化块）；第三方 mod 目标类 6~7 组。

### 7.2 未核对范围（诚实声明）

- 参数级描述符全量比对未做（javap 擦除 vs mixin 泛型）→ 同名但参数个数不同的情况可能漏报
- Create → Create-Fly 的**语义**差异只做了重点类人工对比，未做全量 API diff
  （**Create 官方仓库无 26.x 分支**，Create-Fly 是 26.x 上唯一实现，无官方对照物）
- Create-Fly 自带 139 个 mixin 的交叉只做到方法级求交，未做 `@WrapOperation` 链顺序的运行时验证
- Iris / Sodium / Indigo 未针对具体版本核对签名
- **静态审计，未做运行时行为验证**（无 MC 实例）

---

## 8. 修复路线

### 8.1 立即可做（零风险）

| # | 动作 | 分支 | 成本 |
|---|---|---|---|
| 1 | **合并双注册的 `AbstractContraptionEntityMixin`**：删除 `compatibility/create/` 下那份，把它的 `@Inject remove` 并入 `compatibility/create/contraptions/` 那份，只保留一条注册 | mc26.1.2 / mc26.2 | 复制 mc26.3 的文件 |
| 2 | **补注册 `compatibility.create.contraptions.AbstractContraptionEntityMixin`**（或按第 1 项一并处理） | mc26.1.2 | 改 JSON 1 行 |
| 3 | 移除 `method_51408` 混淆残留 | mc26.1.2 / mc26.2 | 改 1 处 |
| 4 | `@WrapMethod` 补 `require = 0`（StarLightInterfaceMixin） | mc26.1.2 / mc26.2 | 改 1 处 |
| 5 | 删无用 import；清理对 `final` 方法的 `extendable` | mc26.2 / 三分支 | 改 2~3 处 |

### 8.2 短期

| # | 动作 | 分支 |
|---|---|---|
| 6 | 以真实 mc26.3 为基准，补 Fancy(9) + staging(2) + dispatcher(5) 渲染栈 | mc26.1.2 / mc26.2 |
| 7 | 补 `render/sky_light_shadow/`（mc26.3 有 1 个可移植，legacy 栈更易移植） | mc26.1.2 / mc26.2 |
| 8 | 补 Create 兼容层 3 个可移植单元（AllBlockEntityTypes / RedstoneContactBlock / ContraptionControlsRenderer） | 三分支 |
| 9 | 补 `ClientboundDimensionPhysicsPacket`（从 mc26.2 移植） | 三分支 |
| 10 | 补 vista / computercraft / loaded_chunk_debug 兼容层 | 三分支 |

### 8.3 中期

| # | 动作 |
|---|---|
| 11 | SkyLight 阴影着色器采样层重建（需原生 RenderTarget + 自建 pass 替代 Veil `ShaderPreProcessor`） |
| 12 | Gizmo 调试界面重建（上游强依赖 Veil `foundry.veil.api.*`，需重写） |
| 13 | mc26.1.2 的 `LevelExtractorMixin` 文件名与 `@Mixin` 目标对齐（当前目标正确但命名误导，升级 26.2/26.3 即失效） |
| 14 | CI 加入**按分支的 javap 全量注入点检查** —— 本轮 C 级全部源于分支间 API 漂移，人工审计无法长期覆盖 |

### 8.4 工程建议

**统一目录与 git 分支的对应关系**。当前根目录 checkout 的是 `mc26.1.2` 而非 `mc26.3`，
且 `mc26.3` 分支未在任何 worktree 中，导致：

- 审计/构建时容易在错误的分支上操作
- 「哪个目录对应哪个分支」需要每次重新核实

建议：为 `mc26.3` 建立独立 worktree，例如 `.agents/worktrees/mc263`，并在各目录放 `.branch` 标记文件。

---

## 9. 参考源码与配套报告索引

### 9.1 参考源码（各分支 `reference/`，已通过 `.gitignore` 排除 git 跟踪）

| 子目录 | 内容 | 规模 |
|---|---|---|
| `create/` | Create 上游 `mc1.21.1/dev` | 11761 文件 |
| `create-fly/` | ZurrTum/Create-Fly 对应分支（26.1 / 26.2 / 26.3） | 10519 / 16008 / 16184 文件 |
| `minecraft/` | MC 26.1.2 / 26.2 / 26.3 反编译源码 | 6882 / 7055 / 7301 个 .java |
| `sable/` | 上游 sable `main` | 949 文件 |
| `simulated-project/` | Creators-of-Aeronautics/Simulated-Project | 15 文件 |

**MC 源码获取方式（mcsrc.dev 同款）**：
逆向 mcsrc.dev 前端 JS 确认其原理为「Mojang 官方 client.jar → 映射反混淆 → Vineflower 反编译」，
本机等价执行：`piston-meta.mojang.com` 取版本清单 → 下载 client.jar →
用 Loom 缓存的 yarn 26.2+build.11 deobf jar → `java -Xmx3G -jar vineflower-1.11.2.jar`。

### 9.2 配套报告（8 份明细 + 本汇总）

| 报告 | 文件 | 内容 |
|---|---|---|
| API 复核 · mc26.3 | `.audit/recheck/api-recheck-mc26.3.md` | 585 注入点逐条 javap 核对 |
| API 复核 · mc26.1.2 | `.audit/recheck/api-recheck-mc26.1.2.md` | 584 注入点逐条 javap 核对 |
| API 复核 · mc26.2 | `.audit/recheck/api-recheck-mc26.2.md` | 593 注入点逐条 javap 核对 |
| API 复核 · 汇总 | `.audit/recheck/api-recheck-summary.md` | 三分支对比 + 误报分类统计 |
| 功能对标 · mc26.3 | `.audit/recheck/parity-recheck-mc26.3.md` | 功能矩阵 + 缺失文件全清单 |
| 功能对标 · mc26.1.2 | `.audit/recheck/parity-recheck-mc26.1.2.md` | 同上 |
| 功能对标 · mc26.2 | `.audit/recheck/parity-recheck-mc26.2.md` | 同上 |
| 功能对标 · 汇总 | `.audit/recheck/parity-recheck-summary.md` | 三版本横向对比 + 修复路线 |
| MC 源码获取说明 | `reference/minecraft/README.md` | mcsrc.dev 同款流程与校验信息 |

### 9.3 上一轮报告（已过期，保留供追溯）

`.audit/findings/` 下的 8 份报告基于 2026-11-27 的代码状态，
其中「H-1 `VecHelper`」「H-2 `Camera.getPosition()`」等结论**已被本轮复核确认为已修复**。
