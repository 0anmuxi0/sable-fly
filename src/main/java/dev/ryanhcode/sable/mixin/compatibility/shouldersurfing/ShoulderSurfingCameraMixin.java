package dev.ryanhcode.sable.mixin.compatibility.shouldersurfing;

import dev.ryanhcode.sable.Sable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = {"com.github.exopandora.shouldersurfing.client.ShoulderSurfingCamera"})
public class ShoulderSurfingCameraMixin {
    @Redirect(require = 0, method = {"maxZoom"}, at = {@At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;distanceTo(Lnet/minecraft/world/phys/Vec3;)D")})
    private static double distanceTo(Vec3 instance, Vec3 vec, BlockGetter level) {
        return level instanceof Level ? Math.sqrt(Sable.HELPER.distanceSquaredWithSubLevels((Level)level, instance, vec)) : instance.distanceTo(vec);
    }
}
