package dev.ryanhcode.sable.fabric.compatibility.flashback;

import dev.ryanhcode.sable.companion.math.Pose3d;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;

// Standalone regression checks; no running client, mod loader or server is required.
public final class FlashbackReplayTest {
   public static void main(String[] args) {
      UUID id = UUID.randomUUID();
      Pose3d previous = new Pose3d();
      previous.position().set(1, 2, 3);
      Pose3d current = new Pose3d();
      current.rotationPoint().set(8, -1, 90);
      current.orientation().set(0.5, 0.5, 0.5, 0.5);
      current.scale().set(3, 4, 5);
      ReplayPose frame = ReplayPose.capture(id, previous, current);
      if (!frame.matches(previous, current)) throw new AssertionError("stationary frame not deduplicated");
      previous.position().zero();
      if (frame.matches(previous, current)) throw new AssertionError("previous pose alias or motion lost");
      current.scale().zero();
      if (frame.matches(frame.previous(), current)) throw new AssertionError("scale change ignored");

      var payload = (ReplayPayload)ReplayPayload.pose(frame).payload();
      var wire = new RegistryFriendlyByteBuf(Unpooled.buffer(), null, null);
      try {
         ReplayPayload.CODEC.encode(wire, payload);
         ReplayPayload.CODEC.encode(wire, (ReplayPayload)ReplayPayload.reset().payload());
         var in = Unpooled.wrappedBuffer(ReplayPayload.CODEC.decode(wire).bytes());
         try {
            if (in.readUnsignedByte() != 1) throw new AssertionError("pose tag");
            ReplayPose restored = ReplayPose.read(in);
            if (!id.equals(restored.id()) || !frame.matches(restored.previous(), restored.current()) || in.isReadable()) {
               throw new AssertionError("pose endpoints did not round trip");
            }
         } finally {
            in.release();
         }
         byte[] reset = ReplayPayload.CODEC.decode(wire).bytes();
         if (reset.length != 1 || reset[0] != 0 || wire.isReadable()) throw new AssertionError("empty seek reset");
         if (new SableRecording().replace(new net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket(payload)) != null) {
            throw new AssertionError("recorder accepted a network-supplied replay command");
         }
         net.minecraft.core.SectionPos.STREAM_CODEC.encode(wire, net.minecraft.core.SectionPos.of(0, 0, 0));
         wire.writeVarInt(4097);
         wire.writeZero(4097);
         if (ReplayPayload.decodeSection(wire) != null) throw new AssertionError("oversized section accepted");
      } finally {
         wire.release();
      }
      rejectSize(0);
      rejectSize(1024 * 1024);
   }

   private static void rejectSize(int size) {
      try {
         new ReplayPayload(new byte[size]);
         throw new AssertionError("accepted invalid replay packet size " + size);
      } catch (IllegalArgumentException expected) {
         // Empty and oversized envelopes must fail before decoding a nested packet.
      }
   }
}
