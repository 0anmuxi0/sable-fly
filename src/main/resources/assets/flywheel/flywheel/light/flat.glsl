void flw_shaderLight() {
    vec2 embeddedLight;

    // Sable: inside a sub-level, fetch from the sub-level's lighting scene in its own coordinate space.
    #ifdef FLW_EMBEDDED
    if (flw_vertexLightingSceneId != 0u) {
        if (flw_lightFetch(flw_vertexLightingSceneId, ivec3(floor(flw_vertexLightingPos.xyz)) + flw_renderOrigin, embeddedLight)) {
            flw_fragLight = max(flw_fragLight, embeddedLight);
            flw_fragLight.y *= flw_skyLightScale;
        }
        return;
    }
    #endif

    if (flw_lightFetch(ivec3(floor(flw_vertexPos.xyz)) + flw_renderOrigin, embeddedLight)) {
        flw_fragLight = max(flw_fragLight, embeddedLight);
    }
}
