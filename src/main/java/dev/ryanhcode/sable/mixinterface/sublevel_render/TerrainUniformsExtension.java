package dev.ryanhcode.sable.mixinterface.sublevel_render;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import org.joml.Matrix4fc;

public interface TerrainUniformsExtension {
   GpuBufferSlice sable$writeTerrainTransform(Matrix4fc modelView, int atlasWidth, int atlasHeight, float skyLightScale);
}
