package dev.ryanhcode.sable.mixin.sign_interaction;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SignBlockEntity.class)
public abstract class SignBlockEntityMixin {
    // Vanilla compares the player and sign in the same coordinate space.
    @WrapOperation(method = "getSlotPlayerIsFacing", require = 1,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getX()D"))
    private double sable$facingPlayerX(Player player, Operation<Double> original) {
        SignBlockEntity sign = (SignBlockEntity) (Object) this;
        SubLevel plot = sign.getLevel() == null ? null : Sable.HELPER.getContaining(sign.getLevel(), sign.getBlockPos());
        return plot == null ? original.call(player) : plot.logicalPose().transformPositionInverse(player.position()).x;
    }

    @WrapOperation(method = "getSlotPlayerIsFacing", require = 1,
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getZ()D"))
    private double sable$facingPlayerZ(Player player, Operation<Double> original) {
        SignBlockEntity sign = (SignBlockEntity) (Object) this;
        SubLevel plot = sign.getLevel() == null ? null : Sable.HELPER.getContaining(sign.getLevel(), sign.getBlockPos());
        return plot == null ? original.call(player) : plot.logicalPose().transformPositionInverse(player.position()).z;
    }
}
