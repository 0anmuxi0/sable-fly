package dev.ryanhcode.sable.mixin.particle;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.3: light sampling collapsed into Particle.getLightCoords, so the sub-level scaleLightColor
 * is applied on top of the packed result for particles living inside a sub-level plot.
 */
@Mixin(Particle.class)
public abstract class TerrainParticleMixin {
    @Shadow
    protected double x;
    @Shadow
    protected double y;
    @Shadow
    protected double z;

    @Inject(method = {"getLightCoords"}, at = {@At("RETURN")}, cancellable = true)
    private void sable$scaleLightColor(float partialTick, CallbackInfoReturnable<Integer> cir) {
        ClientSubLevel subLevel = Sable.HELPER.getContainingClient(BlockPos.containing(this.x, this.y, this.z));
        if (subLevel != null) {
            cir.setReturnValue(subLevel.scaleLightColor(cir.getReturnValueI()));
        }
    }
}
