package dev.ryanhcode.sable.mixin.compatibility.create.behaviour_compatibility.harvester_block_entity;

import com.zurrtum.create.content.contraptions.actors.harvester.HarvesterBlockEntity;
import com.zurrtum.create.content.contraptions.behaviour.MovementContext;
import com.zurrtum.create.foundation.blockEntity.CachedRenderBBBlockEntity;
import dev.ryanhcode.sable.ActiveSableCompanion;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import dev.ryanhcode.sable.companion.math.JOMLConversion;
import dev.ryanhcode.sable.mixinhelper.compatibility.create.harvester.HarvesterLerpedSpeed;
import dev.ryanhcode.sable.mixinhelper.compatibility.create.harvester.HarvesterTicker;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import com.zurrtum.create.catnip.animation.LerpedFloat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value={HarvesterBlockEntity.class})
public abstract class HarvesterBlockEntityMixin
extends CachedRenderBBBlockEntity
implements HarvesterLerpedSpeed,
BlockEntitySubLevelActor {
    @Unique
    private final LerpedFloat sable$lerpedSpeed = LerpedFloat.angular();
    @Unique
    private BlockPos sable$previousPos = BlockPos.ZERO;

    public HarvesterBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void sable$clientTick() {
        double velocity = Sable.HELPER.getVelocity(this.getLevel(), JOMLConversion.atCenterOf((Vec3i)this.getBlockPos())).length();
        this.sable$lerpedSpeed.chase((double)this.sable$lerpedSpeed.getValue() + velocity * 5.0, 20.0, LerpedFloat.Chaser.LINEAR);
        this.sable$lerpedSpeed.tickChaser();
    }

    @Override
    public void sable$tick(ServerSubLevel subLevel) {
        ActiveSableCompanion helper = Sable.HELPER;
        Vec3 center = Vec3.atCenterOf((Vec3i)this.getBlockPos());
        BlockPos gatheredPos = helper.runIncludingSubLevels(this.level, (Position)center, false, helper.getContaining((BlockEntity)this), (sublevel, pos) -> {
            if (HarvesterTicker.blockEntityBehaviour.isValidCrop(this.level, pos, this.level.getBlockState(pos))) {
                return pos;
            }
            return null;
        });
        if (gatheredPos == null) {
            gatheredPos = BlockPos.containing((Position)helper.projectOutOfSubLevel(this.level, (Position)center));
        }
        if (!this.sable$previousPos.equals(gatheredPos)) {
            this.sable$previousPos = gatheredPos;
            HarvesterTicker.dummyMovementContext.update(this.level, this.getBlockPos(), this.getBlockState(), null);
            HarvesterTicker.blockEntityBehaviour.visitNewPosition((MovementContext)HarvesterTicker.dummyMovementContext, this.sable$previousPos);
        }
    }

    @Override
    public LerpedFloat sable$getLerpedFloat() {
        return this.sable$lerpedSpeed;
    }
}

