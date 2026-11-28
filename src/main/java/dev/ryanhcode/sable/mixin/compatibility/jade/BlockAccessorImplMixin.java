package dev.ryanhcode.sable.mixin.compatibility.jade;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"snownee.jade.impl.BlockAccessorImpl"})
public class BlockAccessorImplMixin {
    @WrapOperation(require = 0, method = {"lambda$handleRequest$0"}, at = {@At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;distSqr(Lnet/minecraft/core/Vec3i;)D")})
    private static double sable$distSqr(BlockPos instance, Vec3i vec3i, Operation<Double> original, ServerLevel world) {
        return Sable.HELPER.distanceSquaredWithSubLevels(world, instance.getX(), instance.getY(), instance.getZ(), vec3i.getX() + 0.5, vec3i.getY() + 0.5, vec3i.getZ() + 0.5);
    }
}
