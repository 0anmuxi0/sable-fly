package dev.ryanhcode.sable.mixin.compatibility.create.ejector;

import com.llamalad7.mixinextras.sugar.Local;
import com.zurrtum.create.content.logistics.depot.EjectorBlock;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.JOMLConversion;
import net.minecraft.core.Position;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 让实体被<b>子关卡内</b>的弹射器弹出时，落点/弹射计算使用跨越子关卡的距离与位置投影。
 *
 * <p>1.21.1 的注入点是 {@code EjectorBlock#updateEntityAfterFallOn(BlockGetter, Entity)} 内的
 * {@code Vec3.distanceTo} / {@code Vec3.add} 调用。Minecraft 26.3 将
 * {@code updateEntityAfterFallOn} 改为 {@code Block.fallOn(Level, BlockState, BlockPos, Entity, double)}
 * （方块位置作为参数传入），且 Create 26.3 的 {@code EjectorBlock} 不再覆盖它
 * （javap 核对：无 {@code fallOn} 覆写体中的 {@code distanceTo}/{@code add}）。
 *
 * <p>Create 26.3 的弹射落点判断迁移到了 {@code EjectorBlock#onEntityMovement(Level, Entity)}：
 * 该方法内部仍以 {@code Vec3.distanceTo(Vec3)}（偏移 135）计算实体到弹射中心距离，
 * 并以 {@code Vec3.add(Vec3)}（偏移 153）计算弹射位置后调用 {@code Entity.setPos(DDD)}。
 * 因此把原 1.21.1 的两条 {@code @Redirect} 原样迁移到新宿主方法上：
 * <ul>
 *   <li>{@code distanceTo} → {@link Sable#HELPER}{@code .distanceSquaredWithSubLevels}，让跨越子关卡的距离参与判定；</li>
 *   <li>{@code setPos} → {@link Sable#HELPER}{@code .projectOutOfSubLevel}，把弹射落点投影回真实世界坐标。</li>
 * </ul>
 */
@Mixin(value = {EjectorBlock.class})
public class EjectorBlockMixin {

    @Redirect(require = 0, method = {"onEntityMovement"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;distanceTo(Lnet/minecraft/world/phys/Vec3;)D"))
    public double distanceTo(final Vec3 instance, final Vec3 vec, @Local(argsOnly = true) final Entity entity) {
        return Math.sqrt(Sable.HELPER.distanceSquaredWithSubLevels(entity.level(), (Position)instance, (Position)vec));
    }

    @Redirect(require = 0, method = {"onEntityMovement"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;add(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    public Vec3 setPos(final Vec3 instance, final Vec3 vec, @Local(argsOnly = true) final Entity entity) {
        final Vector3d projected = Sable.HELPER.projectOutOfSubLevel(entity.level(), JOMLConversion.toJOML((Position)instance)).add(vec.x, vec.y, vec.z);
        return JOMLConversion.toMojang((Vector3dc)projected);
    }
}
