package dev.ryanhcode.sable.fabric.compatibility.flashback;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.resources.Identifier;

// Flashback forwards custom payloads even when the viewer is far outside vanilla chunk tracking range.
public record ReplayPayload(byte[] bytes) implements CustomPacketPayload {
   public static final Type<ReplayPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("sable", "flashback_v1"));
   private static final int MAX_BYTES = 1024 * 1024 - 256;
   public static final StreamCodec<RegistryFriendlyByteBuf, ReplayPayload> CODEC = StreamCodec.of(
      (buf, payload) -> buf.writeByteArray(payload.bytes), buf -> new ReplayPayload(buf.readByteArray(MAX_BYTES))
   );

   public ReplayPayload {
      if (bytes.length == 0 || bytes.length > MAX_BYTES) {
         throw new IllegalArgumentException("Invalid Sable replay payload size: " + bytes.length);
      }
   }

   @Override
   public Type<ReplayPayload> type() {
      return TYPE;
   }

   static ClientboundCustomPayloadPacket reset() {
      return new ClientboundCustomPayloadPacket(new ReplayPayload(new byte[]{0}));
   }

   static ClientboundCustomPayloadPacket pose(ReplayPose frame) {
      var out = Unpooled.buffer(1 + ReplayPose.BYTES, 1 + ReplayPose.BYTES);
      try {
         out.writeByte(1);
         frame.write(out);
         return new ClientboundCustomPayloadPacket(new ReplayPayload(out.array()));
      } finally {
         out.release();
      }
   }

   // Encode only the supported vanilla updates. Never tunnel an arbitrary game packet.
   static ClientboundCustomPayloadPacket wrap(Packet<?> packet, ClientSubLevelContainer container) {
      var out = new RegistryFriendlyByteBuf(Unpooled.buffer(256, MAX_BYTES), container.getLevel().registryAccess());
      try {
         switch (packet) {
            case ClientboundLevelChunkWithLightPacket p -> { out.writeByte(2); ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(out, p); }
            case ClientboundLightUpdatePacket p -> { out.writeByte(3); ClientboundLightUpdatePacket.STREAM_CODEC.encode(out, p); }
            case ClientboundBlockEntityDataPacket p -> { out.writeByte(4); ClientboundBlockEntityDataPacket.STREAM_CODEC.encode(out, p); }
            case ClientboundBlockUpdatePacket p -> { out.writeByte(5); ClientboundBlockUpdatePacket.STREAM_CODEC.encode(out, p); }
            case ClientboundSectionBlocksUpdatePacket p -> { out.writeByte(6); ClientboundSectionBlocksUpdatePacket.STREAM_CODEC.encode(out, p); }
            case ClientboundBlockEventPacket p -> { out.writeByte(7); ClientboundBlockEventPacket.STREAM_CODEC.encode(out, p); }
            default -> throw new IllegalArgumentException("Unsupported plot update: " + packet.type());
         }
         byte[] data = new byte[out.readableBytes()];
         out.readBytes(data);
         return new ClientboundCustomPayloadPacket(new ReplayPayload(data));
      } catch (IndexOutOfBoundsException e) {
         Sable.LOGGER.warn("Skipping oversized Flashback plot update: {}", packet.type());
         return null;
      } finally {
         out.release();
      }
   }

   // The vanilla section decoder allocates arrays from the declared count before reading the changes.
   static ClientboundSectionBlocksUpdatePacket decodeSection(RegistryFriendlyByteBuf in) {
      int start = in.readerIndex();
      SectionPos.STREAM_CODEC.decode(in);
      int count = in.readVarInt();
      if (count < 0 || count > 4096 || count > in.readableBytes()) return null;
      in.readerIndex(start);
      return ClientboundSectionBlocksUpdatePacket.STREAM_CODEC.decode(in);
   }

   public void apply(Minecraft client) {
      var server = client.getSingleplayerServer();
      var connection = client.getConnection();
      if (server == null || !server.getClass().getName().equals("com.moulberry.flashback.playback.ReplayServer")
         || connection == null || !connection.getConnection().isMemoryConnection() || client.level == null) {
         return;
      }
      ClientSubLevelContainer container = SubLevelContainer.getContainer(client.level);
      if (container == null) return;

      var in = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(this.bytes), connection.registryAccess());
      try {
         int kind = in.readUnsignedByte();
         if (kind == 0) {
            if (in.isReadable()) return;
            for (ClientSubLevel subLevel : List.copyOf(container.getAllSubLevels())) {
               container.removeSubLevel(subLevel, SubLevelRemovalReason.REMOVED);
            }
         } else if (kind == 1) {
            if (in.readableBytes() != ReplayPose.BYTES) return;
            ReplayPose frame = ReplayPose.read(in);
            if (container.getSubLevel(frame.id()) instanceof ReplayPose.Target target) {
               target.sable$applyReplayPose(frame);
            }
         } else {
            Packet<ClientGamePacketListener> packet = switch (kind) {
               case 2 -> ClientboundLevelChunkWithLightPacket.STREAM_CODEC.decode(in);
               case 3 -> ClientboundLightUpdatePacket.STREAM_CODEC.decode(in);
               case 4 -> ClientboundBlockEntityDataPacket.STREAM_CODEC.decode(in);
               case 5 -> ClientboundBlockUpdatePacket.STREAM_CODEC.decode(in);
               case 6 -> decodeSection(in);
               case 7 -> ClientboundBlockEventPacket.STREAM_CODEC.decode(in);
               default -> null;
            };
            if (!in.isReadable() && SableRecording.isPlotPacket(packet, container)) packet.handle(connection);
         }
      } finally {
         in.release();
      }
   }
}
