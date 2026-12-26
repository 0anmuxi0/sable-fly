package dev.ryanhcode.sable.mixin.compatibility.exposure;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"io.github.mortuusars.exposure.world.entity.CameraStandEntity"})
public abstract class CameraStandEntityMixin extends Entity {
    public CameraStandEntityMixin(net.minecraft.world.entity.EntityType<?> type, Level level) {
        super(type, level);
    }

    @Override
    public Vec3 getEyePosition(float f) {
        return Sable.HELPER.projectOutOfSubLevel(this.level(), super.getEyePosition(f));
    }

    @WrapOperation(method = "isInInteractionRange", require = 0, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/LivingEntity;getEyePosition()Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 sable$interactionEye(LivingEntity user, Operation<Vec3> original) {
        Vec3 eye = original.call(user);
        SubLevel plot = Sable.HELPER.getContaining(this);
        return plot == null ? eye : plot.logicalPose().transformPositionInverse(eye);
    }
}
