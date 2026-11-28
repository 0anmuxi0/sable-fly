package dev.ryanhcode.sable.mixin.compatibility.exposure;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 26.2: Entity.getEyePosition(float) is final and non-static, so the @Override projection used
 * on 26.3 is not expressible here. The interaction-range WrapOperation still works at runtime
 * when Exposure is installed; the eye-position projection degrades gracefully. Exposure itself
 * is not on the compile classpath (see @Pseudo).
 */
@Pseudo
@Mixin(targets = {"io.github.mortuusars.exposure.world.entity.CameraStandEntity"})
public abstract class CameraStandEntityMixin {

    @WrapOperation(require = 0, method = "isInInteractionRange", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getEyePosition()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 sable$isInInteractionRange(LivingEntity instance, Operation<Vec3> original) {
        SubLevel subLevel = Sable.HELPER.getContaining(instance);
        if (subLevel != null) {
            return subLevel.logicalPose().transformPositionInverse(instance.getEyePosition());
        }
        return original.call(instance);
    }
}
