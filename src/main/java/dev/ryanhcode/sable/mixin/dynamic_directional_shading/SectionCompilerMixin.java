package dev.ryanhcode.sable.mixin.dynamic_directional_shading;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinterface.dynamic_directional_shading.ModelBlockRendererCacheExtension;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.block.BlockModelLighter;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Flags the per-thread BlockModelLighter cache while compiling a section that lives inside a
 * sub-level plot, so the AO/shade overrides only apply to sub-level geometry.
 */
@Mixin(SectionCompiler.class)
public class SectionCompilerMixin {
    @Inject(method = {"compile"}, at = {@At("HEAD")})
    private void sable$preCompile(SectionPos sectionPos, RenderSectionRegion region, VertexSorting vertexSorting, SectionBufferBuilderPack pack, CallbackInfoReturnable<SectionCompiler.Results> cir) {
        ClientLevel level = Minecraft.getInstance().level;
        SubLevelContainer container = SubLevelContainer.getContainer(level);
        LevelPlot plot = container == null ? null : container.getPlot(new net.minecraft.world.level.ChunkPos(sectionPos.chunk().x, sectionPos.chunk().z));
        ((ModelBlockRendererCacheExtension)(Object) BlockModelLighterCacheHolder.current()).sable$setOnSubLevel(plot != null);
    }

    @Inject(method = {"compile"}, at = {@At("TAIL")})
    private void sable$postCompile(SectionPos sectionPos, RenderSectionRegion region, VertexSorting vertexSorting, SectionBufferBuilderPack pack, CallbackInfoReturnable<SectionCompiler.Results> cir) {
        ((ModelBlockRendererCacheExtension)(Object) BlockModelLighterCacheHolder.current()).sable$setOnSubLevel(false);
    }

    private static final class BlockModelLighterCacheHolder {
        static Object current() {
            try {
                java.lang.reflect.Field field = BlockModelLighter.class.getDeclaredField("CACHE");
                field.setAccessible(true);
                return ((ThreadLocal<?>)field.get(null)).get();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("BlockModelLighter.CACHE unavailable", e);
            }
        }
    }
}
