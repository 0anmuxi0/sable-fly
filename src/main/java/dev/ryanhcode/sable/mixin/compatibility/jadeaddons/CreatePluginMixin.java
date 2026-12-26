package dev.ryanhcode.sable.mixin.compatibility.jadeaddons;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"snownee.jade.addon.create.CreatePlugin"})
public class CreatePluginMixin {
    @WrapOperation(require = 0, method = {"lambda$registerClient$1"}, at = {@At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getEyePosition(F)Lnet/minecraft/world/phys/Vec3;")})
    private static Vec3 sable$getEyePosition(Entity instance, float f, Operation<Vec3> original, Entity e) {
        ClientSubLevel subLevel = (ClientSubLevel)Sable.HELPER.getContaining(e);
        if (subLevel != null) {
            Vector3d src = new Vector3d(original.call(instance, f).x, original.call(instance, f).y, original.call(instance, f).z);
            Vector3d p = subLevel.renderPose().transformPositionInverse(src, new Vector3d());
            return new Vec3(p.x, p.y, p.z);
        }
        return original.call(instance, f);
    }

    @WrapOperation(require = 0, method = {"lambda$registerClient$1"}, at = {@At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewVector(F)Lnet/minecraft/world/phys/Vec3;")})
    private static Vec3 sable$getViewVector(Entity instance, float f, Operation<Vec3> original, Entity e) {
        ClientSubLevel subLevel = (ClientSubLevel)Sable.HELPER.getContaining(e);
        if (subLevel != null) {
            Vector3d src = new Vector3d(original.call(instance, f).x, original.call(instance, f).y, original.call(instance, f).z);
            Vector3d d = subLevel.renderPose().transformNormal(src, new Vector3d());
            return new Vec3(d.x, d.y, d.z);
        }
        return original.call(instance, f);
    }
}
