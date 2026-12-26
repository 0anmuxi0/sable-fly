package dev.ryanhcode.sable.mixin.compatibility.create.entity_falls_on_block;

import com.zurrtum.create.content.contraptions.actors.seat.SeatBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Makes seats use the standing on position of entities instead of their block position for sitting them down, as the
 * on position of entities will be overwritten by Sable to be inside of the plot of a sub-level an entity is resting on
 *
 * <p>1.21.1 的注入点是 {@code SeatBlock#updateEntityAfterFallOn(BlockGetter, Entity)}。Minecraft 26.3
 * 将其改为 {@code Block.fallOn(Level, BlockState, BlockPos, Entity, double)}（方块位置作为参数传入），
 * Create 26.3 的 {@code SeatBlock.fallOn} 仅转发基类且内部不再调用 {@code Entity.blockPosition()}
 * （javap 核对：整个类仅剩 1 处 {@code blockPosition()} 调用）。
 *
 * <p>Create 26.3 的入座判断迁移到了 {@code SeatBlock#onEntityMovement(Level, Entity)}：
 * 该方法内部以 {@code Entity.blockPosition()}（偏移 0）反查实体所在方块来决定是否 {@code sitDown}。
 * {@code onEntityMovement} 由 Create 的 {@code EntityMixin} 每次实体移动时通过
 * {@code EntityControlBlock#onEntityMovement} 调用，注入点真实存活，
 * 因此把原 {@code @Redirect}（{@code blockPosition()} → {@code getOnPos()}）迁移到新宿主方法。
 */
@Mixin(value = {SeatBlock.class})
public class SeatBlockMixin {

    @Redirect(require = 0, method = {"onEntityMovement"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;blockPosition()Lnet/minecraft/core/BlockPos;"))
    private BlockPos sable$updateEntityAfterFallOn(final Entity instance) {
        return instance.getOnPos();
    }
}
