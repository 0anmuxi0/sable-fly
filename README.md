# Sable Fly

A Fabric 26.x port of [Sable](https://github.com/ryanhcode/sable). Choose the branch that matches your Minecraft version. `main` keeps the 26.1.2 source and maintenance notes.

| Branch | Minecraft | Local regression |
| --- | --- | --- |
| `mc26.4` | 26.4 | 12 GameTests; also tests Flashback 0.50.0 recording, replay, and seeking, including with Sodium 0.9.4 |
| `mc26.3` | 26.3 | 12 GameTests |
| `mc26.2` | 26.2 | 12 GameTests |
| `mc26.1.2` | 26.1.2 | 12 GameTests |

## Local build

Use JDK 25. After accepting the Minecraft EULA, run `./gradlew --no-scan text jar`; on Windows, use `gradlew.bat`. The test server binds to the local loopback address. The 12 tests include 11 project tests and 1 vanilla self-check. See [Local testing](docs/CI-CD.md) for details.

## Compatibility

- 26.4 requires Fabric API and the Fabric build of Forge Config API Port. Create-Fly 26.3 is for compilation reference only and must not be loaded on 26.4.
- Back up old saves before upgrading. External sub-level files are separated into storage volumes; older versions cannot read the new standalone slots.
- Physics tests use random positions near the origin. Single-precision physics has precision limits at extreme distances, and not all third-party mod combinations have been tested.

## 26.2 porting notes

### Rendering

- Sub-level rendering is rewritten for 26.2's extraction pipeline: the immediate-mode `renderBlockEntities` dispatcher is intentionally empty; block entities are extracted by `LevelExtractorMixin` and transformed during `LevelRenderer.submitBlockEntities`.
- The batched terrain path present in 26.3 is disabled; per-block submission is kept pending a GPU-visibility root cause.
- 26.2 has no `RenderTypes.linesDepthBias()`; high-contrast block outlines fall back to `RenderTypes.lines()`.

### Particles

- `getLightCoords(F)I` moved from `TerrainParticle` to the `Particle` base class, so the injection target moves with it.
- `TerrainParticleMixin` no longer `extends Particle` — when a mixin's superclass equals its target, mixin hierarchy validation rejects it ("Super class 'Particle' was not found in the hierarchy of target class 'Particle'"). Position fields are read through `@Shadow` instead.

### Fluids

- `FluidState.getHeightForCamera(...)` was removed in 26.2; `SubLevelFluidHelper` uses `getHeight(...)` for both the collision top and the eye-height check.

### Physics

- `RapierPhysicsPipeline.getLinearVelocity/getAngularVelocity` return a zero snapshot for removed bodies instead of throwing. Serializing unloaded sub-levels during server shutdown used to abort world saving with `Body has been removed`.

### Dynamic directional shading

- `SectionCompiler.compile` uses the 26.2 four-parameter signature `(SectionPos, RenderSectionRegion, VertexSorting, SectionBufferBuilderPack)`.
- The AO cache `ThreadLocal` lives in `BlockModelLighter`, not `SectionCompiler`; the cache mixin targets the correct class.

### Entities

- `Entity.setRemoved` is final on 26.2, so deregistration hooks are injected into `remove(RemovalReason)` instead.
- The 1.21.1 passenger-pinning overwrite in `saveWithoutId` is dropped — 26.2 already pins passengers to the anchor.
- The interpolation mixin reads 26.2's `InterpolationHandler` accessors (`hasActiveInterpolation()/yRot()/xRot()`); 26.3's `PositionAndRotation` and `createInterpolationHandler()` invoker do not exist.

### Plot persistence

- Chunk serialization uses 26.2 `Strategy`-based paletted-container codecs and `getCompoundOrEmpty` NBT accessors.
- Sub-level compilation skips tasks while `SectionRenderDispatcher` still has a null `SectionCompiler` (26.2 injects it after model load), instead of crashing on first use.
