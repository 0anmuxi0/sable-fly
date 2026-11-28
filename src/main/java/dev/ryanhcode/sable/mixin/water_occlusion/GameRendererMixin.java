package dev.ryanhcode.sable.mixin.water_occlusion;

import dev.ryanhcode.sable.SableClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps the water occlusion manager in sync with the current level every frame: it clears region meshes when the
 * player changes world and refreshes the {@code WaterOcclusionRenderer.isEnabled} flag used by the occlusion mixins.
 */
@Mixin({GameRenderer.class})
public abstract class GameRendererMixin {
   @Inject(
      method = {"render(Lnet/minecraft/client/DeltaTracker;Z)V"},
      at = {@At("HEAD")}
   )
   private void sable$updateWaterOcclusionManager(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
      SableClient.WATER_OCCLUSION_RENDERER.update();
   }
}
