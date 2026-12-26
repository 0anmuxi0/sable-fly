package dev.ryanhcode.sable.mixin.sublevel_render.impl.vanilla;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.ryanhcode.sable.sublevel.render.SubLevelBatchedTerrainRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender.ImprovedFogTextures;
import net.minecraft.client.renderer.oit.OitStage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ChunkSectionsToRender.class})
public abstract class ChunkSectionsToRenderMixin {
   // Both renderGroup and the OIT passes delegate to renderLayers in 26.4.
   @Inject(method = "renderLayers", at = @At("TAIL"))
   private void sable$renderSubLevelTerrain(
      ChunkSectionLayer[] layers,
      GpuSampler sampler,
      RenderPass renderPass,
      GpuTextureView atlas,
      GpuTextureView lightmap,
      ImprovedFogTextures improvedFogTextures,
      boolean wireframe,
      OitStage oitStage,
      boolean hasWaterMask,
      CallbackInfo ci
   ) {
      SubLevelBatchedTerrainRenderer.renderLayers(
         (ChunkSectionsToRender)(Object)this, layers, sampler, renderPass, atlas, lightmap, improvedFogTextures, wireframe, oitStage, hasWaterMask
      );
   }
}
