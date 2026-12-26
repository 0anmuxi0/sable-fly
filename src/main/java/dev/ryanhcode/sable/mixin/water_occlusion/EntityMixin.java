package dev.ryanhcode.sable.mixin.water_occlusion;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.sublevel.water_occlusion.WaterOcclusionContainer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 26.3: updateFluidHeightAndDoFluidPushing / updateFluidOnEyes were refactored onto
 * EntityFluidInteraction and the eye state is now derived from isEyeInFluid tag checks, so the
 * occlusion hooks target the surviving swim/eye paths instead of the removed helpers.
 */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @Shadow
    private Level level;
    @Shadow
    public abstract Vec3 position();
    @Shadow
    public abstract boolean isSwimming();
    @Shadow
    public abstract void setSwimming(boolean swimming);
    @Shadow
    public abstract double getX();
    @Shadow
    public abstract double getEyeY();
    @Shadow
    public abstract double getZ();

    @Unique
    private boolean sable$isOccluded() {
        WaterOcclusionContainer<?> container = WaterOcclusionContainer.getContainer(this.level);
        return container != null && container.isOccluded(this.position());
    }

    @WrapOperation(method = {"updateSwimming"}, at = {@At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setSwimming(Z)V")})
    public void sable$inWaterCheck(Entity instance, boolean swimming, Operation<Void> original) {
        if (swimming && this.sable$isOccluded()) {
            original.call(instance, false);
            return;
        }
        original.call(instance, swimming);
    }

    @Inject(method = {"updateSwimming"}, at = {@At("TAIL")})
    public void sable$clearSwimInOccludedRegion(CallbackInfo ci) {
        if (this.isSwimming() && this.sable$isOccluded()) {
            this.setSwimming(false);
        }
    }

    @Unique
    private FluidState sable$occludeEyeFluid(FluidState state, double eyeX, double eyeY, double eyeZ) {
        WaterOcclusionContainer<?> container = WaterOcclusionContainer.getContainer(this.level);
        if (!state.isEmpty() && container != null && container.isOccluded(new Vec3(eyeX, eyeY, eyeZ))) {
            return Fluids.EMPTY.defaultFluidState();
        }
        return state;
    }
}
