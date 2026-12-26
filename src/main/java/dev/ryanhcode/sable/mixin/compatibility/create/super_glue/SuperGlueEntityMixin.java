package dev.ryanhcode.sable.mixin.compatibility.create.super_glue;

import com.google.common.collect.Lists;
import com.zurrtum.create.content.contraptions.glue.SuperGlueEntity;
import dev.ryanhcode.sable.util.SubLevelInclusiveLevelEntityGetter;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * {@code SuperGlueEntity.collectCropped} gathers nearby glue via {@code LevelAccessor.getEntitiesOfClass}
 * (verified with javap on Create-Fly 26.1.2: the INVOKEINTERFACE owner is {@code LevelAccessor}, not
 * {@code Level}). Route it through the sub-level inclusive getter so glue inside sub-level plots is
 * also collected. MC 26.1.2 keeps {@code Continuation} as a nested type of {@link AbortableIterationConsumer}.
 */
@Mixin(value = {SuperGlueEntity.class}, remap = false)
public class SuperGlueEntityMixin {
   @Redirect(
      require = 0,
      method = {"collectCropped"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/LevelAccessor;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;",
         remap = true
      )
   )
   private static <T extends Entity> List<T> sable$collectGlueEntities(net.minecraft.world.level.LevelAccessor instance, Class<T> entityClass, AABB aabb) {
      if (instance instanceof net.minecraft.world.level.Level level) {
         LevelEntityGetter<Entity> levelEntityGetter = ((LevelAccessor)(Object)level).invokeGetEntities();
         if (levelEntityGetter instanceof SubLevelInclusiveLevelEntityGetter<Entity> subLevelGetter) {
            List<T> list = new ArrayList<>();
            subLevelGetter.getIgnoringSubLevels(EntityTypeTest.forClass(entityClass), aabb, (T entity) -> {
               list.add(entity);
               return AbortableIterationConsumer.Continuation.CONTINUE;
            });
            return list;
         }
      }
      return instance.getEntitiesOfClass(entityClass, aabb);
   }
}
