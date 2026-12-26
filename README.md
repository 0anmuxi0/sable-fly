# Sable Fly

[Sable](https://github.com/ryanhcode/sable) 的 Fabric 26.x 移植。请按游戏版本切换分支，`main` 保留 26.1.2 源码和维护说明。

| 分支 | Minecraft | 本地回归 |
| --- | --- | --- |
| `mc26.4` | 26.4 | 12 项 GameTest；另测 Flashback 0.50.0 录制、回放与跳转，含 Sodium 0.9.4 组合 |
| `mc26.3` | 26.3 | 12 项 GameTest |
| `mc26.2` | 26.2 | 12 项 GameTest |
| `mc26.1.2` | 26.1.2 | 12 项 GameTest |

## 本地构建

使用 JDK 25。确认接受 Minecraft EULA 后运行 `./gradlew --no-scan text jar`，Windows 使用 `gradlew.bat`。测试服务器绑定本机回环地址；12 项含 11 个项目用例和 1 个原版自检。详见[本地测试](docs/CI-CD.md)。

## 兼容范围

- 26.4 需要 Fabric API 和 Forge Config API Port 的 Fabric 版。Create-Fly 26.3 仅供编译参考，不应在 26.4 加载。
- 旧存档升级前请备份。子关卡外置文件已区分分卷；旧版不能读取新写出的独立槽。
- 物理测试使用近原点随机位置。单精度物理在极远处有精度限制，并非所有第三方模组组合都经过实测。

## 26.2 移植说明

### Rendering


- Sub-level rendering is rewritten for 26.2's extraction pipeline: the immediate-mode `renderBlockEntities` dispatcher is intentionally empty; block entities are extracted by `LevelExtractorMixin` and transformed during `LevelRenderer.submitBlockEntities`.
- The batched terrain path present in 26.3 is disabled; per-block submission is kept pending a GPU-visibility root cause.
- 26.2 has no `RenderTypes.linesDepthBias()`; high-contrast block outlines fall back to `RenderTypes.lines()`.

### Particles

- `getLightCoords(F)I` moved from `TerrainParticle` to the `Particle` base class, so the injection target moves with it.
- `TerrainParticleMixin` no longer `extends Particle` —  when a mixin's superclass equals its target, mixin hierarchy validation rejects it ("Super class 'Particle' was not found in the hierarchy of target class 'Particle'"). Position fields are read through `@Shadow` instead.

### Fluids

- `FluidState.getHeightForCamera(...)` was removed in 26.2; `SubLevelFluidHelper` uses `getHeight(...)` for both the collision top and the eye-height check.

### Physics

- `RapierPhysicsPipeline.getLinearVelocity/getAngularVelocity` return a zero snapshot for removed bodies instead of throwing. Serializing unloaded sub-levels during server shutdown used to abort world saving with `Body has been removed`.

### Dynamic directional shading

- `SectionCompiler.compile` uses the 26.2 four-parameter signature `(SectionPos, RenderSectionRegion, VertexSorting, SectionBufferBuilderPack)`.
- The AO cache `ThreadLocal` lives in `BlockModelLighter`, not `SectionCompiler`; the cache mixin targets the correct class.

### Entities

- `Entity.setRemoved` is final on 26.2, so deregistration hooks are injected into `remove(RemovalReason)` instead.
- The 1.21.1 passenger-pinning overwrite in `saveWithoutId` is dropped —  26.2 already pins passengers to the anchor.
- The interpolation mixin reads 26.2's `InterpolationHandler` accessors (`hasActiveInterpolation()/yRot()/xRot()`); 26.3's `PositionAndRotation` and `createInterpolationHandler()` invoker do not exist.

### Plot persistence

- Chunk serialization uses 26.2 `Strategy`-based paletted-container codecs and `getCompoundOrEmpty` NBT accessors.
- Sub-level compilation skips tasks while `SectionRenderDispatcher` still has a null `SectionCompiler` (26.2 injects it after model load), instead of crashing on first use.
