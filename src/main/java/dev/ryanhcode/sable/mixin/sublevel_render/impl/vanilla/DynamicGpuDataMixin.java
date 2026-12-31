package dev.ryanhcode.sable.mixin.sublevel_render.impl.vanilla;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.ryanhcode.sable.mixinterface.sublevel_render.TerrainUniformsExtension;
import dev.ryanhcode.sable.sublevel.render.ScaledTerrainTransform;
import net.minecraft.client.renderer.DynamicGpuData;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DynamicGpuData.class)
public abstract class DynamicGpuDataMixin implements TerrainUniformsExtension {
   @Shadow @Final private DynamicGpuDataStorageMapped<ScaledTerrainTransform> terrain;

   @ModifyExpressionValue(method = "<init>", at = @At(value = "FIELD",
      target = "Lnet/minecraft/client/renderer/DynamicGpuData;TERRAIN_TRANSFORM_UBO_SIZE:I"))
   private int sable$padTerrainUniform(int size) {
      // Vanilla allocates 72 bytes. A float at byte 72 fits in the std140 block rounded up to 80 bytes.
      return (size + Float.BYTES + 15) & ~15;
   }

   @Inject(method = "writeTerrainTransform", at = @At("HEAD"), cancellable = true)
   private void sable$writeWorldTerrainTransform(Matrix4fc modelView, int atlasWidth, int atlasHeight,
                                               CallbackInfoReturnable<GpuBufferSlice> cir) {
      cir.setReturnValue(this.sable$writeTerrainTransform(modelView, atlasWidth, atlasHeight, 1.0F));
   }

   @Override
   public GpuBufferSlice sable$writeTerrainTransform(Matrix4fc modelView, int atlasWidth, int atlasHeight, float skyLightScale) {
      return this.terrain.writeData(new ScaledTerrainTransform(modelView, atlasWidth, atlasHeight, skyLightScale));
   }
}
