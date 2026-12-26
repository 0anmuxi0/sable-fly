package dev.ryanhcode.sable.mixin.entity.entity_swimming;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.Arrays;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Camera.NearPlane;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({Camera.class})
public abstract class CameraMixin {
   @Shadow
   private Vec3 position;
   @Shadow
   private Level level;

   @Shadow
   public abstract NearPlane getNearPlane(float var1);

   // Cache the actual medium once per update, before any per-consumer occlusion filtering.
   @ModifyReturnValue(method = "calculateFogType", at = @At("RETURN"), require = 1)
   private FogType sable$subLevelFogType(FogType original) {
      if (original != FogType.NONE) {
         return original;
      }

      BoundingBox3d bounds = new BoundingBox3d(
         this.position.x - 0.5, this.position.y - 0.5, this.position.z - 0.5, this.position.x + 0.5, this.position.y + 0.5, this.position.z + 0.5
      );
      for (SubLevel subLevel : Sable.HELPER.getAllIntersecting(this.level, bounds)) {
         FogType fogType = this.sable$sampleSubLevelFog(((ClientSubLevel)subLevel).renderPose());
         if (fogType != FogType.NONE) {
            return fogType;
         }
      }
      return original;
   }

   @Unique
   private FogType sable$sampleSubLevelFog(Pose3dc pose) {
      Vec3 localPosition = pose.transformPositionInverse(this.position);
      BlockPos localBlockPosition = BlockPos.containing(localPosition);
      FluidState fluid = this.level.getFluidState(localBlockPosition);
      if (fluid.getType().getUseCameraPositionForFogDetection()
         && localPosition.y < localBlockPosition.getY() + fluid.getHeightForCamera(this.level, localBlockPosition)) {
         return fluid.getType().getFogType();
      }

      NearPlane nearPlane = this.getNearPlane(Minecraft.getInstance().options.fov().get());
      for (Vec3 planeDir : Arrays.asList(
         nearPlane.getPointOnPlane(0.0F, 0.0F), nearPlane.getTopLeft(), nearPlane.getTopRight(), nearPlane.getBottomLeft(), nearPlane.getBottomRight()
      )) {
         Vec3 point = pose.transformPositionInverse(this.position.add(planeDir));
         BlockPos pos = BlockPos.containing(point);
         FluidState sample = this.level.getFluidState(pos);
         if (!sample.isEmpty() && !sample.getType().getUseCameraPositionForFogDetection()) {
            if (point.y <= pos.getY() + sample.getHeightForCamera(this.level, pos)) {
               return sample.getType().getFogType();
            }
         } else if (this.level.getBlockState(pos).is(Blocks.POWDER_SNOW)) {
            return FogType.POWDER_SNOW;
         }
      }
      return FogType.NONE;
   }
}
