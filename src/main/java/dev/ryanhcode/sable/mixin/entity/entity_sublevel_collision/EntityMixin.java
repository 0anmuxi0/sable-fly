package dev.ryanhcode.sable.mixin.entity.entity_sublevel_collision;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.ActiveSableCompanion;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.JOMLConversion;
import dev.ryanhcode.sable.index.SableTags;
import dev.ryanhcode.sable.mixinterface.EntityExtension;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.LevelExtension;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.LivingEntityMovementExtension;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.entity_collision.SubLevelEntityCollision;
import java.util.Iterator;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   value = {Entity.class},
   priority = 1100
)
public abstract class EntityMixin implements EntityMovementExtension {
   @Shadow
   public boolean horizontalCollision;
   @Shadow
   public boolean verticalCollision;
   @Shadow
   public boolean verticalCollisionBelow;
   @Shadow
   public boolean minorHorizontalCollision;
   @Unique
   private SubLevel sable$trackingSubLevel = null;
   @Unique
   private UUID sable$lastTrackingSubLevelId = null;
   @Shadow
   private Level level;
   @Shadow
   private Vec3 position;
   @Shadow
   @org.jetbrains.annotations.Nullable
   private BlockState inBlockState;
   @Shadow
   private BlockPos blockPosition;
   @Unique
   private SubLevelEntityCollision.CollisionInfo sable$collisionInfo = null;
   @Unique
   private BlockPos sable$inBlockStatePos = BlockPos.ZERO;

   @Shadow
   protected abstract Vec3 collide(Vec3 var1);

   @Shadow
   protected abstract boolean isHorizontalCollisionMinor(Vec3 var1);

   @Shadow
   public abstract Level level();

