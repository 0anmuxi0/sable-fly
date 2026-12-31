package dev.ryanhcode.sable.mixin.compatibility.create.contraptions;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import com.zurrtum.create.content.contraptions.ContraptionCollider;
import com.zurrtum.create.foundation.collision.Matrix3d;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.compatibility.create.ContraptionTransforms;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// Create Fly duplicates the collision loop on the client. Use exactly the same world-space
// inputs for both loops, without linking the client class on a dedicated server.
@Pseudo
@Mixin(value = ContraptionCollider.class, remap = false,
        targets = "com.zurrtum.create.client.content.contraptions.ContraptionColliderClient")
public abstract class ContraptionColliderMixin {
    @Redirect(method = "collideEntities", at = @At(value = "INVOKE",
            target = "Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    private static AABB sable$worldBounds(AbstractContraptionEntity entity, @Share("parent") LocalRef<SubLevel> parent) {
        SubLevel level = Sable.HELPER.getContaining(entity);
        parent.set(level);
        AABB box = entity.getBoundingBox();
        return level == null ? box : ContraptionTransforms.worldBounds(box, level.logicalPose());
    }

    @ModifyExpressionValue(method = "collideEntities", at = {
            @At(value = "INVOKE", target = "Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;position()Lnet/minecraft/world/phys/Vec3;"),
            @At(value = "INVOKE", target = "Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;getPrevPositionVec()Lnet/minecraft/world/phys/Vec3;")
    }, require = 2)
    private static Vec3 sable$worldPosition(Vec3 pos, @Share("parent") LocalRef<SubLevel> parent) {
        return parent.get() == null ? pos : parent.get().logicalPose().transformPosition(pos);
    }

    @ModifyExpressionValue(method = "collideEntities", at = @At(value = "INVOKE",
            target = "Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;getAnchorVec()Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 sable$worldAnchor(Vec3 anchor, @Share("parent") LocalRef<SubLevel> parent) {
        return parent.get() == null ? anchor : ContraptionTransforms.worldAnchor(anchor, parent.get().logicalPose());
    }

    @ModifyExpressionValue(method = "collideEntities", at = @At(value = "INVOKE",
            target = "Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity$ContraptionRotationState;asMatrix()Lcom/zurrtum/create/foundation/collision/Matrix3d;"))
    private static Matrix3d sable$worldRotation(Matrix3d matrix, @Share("parent") LocalRef<SubLevel> parent) {
        return parent.get() == null ? matrix : ContraptionTransforms.collisionMatrix(matrix, parent.get().logicalPose());
    }

    @Redirect(method = "collideEntities", at = @At(value = "INVOKE",
            target = "Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;toLocalVector(Lnet/minecraft/world/phys/Vec3;F)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 sable$localPoint(AbstractContraptionEntity entity, Vec3 point, float partialTick,
                                         @Share("parent") LocalRef<SubLevel> parent) {
        Vec3 local = parent.get() == null ? point : parent.get().logicalPose().transformPositionInverse(point);
        return entity.toLocalVector(local, partialTick);
    }

    @Redirect(method = "collideEntities", at = @At(value = "INVOKE",
            target = "Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;getContactPointMotion(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 sable$worldMotion(AbstractContraptionEntity entity, Vec3 point, @Share("parent") LocalRef<SubLevel> parent) {
        return parent.get() == null ? entity.getContactPointMotion(point) : ContraptionTransforms.contactMotion(entity, point, parent.get());
    }
}
