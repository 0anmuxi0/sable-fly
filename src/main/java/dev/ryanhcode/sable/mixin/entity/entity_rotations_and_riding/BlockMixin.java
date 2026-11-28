package dev.ryanhcode.sable.mixin.entity.entity_rotations_and_riding;

import dev.ryanhcode.sable.api.entity.EntitySubLevelUtil;
import dev.ryanhcode.sable.api.math.OrientedBoundingBox3d;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 旋转子层上的实体落地时,原版把竖直方向速度按<b>世界 Y 轴</b>处理(反弹/清零都作用在 Y 分量),
 * 在旋转的子层里会导致落地后的速度不沿子层局部"上方"而被校正。
 * <p>1.21.1 / 26.1.2 的 {@code BlockMixin} 拦截 {@code Block.updateEntityMovementAfterFallOn} 内的
 * {@code Vec3.multiply(DDD)} 调用。MC 26.2 删除了该方法,落地反弹/清零整体迁入
 * {@code Entity.restituteMovementAfterCollisions(BlockState, boolean, boolean, Vec3)},
 * 改为 {@code Vec3.with(Direction.Axis, double)} 逐轴处理,不再有 {@code multiply(1,0,1)} 调用点。
 * 因此 26.2 改为在该方法 {@code RETURN} 后,若实体处于子层内且发生了自下而上的竖直碰撞,
 * 把速度沿子层局部 up 方向的分量去掉(等价于原版沿世界 Y 的清零,只是轴换成了局部 up)。
 */
@Mixin({Entity.class})
public abstract class BlockMixin {

   @Inject(
      method = {"restituteMovementAfterCollisions(Lnet/minecraft/world/level/block/state/BlockState;ZZLnet/minecraft/world/phys/Vec3;)V"},
      at = {@At("RETURN")}
   )
   private void sable$rotateWithEntity(BlockState effectState, boolean xCollision, boolean zCollision, Vec3 movement, CallbackInfo ci) {
      Entity entity = (Entity)(Object)this;
      if (!entity.verticalCollisionBelow) {
         return;
      }

      Quaterniondc orientation = EntitySubLevelUtil.getCustomEntityOrientation(entity, 1.0F);
      if (orientation == null) {
         return;
      }

      Vec3 velocity = entity.getDeltaMovement();
      // 原版只在 restitution == 0(无弹性的方块)时把世界 Y 分量置零;发生反弹时 y != 0,保持原版行为。
      if (velocity.y != 0.0) {
         return;
      }

      Vector3d up = orientation.transform(OrientedBoundingBox3d.UP, new Vector3d());
      double dot = up.dot(velocity.x, velocity.y, velocity.z);
      if (dot == 0.0) {
         return;
      }

      // 把沿局部 up 的分量置零(等价于原版沿世界 Y 的清零),保留其余分量。
      entity.setDeltaMovement(velocity.subtract(up.x * dot, up.y * dot, up.z * dot));
   }
}
