package dev.ryanhcode.sable.mixin.compatibility.shouldersurfing;

import com.llamalad7.mixinextras.sugar.Local;
import dev.ryanhcode.sable.Sable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = {"com.github.exopandora.shouldersurfing.client.ObjectPicker"})
public class ObjectPickerMixin {
    @Redirect(require = 0, method = {"pick"}, at = {@At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;distanceTo(Lnet/minecraft/world/phys/Vec3;)D")})
    public double distanceTo(Vec3 instance, Vec3 vec, Player player) {
        return Math.sqrt(Sable.HELPER.distanceSquaredWithSubLevels(player.level(), instance, vec));
    }

    @Redirect(require = 0, method = {"pickEntities"}, at = {@At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;distanceToSqr(Lnet/minecraft/world/phys/Vec3;)D")})
    public double distanceToSq(Vec3 instance, Vec3 vec, Player player) {
        return Sable.HELPER.distanceSquaredWithSubLevels(player.level(), instance, vec);
    }
}