   // [L-5] 与 Create-Fly com.zurrtum.create.mixin.EntityMixin（及 client/mixin/EntityMixin）同时作用于 Entity#move，
   //       @WrapOperation 链顺序敏感；require=1 以便 Create-Fly 改签名时立即暴露而非静默退化。
   //       Create-Fly 升级时重点回归：子关卡内实体碰撞 / 坐骑移动 / 游泳推流。
   @WrapOperation(require = 1, method = {"move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;setOnGroundWithMovement(ZZLnet/minecraft/world/phys/Vec3;)V"
      )}
   )
   public void sable$moveInject(Entity instance, boolean bl, boolean horizontalCollision, Vec3 arg, Operation<Void> original) {
      this.horizontalCollision = this.sable$collisionInfo.horizontalCollision;
      this.verticalCollision = this.sable$collisionInfo.verticalCollision;
      this.verticalCollisionBelow = this.sable$collisionInfo.verticalCollisionBelow;
      this.minorHorizontalCollision = this.sable$collisionInfo.minorHorizontalCollision;
      original.call(instance, this.verticalCollisionBelow, this.horizontalCollision, arg);
   }

   // [L-5] 与 Create-Fly com.zurrtum.create.mixin.EntityMixin（及 client/mixin/EntityMixin）同时作用于 Entity#move，
   //       @WrapOperation 链顺序敏感；require=1 以便 Create-Fly 改签名时立即暴露而非静默退化。
   //       Create-Fly 升级时重点回归：子关卡内实体碰撞 / 坐骑移动 / 游泳推流。
   @WrapOperation(require = 1, method = {"restituteMovementAfterCollisions(Lnet/minecraft/world/level/block/state/BlockState;ZZLnet/minecraft/world/phys/Vec3;)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/block/Block;bounceOn(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;D)V"
      )}
   )
   public void updateEntityAfterFallOn(
      Block instance, Level level, BlockState state, BlockPos pos, Entity entity, double fallDistance, Operation<Void> original
   ) {
      if (this.verticalCollision) {
         SubLevel trackingSubLevel = this.sable$trackingSubLevel;
         if (trackingSubLevel == null) {
            original.call(instance, level, state, pos, entity, fallDistance);
         } else {
            boolean projected = SubLevelHelper.pushEntityLocalIfNeeded(trackingSubLevel, entity);

            try {
               BlockPos localOnPos = BlockPos.containing(entity.getX(), entity.getY() - 0.2, entity.getZ());
               Block localBlock = trackingSubLevel.getLevel().getBlockState(localOnPos).getBlock();
               original.call(instance, level, state, pos, entity, fallDistance);
            } finally {
               SubLevelHelper.popEntityLocalIfNeeded(trackingSubLevel, entity, projected);
            }
         }
      }
   }

   // [L-5] 与 Create-Fly com.zurrtum.create.mixin.EntityMixin（及 client/mixin/EntityMixin）同时作用于 Entity#move，
   //       @WrapOperation 链顺序敏感；require=1 以便 Create-Fly 改签名时立即暴露而非静默退化。
   //       Create-Fly 升级时重点回归：子关卡内实体碰撞 / 坐骑移动 / 游泳推流。
   @WrapOperation(require = 1, method = {"move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;checkFallDamage(DZLnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)V"
      )}
   )
   private void sable$checkFallDamage(Entity instance, double movementY, boolean onGround, BlockState state, BlockPos pos, Operation<Void> original) {
      SubLevel trackingSubLevel = this.sable$trackingSubLevel;
      if (trackingSubLevel != null && onGround && this.verticalCollision) {
         boolean projected = SubLevelHelper.pushEntityLocalIfNeeded(trackingSubLevel, instance);

         try {
            BlockPos localOnPos = BlockPos.containing(instance.getX(), instance.getY() - 0.2, instance.getZ());
            BlockState localState = trackingSubLevel.getLevel().getBlockState(localOnPos);
            original.call(instance, movementY, onGround, localState, localOnPos);
         } finally {
            SubLevelHelper.popEntityLocalIfNeeded(trackingSubLevel, instance, projected);
         }
      } else {
         original.call(instance, movementY, onGround, state, pos);
      }
   }

   @WrapOperation(require = 0, method = {"applyEffectsFromBlocks(Ljava/util/List;)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/block/Block;stepOn(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/Entity;)V"
      )}
   )
   private void sable$stepOn(Block instance, Level level, BlockPos pos, BlockState state, Entity entity, Operation<Void> original) {
      SubLevel trackingSubLevel = this.sable$trackingSubLevel;
      if (trackingSubLevel == null) {
         original.call(instance, level, pos, state, entity);
      } else {
         boolean projected = SubLevelHelper.pushEntityLocalIfNeeded(trackingSubLevel, entity);

         try {
            BlockPos localOnPos = BlockPos.containing(entity.getX(), entity.getY() - 0.2, entity.getZ());
            BlockState localState = trackingSubLevel.getLevel().getBlockState(localOnPos);
            original.call(localState.getBlock(), level, localOnPos, localState, entity);
         } finally {
            SubLevelHelper.popEntityLocalIfNeeded(trackingSubLevel, entity, projected);
         }
      }
   }

   // [L-5] 与 Create-Fly com.zurrtum.create.mixin.EntityMixin（及 client/mixin/EntityMixin）同时作用于 Entity#move，
   //       @WrapOperation 链顺序敏感；require=1 以便 Create-Fly 改签名时立即暴露而非静默退化。
   //       Create-Fly 升级时重点回归：子关卡内实体碰撞 / 坐骑移动 / 游泳推流。
   @Redirect(require = 0, method = {"move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/Entity;collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"
      )}
   )
   public Vec3 sable$collideRedirect(Entity entity, Vec3 collisionMotion) {
      Entity self = (Entity)(Object)this;
      Vec3 velocity = Vec3.ZERO;
      if (self instanceof LivingEntity livingEntity) {
         velocity = JOMLConversion.toMojang(((LivingEntityMovementExtension)livingEntity).sable$getInheritedVelocity());
      }

      SubLevel preTrackingSubLevel = this.sable$trackingSubLevel;
      Vec3 preDeltaMovement = this.getDeltaMovement();
      this.sable$collisionInfo = SubLevelEntityCollision.collide(entity, collisionMotion, velocity, ((LevelExtension)this.level).sable$getJOMLSink());
      this.sable$collisionInfo.preTrackingSubLevel = preTrackingSubLevel;
      this.sable$collisionInfo.preDeltaMovement = preDeltaMovement;
      if (this.sable$collisionInfo.trackingSubLevel != null) {
         if (this.sable$collisionInfo.verticalCollisionBelow) {
            this.sable$trackingSubLevel = this.sable$collisionInfo.trackingSubLevel;
         }
      } else if (!(entity instanceof ServerPlayer)) {
         this.sable$trackingSubLevel = null;
      }

      Vec3 beforeVanillaCollision = this.sable$collisionInfo.motion;
      Vec3 afterVanillaCollision = this.collide(beforeVanillaCollision);
      boolean xCollision = !Mth.equal(beforeVanillaCollision.x, afterVanillaCollision.x);
      boolean zCollision = !Mth.equal(beforeVanillaCollision.z, afterVanillaCollision.z);
      this.sable$collisionInfo.horizontalCollision |= xCollision || zCollision;
      if (beforeVanillaCollision.y != afterVanillaCollision.y) {
         this.sable$trackingSubLevel = null;
      }

      this.sable$collisionInfo.verticalCollision = this.sable$collisionInfo.verticalCollision | beforeVanillaCollision.y != afterVanillaCollision.y;
      this.sable$collisionInfo.verticalCollisionBelow = this.sable$collisionInfo.verticalCollisionBelow
         | (this.sable$collisionInfo.verticalCollision && collisionMotion.y < 0.0);
      if (this.horizontalCollision) {
         this.sable$collisionInfo.minorHorizontalCollision = this.isHorizontalCollisionMinor(afterVanillaCollision);
      }

      if (this.sable$trackingSubLevel != null && this.sable$trackingSubLevel.isRemoved()) {
         this.sable$trackingSubLevel = null;
      }

      return afterVanillaCollision;
   }

   // [L-5] 与 Create-Fly com.zurrtum.create.mixin.EntityMixin（及 client/mixin/EntityMixin）同时作用于 Entity#move，
   //       @WrapOperation 链顺序敏感；require=1 以便 Create-Fly 改签名时立即暴露而非静默退化。
   //       Create-Fly 升级时重点回归：子关卡内实体碰撞 / 坐骑移动 / 游泳推流。
   @Inject(require = 0, method = {"move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"},
      at = {@At("TAIL")}
   )
   public void sable$moveInject(MoverType moverType, Vec3 vec3, CallbackInfo ci) {
      if (this.sable$collisionInfo != null) {
         this.horizontalCollision = this.horizontalCollision | this.sable$collisionInfo.subLevelHorizontalCollision;
      }

      if (!(((Object)this) instanceof LivingEntity)
         && this.sable$collisionInfo != null
         && this.sable$collisionInfo.inheritedMotion != null
         && this.sable$collisionInfo.inheritedMotion.lengthSqr() > Math.pow(1.0E-6, 2.0)) {
         this.setPos(this.position.add(((EntityExtension)this).sable$vanillaCollide(this.sable$collisionInfo.inheritedMotion)));
      }
   }

   @Shadow
   public abstract void setPos(Vec3 var1);

   @Shadow
   @org.jetbrains.annotations.Nullable
   public abstract Entity getVehicle();

   @Shadow
   public abstract Vec3 getDeltaMovement();

   @Shadow
   public abstract AABB getBoundingBox();

   @Shadow
   public abstract void remove(RemovalReason var1);

   @Shadow
   public abstract EntityType<?> getType();

   @Shadow
   public abstract void kill(ServerLevel var1);

   @Inject(require = 0, method = {"tick"},
      at = {@At("TAIL")}
   )
   public void sable$tickInject(CallbackInfo ci) {
      ActiveSableCompanion helper = Sable.HELPER;
      Entity vehicle = this.getVehicle();
      SubLevel containingSubLevel = helper.getContaining((Entity)(Object)this);
      if (containingSubLevel != null) {
         this.sable$trackingSubLevel = null;
      } else if (vehicle != null) {
         SubLevel vehicleSubLevel = helper.getContaining(vehicle);
         if (vehicleSubLevel != null) {
            this.sable$trackingSubLevel = vehicleSubLevel;
         } else {
            this.sable$trackingSubLevel = Sable.HELPER.getTrackingSubLevel(vehicle);
         }
      }

      if (this.sable$trackingSubLevel != null && this.sable$trackingSubLevel.isRemoved()) {
         this.sable$trackingSubLevel = null;
      }

      if (containingSubLevel != null
         && !this.getBoundingBox().intersects(containingSubLevel.getPlot().getBoundingBox().toAABB().inflate(1.0))
         && ((Entity)(Object)this).is(SableTags.DESTROY_WHEN_LEAVING_PLOT)
         && this.level() instanceof ServerLevel serverLevel) {
         this.kill(serverLevel);
      }
   }

   @Override
   public BlockPos sable$getInBlockStatePos() {
      return this.sable$inBlockStatePos;
   }

   @Overwrite
   public BlockState getInBlockState() {
      Level level = this.level();
      if (this.inBlockState == null || this.sable$trackingSubLevel != null) {
         this.inBlockState = level.getBlockState(this.blockPosition);
         this.sable$inBlockStatePos = this.blockPosition;
         Iterable<SubLevel> intersecting = Sable.HELPER.getAllIntersecting(this.level, new BoundingBox3d(this.blockPosition));
         Iterator<SubLevel> iter = intersecting.iterator();

         while (this.inBlockState.isAir() && iter.hasNext()) {
            SubLevel subLevel = iter.next();
            BlockPos localBlockPos = BlockPos.containing(subLevel.logicalPose().transformPositionInverse(this.position.add(0.0, 0.001, 0.0)));
            this.inBlockState = level.getBlockState(localBlockPos);
            this.sable$inBlockStatePos = localBlockPos;
         }
      }

      return this.inBlockState;
   }

   @Override
   public SubLevel sable$getTrackingSubLevel() {
      return this.sable$trackingSubLevel;
   }

   @Override
   public UUID sable$getLastTrackingSubLevelID() {
      return this.sable$lastTrackingSubLevelId;
   }

   @Override
   public void sable$setTrackingSubLevel(SubLevel subLevel) {
      this.sable$trackingSubLevel = subLevel;
      if (subLevel != null) {
         this.sable$setLastTrackingSubLevelID(subLevel.getUniqueId());
      }
   }

   @Override
   public void sable$setLastTrackingSubLevelID(UUID uuid) {
      this.sable$lastTrackingSubLevelId = uuid;
   }

   @Override
   public SubLevelEntityCollision.CollisionInfo sable$getCollisionInfo() {
      return this.sable$collisionInfo;
   }

   @Override
   public void sable$setPosField(Vec3 newPosition) {
      this.position = newPosition;
   }
}
