package dev.ryanhcode.sable.sublevel.render;

import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;

public class SubLevelMovingBlockRenderState extends MovingBlockRenderState {
   private final ClientSubLevel subLevel;

   public SubLevelMovingBlockRenderState(ClientSubLevel subLevel) {
      this.subLevel = subLevel;
   }

   @Override
   public BlockState getBlockState(BlockPos pos) {
      return this.subLevel.getLevel().getBlockState(pos);
   }

   @Override
   public int getBrightness(LightLayer layer, BlockPos pos) {
      int brightness = super.getBrightness(layer, pos);
      // The plot light engine cannot see roofs in world space. Scale only its sky channel.
      return layer == LightLayer.SKY ? this.subLevel.scaleSkyLight(brightness) : brightness;
   }
}
