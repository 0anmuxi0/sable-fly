package dev.ryanhcode.sable.mixin.compatibility.create.schematics;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.zurrtum.create.client.content.schematics.client.tools.DeployTool;
import com.zurrtum.create.client.content.schematics.client.tools.SchematicToolBase;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.mixinhelper.compatibility.create.renderers.AABBOutlineRenderingOptions;
import dev.ryanhcode.sable.mixinhelpers.compatibility.create.SubLevelOutlinePose;
import org.joml.Matrix4f;
import net.minecraft.core.Vec3i;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value={DeployTool.class})
public abstract class DeployToolMixin
extends SchematicToolBase {
    @WrapOperation(require = 0, method = "renderTool", at = @At(value = "INVOKE",
        target = "Lcom/mojang/blaze3d/vertex/PoseStack$Pose;translate(FFF)Lorg/joml/Matrix4f;"))
    private Matrix4f sable$manualTransformBB(PoseStack.Pose target, float x, float y, float z, Operation<Matrix4f> original,
            @Local(argsOnly = true) PoseStack stack, @Local(argsOnly = true) Vec3 camera,
            @Local(ordinal = 0) double px, @Local(ordinal = 1) double py, @Local(ordinal = 2) double pz,
            @Local(ordinal = 0) int centerX, @Local(ordinal = 1) int centerZ) {
        var plot = Sable.HELPER.getContainingClient((Vec3i)this.selectedPos);
        ((AABBOutlineRenderingOptions)this.schematicHandler.getOutline()).sable$shouldTransform(plot == null);
        if (plot == null) return original.call(target, x, y, z);
        var pose = plot.renderPose();
        Vec3 local = SubLevelOutlinePose.plotCamera(pose, camera);
        SubLevelOutlinePose.apply(pose, stack);
        return original.call(target, (float)(px - centerX - local.x), (float)(py - local.y), (float)(pz - centerZ - local.z));
    }
}
