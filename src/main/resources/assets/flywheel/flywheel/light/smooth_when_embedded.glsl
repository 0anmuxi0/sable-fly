void flw_shaderLight() {
    #ifdef FLW_EMBEDDED
    FlwLightAo light;

    // Sable: inside a sub-level, sample the sub-level's lighting scene with its own coordinate space.
    uint sceneId = 0u;
    vec4 vertexLightingPos = flw_vertexPos;
    if (flw_vertexLightingSceneId != 0u) {
        sceneId = flw_vertexLightingSceneId;
        vertexLightingPos = flw_vertexLightingPos;
    }

    if (flw_light(sceneId, vertexLightingPos.xyz, flw_vertexNormal, light)) {
        flw_fragLight = max(flw_fragLight, light.light);
        flw_fragLight.y *= flw_skyLightScale;

        if (flw_material.ambientOcclusion) {
            flw_fragColor.rgb *= light.ao;
        }
    }
    #endif
}
