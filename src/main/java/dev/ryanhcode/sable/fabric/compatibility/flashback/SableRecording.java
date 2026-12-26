package dev.ryanhcode.sable.fabric.compatibility.flashback;

import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.network.packets.ClientboundSableSnapshotDualPacket;
import dev.ryanhcode.sable.network.packets.ClientboundSableSnapshotInfoDualPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFinalizeSubLevelPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundSableUDPActivationPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundStartTrackingSubLevelPacket;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.world.level.ChunkPos;

public final class SableRecording {
   private final Map<UUID, ReplayPose> lastFrames = new HashMap<>();

   private static ClientSubLevelContainer container() {
      return SubLevelContainer.getContainer(Minecraft.getInstance().level);
   }

   public void snapshot(Consumer<Packet<? super ClientGamePacketListener>> packets) {
      this.lastFrames.clear();
      packets.accept(ReplayPayload.reset());
      ClientSubLevelContainer container = container();
      if (container == null) return;

      var origin = container.getOrigin();
      for (ClientSubLevel subLevel : container.getAllSubLevels()) {
         if (subLevel.isRemoved()) continue;
         var plot = subLevel.getPlot();
         long pos = ChunkPos.pack(plot.plotPos.x() - origin.x(), plot.plotPos.z() - origin.y());
         ReplayPose pose = ReplayPose.capture(subLevel.getUniqueId(), subLevel.lastPose(), subLevel.logicalPose());
         packets.accept(new ClientboundCustomPayloadPacket(new ClientboundStartTrackingSubLevelPacket(
            pos, pose.id(), pose.previous(), pose.current(), new BoundingBox3i(plot.getBoundingBox()), subLevel.getName(), 0
         )));
         for (PlotChunkHolder holder : plot.getLoadedChunks()) {
            if (holder.getChunk() == null) continue;
            var chunk = new ClientboundLevelChunkWithLightPacket(holder.getChunk(), plot.getLightEngine(), null, null);
            var wrapped = ReplayPayload.wrap(chunk, container);
            if (wrapped != null) packets.accept(wrapped);
         }
         if (subLevel.isFinalized()) packets.accept(new ClientboundCustomPayloadPacket(new ClientboundFinalizeSubLevelPacket(pos)));
         packets.accept(ReplayPayload.pose(pose));
         this.lastFrames.put(pose.id(), pose);
      }
   }

   public void frame(Consumer<Packet<? super ClientGamePacketListener>> packets) {
      ClientSubLevelContainer container = container();
      if (container == null) return;
      this.lastFrames.keySet().removeIf(id -> container.getSubLevel(id) == null);
      for (ClientSubLevel subLevel : container.getAllSubLevels()) {
         if (subLevel.isRemoved()) continue;
         UUID id = subLevel.getUniqueId();
         ReplayPose last = this.lastFrames.get(id);
         if (last != null && last.matches(subLevel.lastPose(), subLevel.logicalPose())) continue;
         ReplayPose pose = ReplayPose.capture(id, subLevel.lastPose(), subLevel.logicalPose());
         packets.accept(ReplayPayload.pose(pose));
         this.lastFrames.put(id, pose);
      }
   }

   public Packet<?> replace(Packet<?> packet) {
      if (packet instanceof ClientboundCustomPayloadPacket custom) {
         // A plot can leave and re-enter tracking within one tick, even with an identical pose.
         if (custom.payload() instanceof ClientboundStartTrackingSubLevelPacket start) {
            this.lastFrames.remove(start.subLevelID());
         }
         // Never record a server-supplied replay command or transport token. Record actual client poses instead.
         if (custom.payload() instanceof ReplayPayload || custom.payload() instanceof ClientboundSableUDPActivationPacket
            || custom.payload() instanceof ClientboundSableSnapshotDualPacket || custom.payload() instanceof ClientboundSableSnapshotInfoDualPacket) {
            return null;
         }
         return packet;
      }
      ClientSubLevelContainer container = container();
      return container != null && isPlotPacket(packet, container) ? ReplayPayload.wrap(packet, container) : packet;
   }

   static boolean isPlotPacket(Packet<?> packet, ClientSubLevelContainer container) {
      return switch (packet) {
         case ClientboundLevelChunkWithLightPacket p -> container.inBounds(p.x(), p.z());
         case ClientboundLightUpdatePacket p -> container.inBounds(p.x(), p.z());
         case ClientboundBlockEntityDataPacket p -> container.inBounds(p.getPos());
         case ClientboundBlockUpdatePacket p -> container.inBounds(p.getPos());
         case ClientboundBlockEventPacket p -> container.inBounds(p.getPos());
         case ClientboundSectionBlocksUpdatePacket p -> {
            boolean[] inPlot = {false};
            p.runUpdates((pos, state) -> inPlot[0] = container.inBounds(pos));
            yield inPlot[0];
         }
         case null, default -> false;
      };
   }
}
