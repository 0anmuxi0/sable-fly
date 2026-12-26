package dev.ryanhcode.sable.mixin.compatibility.create.schematics;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.zurrtum.create.client.content.schematics.client.SchematicTransformation;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.mixinhelpers.compatibility.create.SubLevelOutlinePose;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value={SchematicTransformation.class})
public abstract class SchematicTransformMixin {

    @Shadow
    public abstract BlockPos getAnchor();

    @WrapOperation(require = 0, method = "applyTransformations", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/Vec3;subtract(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", ordinal = 0))
    private Vec3 sable$transformFromSublevel(Vec3 position, Vec3 camera, Operation<Vec3> original, @Local(argsOnly = true) PoseStack stack) {
        var subLevel = Sable.HELPER.getContainingClient((Position)Vec3.atCenterOf(this.getAnchor()));
        if (subLevel == null) return original.call(position, camera);
        var pose = subLevel.renderPose();
        SubLevelOutlinePose.apply(pose, stack);
        return original.call(position, SubLevelOutlinePose.plotCamera(pose, camera));
    }
}
