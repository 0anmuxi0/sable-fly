package dev.ryanhcode.sable.fabric.mixin.compatibility.flashback;

import dev.ryanhcode.sable.fabric.compatibility.flashback.ReplayPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.moulberry.flashback.Flashback", remap = false)
abstract class FlashbackMixin {
   @Inject(method = "onInitialize", at = @At("TAIL"))
   private void sable$registerReplayCodec(CallbackInfo ci) {
      PayloadTypeRegistry.clientboundPlay().register(ReplayPayload.TYPE, ReplayPayload.CODEC);
   }

   @Inject(method = "onInitializeClient", at = @At("TAIL"))
   private void sable$registerReplayReceiver(CallbackInfo ci) {
      ClientPlayNetworking.registerGlobalReceiver(ReplayPayload.TYPE, (payload, context) -> payload.apply(context.client()));
   }
}
