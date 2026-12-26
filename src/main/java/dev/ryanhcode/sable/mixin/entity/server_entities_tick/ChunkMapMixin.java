package dev.ryanhcode.sable.mixin.entity.server_entities_tick;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import net.minecraft.server.level.ChunkMap.DistanceManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public class ChunkMapMixin {
   @Shadow
   @Final
   private Entity entity;

   @WrapOperation(method = "sendChanges()V",
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/server/level/ChunkMap$DistanceManager;inEntityTickingRange(J)Z"
      )}
   )
   private boolean sable$wrapEntityTickingRange(DistanceManager instance, long packedPos, Operation<Boolean> original) {
      SubLevelContainer container = SubLevelContainer.getContainer(this.entity.level());
      return (container != null && container.getChunkHolder(ChunkPos.unpack(packedPos)) != null)
         || original.call(instance, packedPos);
   }
}
