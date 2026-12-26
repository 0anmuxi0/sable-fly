package dev.ryanhcode.sable.mixin.entity.entity_swimming;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.ryanhcode.sable.mixinhelpers.entity.entity_swimming.SubLevelFluidHelper;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({EntityFluidInteraction.class})
public class EntityFluidInteractionMixin {
   @Unique
   private final Map<Holder<Fluid>, SubLevelFluidHelper.Found> sable$subLevelFluids = new HashMap<>();
   @Unique
   private final Map<TagKey<Fluid>, SubLevelFluidHelper.Found> sable$subLevelCurrents = new HashMap<>();

   @Inject(require = 1, method = {"update(Lnet/minecraft/world/entity/Entity;Z)Z"},
      at = {@At("HEAD")}
   )
   private void sable$gatherSubLevelFluids(Entity entity, boolean ignoreCurrent, CallbackInfoReturnable<Boolean> cir) {
      SubLevelFluidHelper.gather(entity, ignoreCurrent, this.sable$subLevelFluids, this.sable$subLevelCurrents);
   }

   @ModifyReturnValue(
      method = {"update(Lnet/minecraft/world/entity/Entity;Z)Z"},
      at = {@At("RETURN")}
   )
   private boolean sable$subLevelFluidFound(boolean original) {
      return original || !this.sable$subLevelFluids.isEmpty();
   }

   @ModifyReturnValue(
      method = {"getFluidHeight(Lnet/minecraft/tags/TagKey;)D"},
      at = {@At("RETURN")}
   )
   private double sable$subLevelFluidHeight(double original, TagKey<Fluid> fluid) {
      return Math.max(original, this.sable$heightForTag(fluid));
   }

   @Unique
   private double sable$heightForTag(TagKey<Fluid> fluid) {
      double height = 0.0;

      for (Entry<Holder<Fluid>, SubLevelFluidHelper.Found> entry : this.sable$subLevelFluids.entrySet()) {
         if (entry.getKey().is(fluid)) {
            height = Math.max(height, entry.getValue().height);
         }
      }

      return height;
   }

   @ModifyReturnValue(method = "isInFluid()Z", at = @At("RETURN"), require = 1)
   private boolean sable$inAnySubLevelFluid(boolean original) {
      if (!original) {
         for (SubLevelFluidHelper.Found found : this.sable$subLevelFluids.values()) {
            if (found.height > 0.0) {
               return true;
            }
         }
      }
      return original;
   }

   @ModifyReturnValue(method = "isInFluid(Lnet/minecraft/tags/TagKey;)Z", at = @At("RETURN"), require = 1)
   private boolean sable$inTaggedSubLevelFluid(boolean original, TagKey<Fluid> fluid) {
      return original || this.sable$heightForTag(fluid) > 0.0;
   }

   @ModifyReturnValue(method = "isInFluid(Lnet/minecraft/resources/ResourceKey;)Z", at = @At("RETURN"), require = 1)
   private boolean sable$inSubLevelFluid(boolean original, ResourceKey<Fluid> fluid) {
      if (!original) {
         for (Entry<Holder<Fluid>, SubLevelFluidHelper.Found> entry : this.sable$subLevelFluids.entrySet()) {
            if (entry.getKey().is(fluid) && entry.getValue().height > 0.0) {
               return true;
            }
         }
      }
      return original;
   }

   @ModifyReturnValue(method = "isEyeInFluid(Lnet/minecraft/tags/TagKey;)Z", at = @At("RETURN"), require = 1)
   private boolean sable$subLevelEyeInTaggedFluid(boolean original, TagKey<Fluid> fluid) {
      if (!original) {
         for (Entry<Holder<Fluid>, SubLevelFluidHelper.Found> entry : this.sable$subLevelFluids.entrySet()) {
            if (entry.getKey().is(fluid) && entry.getValue().eyesInside) {
               return true;
            }
         }
      }
      return original;
   }

   @ModifyReturnValue(method = "isEyeInFluid(Lnet/minecraft/resources/ResourceKey;)Z", at = @At("RETURN"), require = 1)
   private boolean sable$subLevelEyeInFluid(boolean original, ResourceKey<Fluid> fluid) {
      if (!original) {
         for (Entry<Holder<Fluid>, SubLevelFluidHelper.Found> entry : this.sable$subLevelFluids.entrySet()) {
            if (entry.getKey().is(fluid) && entry.getValue().eyesInside) {
               return true;
            }
         }
      }
      return original;
   }

   // Vanilla returns early if the entity is only touching fluid inside a sub-level.
   @ModifyExpressionValue(
      method = "applyCurrentsTo(Lnet/minecraft/world/entity/Entity;)V",
      at = @At(value = "INVOKE", target = "Ljava/util/List;isEmpty()Z"),
      require = 1
   )
   private boolean sable$noCurrents(boolean empty) {
      return empty && this.sable$subLevelCurrents.isEmpty();
   }

   // Seed the vanilla sum so its minimum-speed adjustment runs once on the combined impulse.
   @ModifyExpressionValue(
      method = "applyCurrentsTo(Lnet/minecraft/world/entity/Entity;)V",
      at = @At(value = "FIELD", target = "Lnet/minecraft/world/phys/Vec3;ZERO:Lnet/minecraft/world/phys/Vec3;"),
      require = 1
   )
   private Vec3 sable$addSubLevelCurrents(Vec3 impulse, Entity entity) {
      for (Entry<TagKey<Fluid>, SubLevelFluidHelper.Found> entry : this.sable$subLevelCurrents.entrySet()) {
         SubLevelFluidHelper.Found found = entry.getValue();
         if (found.currentBlocks == 0 || found.current.lengthSqr() < 1.0E-5F) {
            continue;
         }
         for (Holder<Fluid> holder : this.sable$subLevelFluids.keySet()) {
            if (holder.is(entry.getKey())) {
               Vec3 flow = entity instanceof Player ? found.current.scale(1.0 / found.currentBlocks) : found.current.normalize();
               impulse = impulse.add(flow.scale(holder.value().getFlowScale(entity.level())));
               break;
            }
         }
      }
      return impulse;
   }
}
