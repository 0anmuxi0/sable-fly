package dev.ryanhcode.sable.mixin.dynamic_directional_shading;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.mixinterface.dynamic_directional_shading.ModelBlockRendererCacheExtension;
import dev.ryanhcode.sable.render.dynamic_shade.SableDynamicDirectionalShading;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 26.3: directional shading is computed inside BlockModelLighter.getDirectionalBrightness
 * (CardinalLighting.byFace) instead of BlockAndTintGetter.getShade. A sub-level quad is forced to
 * full brightness so its own orientation drives the shading instead of world axes.
 */
@Mixin(BlockModelLighter.class)
public class AmbientOcclusionFaceMixin {
    @WrapOperation(method = {"getDirectionalBrightness"}, at = {@At(value = "INVOKE", target = "Lnet/minecraft/world/level/CardinalLighting;byFace(Lnet/minecraft/core/Direction;)F")})
    private static float sable$neutralShade(CardinalLighting lighting, Direction direction, Operation<Float> original) {
        if (SableDynamicDirectionalShading.isEnabled()
            && ((ModelBlockRendererCacheExtension)(Object) BlockModelLighterCacheAccessor.current()).sable$getOnSubLevel()) {
            return 1.0F;
        }
        return original.call(lighting, direction);
    }

    /**
     * Reflection-free access to the active ThreadLocal cache instance for the shade gate.
     */
    private static final class BlockModelLighterCacheAccessor {
        static Object current() {
            try {
                java.lang.reflect.Field field = BlockModelLighter.class.getDeclaredField("CACHE");
                field.setAccessible(true);
                return ((ThreadLocal<?>)field.get(null)).get();
            } catch (ReflectiveOperationException e) {
                return null;
            }
        }
    }
}
