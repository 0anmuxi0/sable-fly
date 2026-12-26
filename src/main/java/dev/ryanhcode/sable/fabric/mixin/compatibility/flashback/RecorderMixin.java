package dev.ryanhcode.sable.fabric.mixin.compatibility.flashback;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.fabric.compatibility.flashback.SableRecording;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.moulberry.flashback.record.Recorder", remap = false)
abstract class RecorderMixin {
   @Unique
   private final SableRecording sable$recording = new SableRecording();

   @Inject(method = "writeCustomSnapshot", at = @At("TAIL"))
   private void sable$writeSnapshot(Consumer<Packet<? super ClientGamePacketListener>> packets, CallbackInfo ci) {
      this.sable$recording.snapshot(packets);
   }

   // Capture exactly when Flashback writes a tick, not on paused client ticks or on the UDP thread.
   @ModifyArg(method = "writeLocalData", index = 1, at = @At(value = "INVOKE",
      target = "Lcom/moulberry/flashback/io/AsyncReplaySaver;writeGamePackets(Lnet/minecraft/network/codec/StreamCodec;Ljava/util/List;Ljava/util/Map;)V"))
   private List<Packet<? super ClientGamePacketListener>> sable$writeFrame(List<Packet<? super ClientGamePacketListener>> packets) {
      this.sable$recording.frame(packets::add);
      return packets;
   }

   // The first List.add drains PLAY packets. Bundles have already been unpacked at this point.
   @WrapOperation(method = "flushPackets", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z", ordinal = 0))
   private boolean sable$recordPlotPacket(List<?> packets, Object value, Operation<Boolean> add) {
      Packet<?> replacement = this.sable$recording.replace((Packet<?>)value);
      return replacement != null && add.call(packets, replacement);
   }
}
