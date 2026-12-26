void flw_shaderLight() {
    FlwLightAo light;

    // Sable: inside a sub-level, sample the sub-level's lighting scene with its own coordinate space.
    #ifdef FLW_EMBEDDED
    uint sceneId = 0u;
    vec4 vertexLightingPos = flw_vertexPos;
    if (flw_vertexLightingSceneId != 0u) {
        sceneId = flw_vertexLightingSceneId;
        vertexLightingPos = flw_vertexLightingPos;
    }

    if (flw_light(sceneId, vertexLightingPos.xyz, flw_vertexNormal, light)) {
        flw_fragLight = max(flw_fragLight, light.light);
        // Sub-levels may be rendered with a scaled sky light (see ClientSubLevel#getLatestSkyLightScale).
        flw_fragLight.y *= flw_skyLightScale;

        if (flw_material.ambientOcclusion) {
            flw_fragColor.rgb *= light.ao;
        }
    }
    #else
    if (flw_light(flw_vertexPos.xyz, flw_vertexNormal, light)) {
        flw_fragLight = max(flw_fragLight, light.light);

        if (flw_material.ambientOcclusion) {
            flw_fragColor.rgb *= light.ao;
        }
    }
    #endif
}
