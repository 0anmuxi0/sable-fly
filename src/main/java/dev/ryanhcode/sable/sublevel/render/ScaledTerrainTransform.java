package dev.ryanhcode.sable.sublevel.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import org.joml.Matrix4fc;

public record ScaledTerrainTransform(Matrix4fc modelView, int atlasWidth, int atlasHeight, float skyLightScale)
   implements DynamicGpuDataStorage.DynamicGpuData {
   @Override
   public void write(ByteBuffer buffer) {
      Std140Builder.intoBuffer(buffer).putMat4f(this.modelView).putIVec2(this.atlasWidth, this.atlasHeight).putFloat(this.skyLightScale);
   }
}
