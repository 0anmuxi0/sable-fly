package dev.ryanhcode.sable.compatibility;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;

public final class LightEngineCompat {
   private LightEngineCompat() {
   }

   public static boolean usesScalableLux() {
      return false;
   }

   public static boolean hasBlockLight(LevelLightEngine engine) {
      return engine.blockEngine != null;
   }

   public static boolean hasSkyLight(LevelLightEngine engine) {
      return engine.skyEngine != null;
   }

   /**
    * ScalableLux-specific lighting is not available in this port. Callers use
    * the vanilla lighting path whenever {@link #usesScalableLux()} is false.
    */
   public static void lightChunk(LevelLightEngine engine, LevelChunk chunk) {
      // No-op: vanilla lighting is initialized by ServerLevelPlot.
   }

   /**
    * ScalableLux-specific cleanup is not available in this port. Callers use
    * the vanilla cleanup path whenever {@link #usesScalableLux()} is false.
    */
   public static void removeChunk(LevelLightEngine engine, ChunkPos pos) {
      // No-op: vanilla lighting cleanup is performed by ServerLevelPlot.
   }
}
