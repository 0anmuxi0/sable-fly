package dev.ryanhcode.sable.mixin.sublevel_render.impl.sodium;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.render.SubLevelRenderData;
import dev.ryanhcode.sable.sublevel.render.SubLevelRenderer;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sodium 26.x renders terrain through its own pipeline instead of {@code LevelRenderer.compileSections}.
 * Sub-level sections still need to be compiled once per frame, so this mirrors the vanilla
 * {@code impl/vanilla/LevelRendererMixin#sable$compileSubLevels} hook on Sodium's {@code setupTerrain}.
 * <p>
 * Sodium is not on the compile classpath: the target is a string and every Sodium type is avoided,
 * so the mixin is purely {@link Pseudo} and only applied when Sodium is present
 * (see {@code AbstractSableMixinPlugin#shouldApplyMixin}).
 */
@Pseudo
@Mixin(
   targets = {"net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer"},
   remap = false
)
public abstract class SodiumWorldRendererMixin {
   @ModifyReturnValue(
      method = {"getVisibleChunkCount"},
      at = {@At("RETURN")},
      remap = false,
      require = 0
   )
   public int sable$includeSubLevelSections(int original) {
      ClientLevel level = Minecraft.getInstance().level;
      ClientSubLevelContainer container = SubLevelContainer.getContainer(level);
      if (container == null) {
         return original;
      } else {
         int sum = original;

         for (ClientSubLevel subLevel : container.getAllSubLevels()) {
            SubLevelRenderData renderData = subLevel.getRenderData();
            if (renderData != null) {
               sum += renderData.getVisibleSectionCount();
            }
         }

         return sum;
      }
   }

   @Inject(
      method = {"setupTerrain"},
      at = {@At("TAIL")},
      remap = false,
      require = 0
   )
   private void sable$compileSubLevelSections(CallbackInfo ci) {
      Minecraft minecraft = Minecraft.getInstance();
      ClientLevel level = minecraft.level;
      if (level == null) {
         return;
      }

      ClientSubLevelContainer container = SubLevelContainer.getContainer(level);
      if (container == null) {
         return;
      }

      PrioritizeChunkUpdates chunkUpdates = minecraft.options.prioritizeChunkUpdates().get();
      RenderRegionCache renderRegionCache = new RenderRegionCache();
      net.minecraft.client.Camera mainCamera = minecraft.gameRenderer.getMainCamera();

      for (ClientSubLevel subLevel : container.getAllSubLevels()) {
         SubLevelRenderData renderData = subLevel.getRenderData();
         if (renderData != null) {
            renderData.compileSections(chunkUpdates, renderRegionCache, mainCamera);
         }
      }

      SubLevelRenderer.getDispatcher().preRenderChunks(mainCamera);
   }

   @Inject(
      method = {"scheduleRebuildForChunk"},
      at = {@At("TAIL")},
      remap = false,
      require = 0
   )
   private void sable$markSubLevelSectionDirty(int x, int y, int z, boolean playerChanged, CallbackInfo ci) {
      ClientLevel level = Minecraft.getInstance().level;
      SubLevelContainer container = SubLevelContainer.getContainer(level);
      if (container == null || !container.inBounds(x, z)) {
         return;
      }

      ClientSubLevel subLevel = (ClientSubLevel)container.getPlot(x, z).getSubLevel();
      SubLevelRenderData renderData = subLevel.getRenderData();
      if (renderData != null) {
         renderData.setDirty(x, y, z, playerChanged);
      }
   }
}
