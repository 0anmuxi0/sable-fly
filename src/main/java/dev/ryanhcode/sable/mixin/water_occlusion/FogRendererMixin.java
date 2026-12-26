package dev.ryanhcode.sable.mixin.water_occlusion;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.mixinterface.water_occlusion.CameraWaterOcclusionExtension;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Fog rendering needs the cached medium even when other camera consumers ignore occluded fluids. */
@Mixin(FogRenderer.class)
public class FogRendererMixin {
    @WrapOperation(
        method = "getFogType",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getFogType()Lnet/minecraft/world/level/material/FogType;"),
        require = 1
    )
    private FogType sable$getUnoccludedFogType(Camera instance, Operation<FogType> original) {
        CameraWaterOcclusionExtension camera = (CameraWaterOcclusionExtension)instance;
        boolean previous = camera.sable$isIgnoreOcclusion();
        camera.sable$setIgnoreOcclusion(true);
        try {
            return original.call(instance);
        } finally {
            camera.sable$setIgnoreOcclusion(previous);
        }
    }
}
