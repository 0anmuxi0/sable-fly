package dev.ryanhcode.sable.mixin.plot.lighting;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinterface.plot.SubLevelContainerHolder;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BlockAndLightGetter.class)
public interface BlockAndLightGetterMixin {
    @Shadow
    LevelLightEngine getLightEngine();

    @Overwrite
    default int getBrightness(LightLayer layer, BlockPos pos) {
        return sable$getLightEngine(pos).getLayerListener(layer).getLightValue(pos);
    }

    @Overwrite
    default int getRawBrightness(BlockPos pos, int darkness) {
        return sable$getLightEngine(pos).getRawBrightness(pos, darkness);
    }

    @Unique
    default LevelLightEngine sable$getLightEngine(BlockPos pos) {
        if (this instanceof SubLevelContainerHolder holder) {
            SubLevelContainer container = holder.sable$getPlotContainer();
            if (container != null && container.getLevel() instanceof ServerLevel) {
                LevelPlot plot = container.getPlot(new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4));
                if (plot != null) {
                    return plot.getLightEngine();
                }
            }
        }
        return this.getLightEngine();
    }
}
