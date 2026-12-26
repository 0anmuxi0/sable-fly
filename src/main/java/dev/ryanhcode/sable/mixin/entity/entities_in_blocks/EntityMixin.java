package dev.ryanhcode.sable.mixin.entity.entities_in_blocks;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.function.BooleanSupplier;
import net.minecraft.CrashReport;
import net.minecraft.CrashReportCategory;
import net.minecraft.ReportedException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier.StepBasedCollector;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Entity.class})
public abstract class EntityMixin {
   @Shadow
   private Level level;

   @Shadow
   public abstract boolean isAlive();

   @Shadow
   protected abstract AABB makeBoundingBox(Vec3 position);

   @Shadow
   protected abstract void onInsideBlock(BlockState state, BooleanSupplier centerInsideBlock);

   // Use the same movement segment and visited set as vanilla, including axis split moves.
   @Inject(require = 1, method = "checkInsideBlocks(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/InsideBlockEffectApplier$StepBasedCollector;Lit/unimi/dsi/fastutil/longs/LongSet;I)I",
      at = {@At("TAIL")}
   )
   private void sable$checkInsideBlocks(Vec3 from, Vec3 to, StepBasedCollector collector, LongSet visited, int maxIterations, CallbackInfoReturnable<Integer> cir) {
      AABB bounds = this.makeBoundingBox(to);
      Entity entity = (Entity)(Object)this;
      BoundingBox3d localBounds = new BoundingBox3d(bounds);

      for (SubLevel intersecting : Sable.HELPER.getAllIntersecting(this.level, new BoundingBox3d(bounds))) {
         localBounds.set(bounds);
         localBounds.transformInverse(intersecting.logicalPose(), localBounds);
         BlockPos minPos = BlockPos.containing(localBounds.minX + 1.0E-7, localBounds.minY + 1.0E-7, localBounds.minZ + 1.0E-7);
         BlockPos maxPos = BlockPos.containing(localBounds.maxX - 1.0E-7, localBounds.maxY - 1.0E-7, localBounds.maxZ - 1.0E-7);
         boolean projected = SubLevelHelper.pushEntityLocalIfNeeded(intersecting, entity);

         try {
            if (this.level.hasChunksAt(minPos, maxPos)) {
               Vec3 localFrom = projected ? intersecting.logicalPose().transformPositionInverse(from) : from;
               Vec3 localTo = projected ? intersecting.logicalPose().transformPositionInverse(to) : to;
               MutableBlockPos mutableBlockPos = new MutableBlockPos();

               for (int i = minPos.getX(); i <= maxPos.getX(); i++) {
                  for (int j = minPos.getY(); j <= maxPos.getY(); j++) {
                     for (int k = minPos.getZ(); k <= maxPos.getZ(); k++) {
                        if (!this.isAlive()) {
                           return;
                        }

                        mutableBlockPos.set(i, j, k);
                        BlockState blockState = this.level.getBlockState(mutableBlockPos);
                        if (blockState.isAir() || !visited.add(mutableBlockPos.asLong())) {
                           continue;
                        }

                        try {
                           VoxelShape shape = blockState.getEntityInsideCollisionShape(this.level, mutableBlockPos, entity);
                           blockState.entityInside(this.level, mutableBlockPos, entity, collector, true);
                           this.onInsideBlock(blockState, () -> shape.clip(localFrom, localTo, mutableBlockPos) != null);
                        } catch (Throwable var21) {
                           CrashReport crashReport = CrashReport.forThrowable(var21, "Colliding entity with block");
                           CrashReportCategory crashReportCategory = crashReport.addCategory("Block being collided with");
                           crashReportCategory.setDetail("Block", blockState);
                           crashReportCategory.setDetail("Block location", mutableBlockPos.immutable());
                           throw new ReportedException(crashReport);
                        }
                     }
                  }
               }
            }
         } finally {
            SubLevelHelper.popEntityLocalIfNeeded(intersecting, entity, projected);
         }
      }
   }
}
