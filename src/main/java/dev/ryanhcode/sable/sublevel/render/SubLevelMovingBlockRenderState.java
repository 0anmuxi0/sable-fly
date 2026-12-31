package dev.ryanhcode.sable.sublevel.render;

import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class SubLevelMovingBlockRenderState extends MovingBlockRenderState {
   @Nullable
   private ClientSubLevel subLevel;

   public void sable$setSubLevel(ClientSubLevel subLevel) {
      this.subLevel = subLevel;
   }

   @Override
   public BlockState getBlockState(BlockPos pos) {
      return this.subLevel == null ? super.getBlockState(pos) : this.subLevel.getLevel().getBlockState(pos);
   }

   @Override
   public int getBrightness(LightLayer layer, BlockPos pos) {
      int brightness = super.getBrightness(layer, pos);
      return layer == LightLayer.SKY && this.subLevel != null ? this.subLevel.scaleSkyLight(brightness) : brightness;
   }
}
