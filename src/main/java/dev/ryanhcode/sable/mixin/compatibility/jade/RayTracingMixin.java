package dev.ryanhcode.sable.mixin.compatibility.jade;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import java.util.Optional;

@Pseudo
@Mixin(targets = {"snownee.jade.overlay.RayTracing"})
public class RayTracingMixin {
    @WrapOperation(require = 0, method = {"getEntityHitResult"}, at = {@At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;clip(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Ljava/util/Optional;")})
    private static Optional<Vec3> sable$clip(AABB aabb, Vec3 start, Vec3 end, Operation<Optional<Vec3>> original, Level worldIn) {
        ClientSubLevel subLevel = (ClientSubLevel)Sable.HELPER.getContaining(worldIn, aabb.getCenter());
        if (subLevel != null) {
            Pose3dc renderPose = subLevel.renderPose();
            Vector3d s = renderPose.transformPositionInverse(new Vector3d(start.x, start.y, start.z));
            Vector3d e = renderPose.transformPositionInverse(new Vector3d(end.x, end.y, end.z));
            return aabb.clip(new Vec3(s.x, s.y, s.z), new Vec3(e.x, e.y, e.z));
        }
        return original.call(aabb, start, end);
    }
}
