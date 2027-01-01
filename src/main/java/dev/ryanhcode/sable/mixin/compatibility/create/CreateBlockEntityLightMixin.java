package dev.ryanhcode.sable.mixin.compatibility.create;

import com.llamalad7.mixinextras.sugar.Local;
import com.zurrtum.create.client.foundation.blockEntity.renderer.SmartBlockEntityRenderer;
import dev.ryanhcode.sable.compatibility.create.flywheel.FlywheelCompat;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = SmartBlockEntityRenderer.class, remap = false)
public abstract class CreateBlockEntityLightMixin {
    // Water wheels copy light into their buffered model inside extractRenderState.
    // Updating the outer render state afterwards cannot change that copy.
    @ModifyArg(method = "getLightCoords(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)I",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/LightCoordsUtil;getLightCoords("
                    + "Lnet/minecraft/world/level/BlockAndLightGetter;Lnet/minecraft/core/BlockPos;)I"), index = 1, require = 1)
    private static BlockPos sable$physicalLightPos(BlockPos pos, @Local(argsOnly = true) Level level) {
        if (!(level instanceof ClientLevel client)) return pos;
        ClientSubLevel parent = FlywheelCompat.getContainingSubLevel(client, pos);
        if (parent == null) return pos;
        return BlockPos.containing(parent.renderPose().transformPosition(Vec3.atCenterOf(pos)));
    }
}
