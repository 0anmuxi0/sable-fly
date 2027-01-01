package dev.ryanhcode.sable.mixin.compatibility.create;

import com.zurrtum.create.client.content.contraptions.ContraptionColliderClient;
import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = ContraptionColliderClient.class, remap = false)
public abstract class ContraptionColliderClientMixin {
    @Redirect(method = {"collideEntities", "saveClientPlayerFromClipping", "saveRemotePlayerFromClipping", "savePlayerFromClipping"},
            at = @At(value = "INVOKE", target = "Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;getY()D"))
    private static double sable$worldHeight(AbstractContraptionEntity entity) {
        SubLevel parent = Sable.HELPER.getContaining(entity);
        return parent == null ? entity.getY() : parent.logicalPose().transformPosition(entity.position()).y;
    }

    @Redirect(method = "savePlayerFromClipping", at = @At(value = "INVOKE",
            target = "Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;toGlobalVector(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 sable$worldHit(AbstractContraptionEntity entity, Vec3 point, float partialTick) {
        SubLevel parent = Sable.HELPER.getContaining(entity);
        Vec3 hit = entity.toGlobalVector(point, partialTick);
        return parent == null ? hit : parent.logicalPose().transformPosition(hit);
    }
}
