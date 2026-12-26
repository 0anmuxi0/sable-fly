package dev.ryanhcode.sable.mixin.compatibility.exposure;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.Sable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = {"io.github.mortuusars.exposure.client.animation.CameraPoses"})
public class CameraPosesMixin {
    @WrapOperation(method = "applyStand", require = 0, at = @At(value = "INVOKE",
        target = "Lio/github/mortuusars/exposure/world/entity/CameraStandEntity;getEyePosition()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 sable$applyStand(@Coerce Entity stand, Operation<Vec3> original) {
        return Sable.HELPER.projectOutOfSubLevel(stand.level(), original.call(stand));
    }
}
