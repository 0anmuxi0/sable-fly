package dev.ryanhcode.sable.mixin.sublevel_render.impl.sodium;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.render.SubLevelRenderData;
import dev.ryanhcode.sable.sublevel.render.SubLevelRenderer;
import dev.ryanhcode.sable.sublevel.render.dispatcher.SubLevelRenderDispatcher;
import java.util.List;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sodium 26.x renders terrain through a different pipeline than vanilla: chunk layers are bound to
 * {@code RenderPass} / {@code ChunkSectionLayerGroup} instead of {@code RenderType}. The port keeps
 * the sub-level render data in sync with Sodium's terrain passes and accounts for its visible
 * sections in diagnostics, while actual sub-level geometry continues through
 * {@link SubLevelRenderDispatcher}.
 */
@Mixin(value = SodiumWorldRenderer.class, remap = false)
public abstract class SodiumWorldRendererMixin {
    @Shadow
    private ClientLevel level;

    @ModifyReturnValue(method = {"getVisibleChunkCount"}, at = {@At("RETURN")})
    public int sable$includeSubLevelSections(int original) {
        ClientSubLevelContainer container = SubLevelContainer.getContainer(this.level);
        if (container == null) {
            return original;
        }

        int sum = original;
        for (ClientSubLevel subLevel : container.getAllSubLevels()) {
            SubLevelRenderData renderData = subLevel.getRenderData();
            if (renderData != null) {
                sum += renderData.getVisibleSectionCount();
            }
        }
        return sum;
    }

    @Inject(method = {"setupTerrain"}, at = {@At("TAIL")})
    public void sable$compileSubLevelSections(CallbackInfo ci) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel clientLevel = minecraft.level;
        if (clientLevel == null) {
            return;
        }

        ClientSubLevelContainer container = SubLevelContainer.getContainer(clientLevel);
        if (container == null) {
            return;
        }

        PrioritizeChunkUpdates chunkUpdates = minecraft.options.prioritizeChunkUpdates().get();
        RenderRegionCache renderRegionCache = new RenderRegionCache();
        for (ClientSubLevel subLevel : container.getAllSubLevels()) {
            SubLevelRenderData renderData = subLevel.getRenderData();
            if (renderData != null) {
                renderData.compileSections(chunkUpdates, renderRegionCache, minecraft.gameRenderer.mainCamera());
            }
        }

        SubLevelRenderer.getDispatcher().preRenderChunks(minecraft.gameRenderer.mainCamera());
    }

    @Inject(method = {"scheduleRebuildForChunk"}, at = {@At("TAIL")})
    public void sable$markSubLevelSectionDirty(int x, int y, int z, boolean playerChanged, CallbackInfo ci) {
        ClientSubLevelContainer container = SubLevelContainer.getContainer(this.level);
        if (container == null || !container.inBounds(x, z)) {
            return;
        }

        ClientSubLevel subLevel = (ClientSubLevel) Sable.HELPER.getContaining(this.level, new ChunkPos(x, z));
        if (subLevel == null) {
            return;
        }

        SubLevelRenderData renderData = subLevel.getRenderData();
        if (renderData != null) {
            renderData.setDirty(x, y, z, playerChanged);
        }
    }
}
