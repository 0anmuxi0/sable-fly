package dev.ryanhcode.sable.mixin.compatibility.create.frogports;

import com.llamalad7.mixinextras.sugar.Local;
import com.zurrtum.create.AllHandle;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.Position;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value={AllHandle.class})
public class PackagePortPlacementPacketMixin {
    @Redirect(require = 0, method={"onPackagePortPlacement"}, at=@At(value="INVOKE", target="Lnet/minecraft/world/phys/Vec3;closerThan(Lnet/minecraft/core/Position;D)Z"))
    private static boolean sable$handle(Vec3 instance, Position position, double d, @Local(argsOnly=true) ServerGamePacketListenerImpl listener) {
        return Sable.HELPER.distanceSquaredWithSubLevels(listener.player.level(), (Position)instance, position.x(), position.y(), position.z()) < d * d;
    }
}
