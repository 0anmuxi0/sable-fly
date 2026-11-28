package dev.ryanhcode.sable.mixin.water_occlusion;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.mixinterface.water_occlusion.CameraWaterOcclusionExtension;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 26.3: fog handling moved to net.minecraft.client.renderer.fog.FogRenderer, and the per-frame
 * fog type comes from getFogType(Camera) which wraps getFluidInCamera. Occlusion must be ignored
 * here so underwater fog stays vanilla-consistent even when the camera sits in an occluded region.
 */
@Mixin(value = FogRenderer.class, remap = false)
public class FogRendererMixin {
    @WrapOperation(method = {"getFogType"}, at = {@At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getFluidInCamera()Lnet/minecraft/world/level/material/FogType;")})
    private static FogType sable$getFluidinCamera(Camera instance, Operation<FogType> original) {
        CameraWaterOcclusionExtension camera = (CameraWaterOcclusionExtension)Minecraft.getInstance().gameRenderer.getMainCamera();
        camera.sable$setIgnoreOcclusion(true);
        FogType type = original.call(instance);
        camera.sable$setIgnoreOcclusion(false);
        return type;
    }
}
