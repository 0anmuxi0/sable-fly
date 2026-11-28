package dev.ryanhcode.sable.mixin.compatibility.create.super_glue;

import com.zurrtum.create.infrastructure.packet.c2s.SuperGlueRemovalPacket;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.Position;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value={SuperGlueRemovalPacket.class})
public class SuperGlueRemovalPacketMixin {
    @Redirect(require = 0, method={"handle"}, at=@At(value="INVOKE", target="Lnet/minecraft/server/level/ServerPlayer;distanceToSqr(Lnet/minecraft/world/phys/Vec3;)D"))
    private double sable$distanceSquared(ServerPlayer instance, Vec3 vec3) {
        return Sable.HELPER.distanceSquaredWithSubLevels(instance.level(), (Position)instance.position(), (Position)vec3);
    }
}

