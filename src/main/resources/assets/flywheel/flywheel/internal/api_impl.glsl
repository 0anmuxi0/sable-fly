struct FlwLightAo {
    vec2 light;
    float ao;
};

/// Sable: scene-aware lighting. Scene 0 is the vanilla (non sub-level) scene.
bool flw_light(uint scene, vec3 worldPos, vec3 normal, out FlwLightAo light);

/// Sable: scene-aware light fetch.
bool flw_lightFetch(uint scene, ivec3 blockPos, out vec2 light);

/// Get the light at the given world position relative to flw_renderOrigin from the given normal.
/// This may be interpolated for smooth lighting.
bool flw_light(vec3 worldPos, vec3 normal, out FlwLightAo light);

/// Fetches the light value at the given block position.
/// Returns false if the light for the given block is not available.
bool flw_lightFetch(ivec3 blockPos, out vec2 light);
