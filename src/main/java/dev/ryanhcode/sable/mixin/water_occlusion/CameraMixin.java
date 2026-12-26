package dev.ryanhcode.sable.mixin.water_occlusion;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.ryanhcode.sable.mixinterface.water_occlusion.CameraWaterOcclusionExtension;
import dev.ryanhcode.sable.sublevel.water_occlusion.WaterOcclusionContainer;
import net.minecraft.client.Camera;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Camera.class)
public class CameraMixin implements CameraWaterOcclusionExtension {
    @Shadow
    private Vec3 position;
    @Shadow
    private Level level;

    @Unique
    private boolean sable$ignoreOcclusion = false;

    @ModifyReturnValue(method = "getFogType", at = @At("RETURN"), require = 1)
    private FogType sable$filterOccludedFog(FogType original) {
        if (this.sable$ignoreOcclusion) {
            return original;
        }
        if (original == FogType.WATER || original == FogType.LAVA) {
            if (this.sable$isOccluded()) {
                return FogType.NONE;
            }
        }
        return original;
    }

    @Override
    public void sable$setIgnoreOcclusion(boolean ignore) {
        this.sable$ignoreOcclusion = ignore;
    }

    @Override
    public boolean sable$isIgnoreOcclusion() {
        return this.sable$ignoreOcclusion;
    }

    @Override
    public boolean sable$isOccluded() {
        WaterOcclusionContainer<?> container = WaterOcclusionContainer.getContainer(this.level);
        return container != null && container.isOccluded(this.position);
    }
}
