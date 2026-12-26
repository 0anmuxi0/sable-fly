package dev.ryanhcode.sable.mixin.compatibility.exposure;

import dev.ryanhcode.sable.Sable;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"io.github.mortuusars.exposure.client.animation.CameraPoses"})
public class CameraPosesMixin {
    @Inject(require = 0, method = {"applyStand"}, at = {@At("RETURN")})
    private void sable$applyStand(Vec3 original, CallbackInfoReturnable<Vec3> cir) {
        cir.setReturnValue(Sable.HELPER.projectOutOfSubLevel(null, cir.getReturnValue()));
    }
}
