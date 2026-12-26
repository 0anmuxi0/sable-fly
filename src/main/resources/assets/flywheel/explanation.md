Sable's sub-levels each contain their own lighting sections and lighting data.

These shaders are the Create-Fly 26.3 (bundled Flywheel, `com.zurrtum.create.client.flywheel.*`) versions of
Flywheel's lighting shaders, patched to be aware of an additional "scene ID" per sub-level:

- `light_lut.glsl` / `api_impl.glsl`: scene-aware `flw_light(uint scene, ...)` / `flw_lightFetch(uint scene, ...)`.
  The stock 26.3 signatures are kept as overloads that delegate to scene 0 so Create's own shaders keep compiling.
- `common.vert` / `api_impl.frag`: declare `_flw_lightingSceneId`, `_flw_skyLightScale`, `_flw_lightingSceneMatrix`
  (set from `EmbeddedEnvironmentMixin`) and pass them to the fragment stage as `flw_vertexLightingSceneId`,
  `flw_skyLightScale`, `flw_vertexLightingPos` under `FLW_EMBEDDED`.
- `light/*.glsl`: sample the sub-level's scene and apply the sky light scale when embedded.

Upstream 1.21.1 overrides: `.upstream-sable/neoforge/src/main/resources/assets/flywheel` (based on Engine-Room/Flywheel 1.21.1).
