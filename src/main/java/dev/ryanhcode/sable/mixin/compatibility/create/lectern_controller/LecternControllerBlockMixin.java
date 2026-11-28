package dev.ryanhcode.sable.mixin.compatibility.create.lectern_controller;

import com.zurrtum.create.content.redstone.link.controller.LecternControllerBlock;
import com.zurrtum.create.content.redstone.link.controller.LecternControllerBlockEntity;
import dev.ryanhcode.sable.api.block.BlockSubLevelAssemblyListener;
import dev.ryanhcode.sable.mixinterface.compatibility.create.LecternControllerBlockEntityExtension;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value={LecternControllerBlock.class})
public class LecternControllerBlockMixin
implements BlockSubLevelAssemblyListener {
    @Override
    public void afterMove(ServerLevel originLevel, ServerLevel resultingLevel, BlockState newState, BlockPos oldPos, BlockPos newPos) {
        BlockEntity blockEntity = originLevel.getBlockEntity(oldPos);
        if (blockEntity instanceof LecternControllerBlockEntity) {
            LecternControllerBlockEntity be = (LecternControllerBlockEntity)blockEntity;
            ((LecternControllerBlockEntityExtension)be).sable$setNoDrop();
        }
    }
}

