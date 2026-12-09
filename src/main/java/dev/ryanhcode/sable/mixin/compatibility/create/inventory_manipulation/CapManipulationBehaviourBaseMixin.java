package dev.ryanhcode.sable.mixin.compatibility.create.inventory_manipulation;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zurrtum.create.catnip.math.BlockFace;
import com.zurrtum.create.foundation.blockEntity.behaviour.inventory.CapManipulationBehaviourBase;
import dev.ryanhcode.sable.ActiveSableCompanion;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.google.common.base.Predicate;

/**
 * mc26.3 移植：Create-Fly 26.3 已改用 Create 自己的 FluidInventory 体系，
 * {@code findNewCapability} 通过 {@code world.getBlockEntity(pos)} 取目标方块实体，
 * 再调用 {@code getCapability(world, pos, blockEntity, side)}。
 * 这里让目标查找跨子关卡进行，并把实际命中的坐标传入 getCapability。
 * 注意：{@code filter} 字段在 26.3 的 Create-Fly 中为 {@code com.google.common.base.Predicate}，
 * 类型写错会导致 mixin 应用期字段类型不匹配（运行期崩溃）。
 */
@Mixin(value = {CapManipulationBehaviourBase.class})
public abstract class CapManipulationBehaviourBaseMixin {
    @Shadow
    protected Predicate<BlockEntity> filter;

    @Shadow
    protected boolean bypassSided;

    @Unique
    private BlockPos sable$caughtPos;

    @WrapOperation(require = 0, method = {"findNewCapability"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"))
    public BlockEntity sable$findNewCapOnSubLevel(Level level, BlockPos blockPos, Operation<BlockEntity> original) {
        ActiveSableCompanion helper = Sable.HELPER;
        this.sable$caughtPos = null;
        BlockEntity found = helper.runIncludingSubLevels(level, Vec3.atCenterOf(blockPos), true, helper.getContaining(level, blockPos), (subLevel, internalPos) -> {
            BlockEntity caughtBE = original.call(level, internalPos);
            // 26.3 的 Create-Fly 用的是 Guava Predicate（javap 确认），调用 apply 而非 test
            if (caughtBE != null && filter.apply(caughtBE)) {
                this.sable$caughtPos = internalPos;
                return caughtBE;
            }
            return null;
        });
        if (found == null) {
            return original.call(level, blockPos);
        }
        return found;
    }

    @WrapOperation(require = 0, method = {"findNewCapability"},
        at = @At(value = "INVOKE", target = "Lcom/zurrtum/create/foundation/blockEntity/behaviour/inventory/CapManipulationBehaviourBase;getCapability(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/core/Direction;)Ljava/lang/Object;"))
    public Object sable$redirectPos(CapManipulationBehaviourBase<?, ?> instance, Level world, BlockPos pos, BlockEntity blockEntity, Direction side, Operation<Object> original, @com.llamalad7.mixinextras.sugar.Local BlockFace targetBlockFace) {
        BlockPos effectivePos = this.sable$caughtPos != null ? this.sable$caughtPos : pos;
        return original.call(instance, world, effectivePos, blockEntity, this.bypassSided ? null : targetBlockFace.getFace());
    }
}
