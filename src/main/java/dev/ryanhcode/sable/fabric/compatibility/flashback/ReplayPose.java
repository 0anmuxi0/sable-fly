package dev.ryanhcode.sable.fabric.compatibility.flashback;

import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.util.SableBufferUtils;
import io.netty.buffer.ByteBuf;
import java.util.UUID;

// Flashback can consume many frames without ticking the client during a seek. Keep both endpoints.
public record ReplayPose(UUID id, Pose3d previous, Pose3d current) {
   // UUID and two poses, each with three double vectors and one float quaternion.
   static final int BYTES = 2 * Long.BYTES + 2 * (9 * Double.BYTES + 4 * Float.BYTES);

   static ReplayPose capture(UUID id, Pose3dc previous, Pose3dc current) {
      return new ReplayPose(id, new Pose3d(previous), new Pose3d(current));
   }

   boolean matches(Pose3dc previous, Pose3dc current) {
      return same(this.previous, previous) && same(this.current, current);
   }

   private static boolean same(Pose3dc a, Pose3dc b) {
      return a.position().equals(b.position()) && a.orientation().equals(b.orientation())
         && a.rotationPoint().equals(b.rotationPoint()) && a.scale().equals(b.scale());
   }

   void write(ByteBuf out) {
      out.writeLong(this.id.getMostSignificantBits());
      out.writeLong(this.id.getLeastSignificantBits());
      writePose(out, this.previous);
      writePose(out, this.current);
   }

   static ReplayPose read(ByteBuf in) {
      return new ReplayPose(new UUID(in.readLong(), in.readLong()), readPose(in), readPose(in));
   }

   private static void writePose(ByteBuf out, Pose3d pose) {
      SableBufferUtils.write(out, pose);
      SableBufferUtils.write(out, pose.scale());
   }

   private static Pose3d readPose(ByteBuf in) {
      Pose3d pose = SableBufferUtils.read(in, new Pose3d());
      SableBufferUtils.read(in, pose.scale());
      return pose;
   }

   public interface Target {
      void sable$applyReplayPose(ReplayPose frame);
   }
}
