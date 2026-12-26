package dev.ryanhcode.sable.fabric.mixin.compatibility.flashback;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.fabric.compatibility.flashback.ReplayPose;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientSubLevel.class)
abstract class ClientSubLevelMixin implements ReplayPose.Target {
   @Shadow private float lastRenderPosePartialTick;
   @Unique private ReplayPose sable$frame;

   @Override
   public void sable$applyReplayPose(ReplayPose frame) {
      this.sable$frame = frame;
      ClientSubLevel subLevel = (ClientSubLevel)(Object)this;
      subLevel.getInterpolator().buffer.clear();
      subLevel.logicalPose().set(frame.previous());
      subLevel.updateLastPose();
      subLevel.logicalPose().set(frame.current());
      subLevel.forceUpdateBounds();
      this.lastRenderPosePartialTick = -1.0F;
   }

   // Skip the normal copy to keep the recorded previous endpoint across paused ticks and seeks.
   @WrapWithCondition(method = "tick", at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/sublevel/ClientSubLevel;updateLastPose()V"))
   private boolean sable$copyLivePose(ClientSubLevel instance) {
      return this.sable$frame == null;
   }

   @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
      target = "Ldev/ryanhcode/sable/network/client/SubLevelSnapshotInterpolator;getInterpolatedPose()Ldev/ryanhcode/sable/companion/math/Pose3dc;"))
   private Pose3dc sable$useRecordedPose(Pose3dc interpolated) {
      return this.sable$frame == null ? interpolated : this.sable$frame.current();
   }
}
