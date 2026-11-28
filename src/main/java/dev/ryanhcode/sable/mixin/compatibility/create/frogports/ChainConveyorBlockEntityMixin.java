package dev.ryanhcode.sable.mixin.compatibility.create.frogports;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.zurrtum.create.content.kinetics.chainConveyor.ChainConveyorBlockEntity;
import com.zurrtum.create.content.kinetics.chainConveyor.ChainConveyorPackage;
import com.zurrtum.create.content.logistics.packagePort.frogport.FrogportBlockEntity;
import com.zurrtum.create.foundation.blockEntity.SmartBlockEntity;
import com.zurrtum.create.infrastructure.config.AllConfigs;
import dev.ryanhcode.sable.Sable;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value={ChainConveyorBlockEntity.class})
public abstract class ChainConveyorBlockEntityMixin
extends SmartBlockEntity {
    public ChainConveyorBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @WrapOperation(require = 0, method={"exportToPort"}, at={@At(value="INVOKE", target="Lcom/zurrtum/create/content/logistics/packagePort/frogport/FrogportBlockEntity;isBackedUp()Z")})
    public boolean sable$testSublevelDistance(FrogportBlockEntity instance, Operation<Boolean> original, @Local(argsOnly=true) ChainConveyorPackage chainPackage) {
        Vec3 packagePos = chainPackage.worldPosition;
        if (packagePos == null) {
            return (Boolean)original.call(instance);
        }
        Vec3 frogPos = Vec3.atCenterOf((Vec3i)instance.getBlockPos());
        int maxRange = (Integer)AllConfigs.server().logistics.packagePortRange.get() + 2;
        return (Boolean)original.call(instance) != false || Sable.HELPER.distanceSquaredWithSubLevels(instance.getLevel(), (Position)packagePos, (Position)frogPos) > (double)(maxRange * maxRange);
    }

    @WrapOperation(require = 0, method={"tick"}, at={@At(value="INVOKE", target="Lcom/zurrtum/create/content/kinetics/chainConveyor/ChainConveyorBlockEntity;notifyPortToAnticipate(Lnet/minecraft/core/BlockPos;)V")})
    public void sable$testSublevelDistance1(ChainConveyorBlockEntity instance, BlockPos blockPos, Operation<Void> original, @Local(name={"portEntry"}) Map.Entry<BlockPos, ChainConveyorBlockEntity.ConnectedPort> entry, @Local ChainConveyorPackage chainPackage) {
        Vec3 packagePos = chainPackage.worldPosition;
        if (packagePos == null) {
            original.call(instance, blockPos);
            return;
        }
        Vec3 frogPos = Vec3.atCenterOf((Vec3i)this.worldPosition.offset((Vec3i)entry.getKey()));
        int maxRange = (Integer)AllConfigs.server().logistics.packagePortRange.get() + 2;
        if (Sable.HELPER.distanceSquaredWithSubLevels(this.getLevel(), (Position)packagePos, (Position)frogPos) < (double)(maxRange * maxRange)) {
            original.call(instance, blockPos);
        }
    }
}

