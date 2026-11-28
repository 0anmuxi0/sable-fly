package dev.ryanhcode.sable.mixin.dynamic_directional_shading;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.mixinterface.dynamic_directional_shading.ModelBlockRendererCacheExtension;
import dev.ryanhcode.sable.render.dynamic_shade.SableDynamicDirectionalShading;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.core.Direction;
import net.minecraft.world.level.CardinalLighting;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * MC 26.1.2 has no BlockModelLighter.getDirectionalBrightness (26.3 only), and
 * BlockAndTintGetter.getShade(Direction, Z) was removed in 26.x. The only source of
 * directional brightness is CardinalLighting.byFace(Direction), invoked from
 * BlockModelLighter.prepareQuadAmbientOcclusion and BlockModelLighter.prepareQuadFlat.
 * Wrap both call sites: on a sub-level quad return full brightness so the sub-level's own
 * orientation drives the shading instead of the world axes.
 */
@Mixin(BlockModelLighter.class)
public class AmbientOcclusionFaceMixin {
    @Shadow
    @Final
    private static ThreadLocal<BlockModelLighter.Cache> CACHE;

    @WrapOperation(
        method = "prepareQuadAmbientOcclusion",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/CardinalLighting;byFace(Lnet/minecraft/core/Direction;)F")
    )
    private float sable$neutralShadeAmbient(CardinalLighting lighting, Direction direction, Operation<Float> original) {
        if (SableDynamicDirectionalShading.isEnabled()
            && ((ModelBlockRendererCacheExtension)(Object)CACHE.get()).sable$getOnSubLevel()) {
            return 1.0F;
        }
        return original.call(lighting, direction);
    }

    @WrapOperation(
        method = "prepareQuadFlat",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/CardinalLighting;byFace(Lnet/minecraft/core/Direction;)F")
    )
    private float sable$neutralShadeFlat(CardinalLighting lighting, Direction direction, Operation<Float> original) {
        if (SableDynamicDirectionalShading.isEnabled()
            && ((ModelBlockRendererCacheExtension)(Object)CACHE.get()).sable$getOnSubLevel()) {
            return 1.0F;
        }
        return original.call(lighting, direction);
    }
}
