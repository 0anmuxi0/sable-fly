package dev.ryanhcode.sable.mixin.compatibility.create.render_fixes;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.util.SublevelRenderOffsetHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Position;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * mc26.3 移植：Create-Fly 26.3 中 {@code GhostBlockRenderer$TransparentGhostBlockRenderer.render}
 * 通过 {@code ms.last().translate(FFF)} 平移到目标方块（相比 1.21.1 的 PoseStack.translate(DDD)），
 * 这里把该平移投影到子关卡坐标系。
 */
@Mixin(targets = {"com.zurrtum.create.client.catnip.ghostblock.GhostBlockRenderer$TransparentGhostBlockRenderer"}, remap = false)
public abstract class GhostBlockValueBoxMixin {
    // 进入时外层已经 pushPose
    @Redirect(require = 0, method = {"render"}, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack$Pose;translate(FFF)Lorg/joml/Matrix4f;", remap = true))
    public Matrix4f sable$translate(PoseStack.Pose pose, float pX, float pY, float pZ) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
        Vec3 center = new Vec3(pX + camera.x, pY + camera.y, pZ + camera.z);
        ClientSubLevel subLevel = Sable.HELPER.getContainingClient((Position) center);
        Vec3 translation = SublevelRenderOffsetHelper.translation(center);
        Matrix4f out = pose.translate((float) (pX - translation.x), (float) (pY - translation.y), (float) (pZ - translation.z));
        if (subLevel != null) {
            // 与 SublevelRenderOffsetHelper.posePlotToProjected 相同的变换序列，直接作用于 Pose.matrix()
            Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
            Pose3dc renderPose = subLevel.renderPose();
            Vector3dc pos = renderPose.position();
            Vector3dc scale = renderPose.scale();
            out.translate((float) (pos.x() - cam.x), (float) (pos.y() - cam.y), (float) (pos.z() - cam.z));
            out.rotate(new Quaternionf(renderPose.orientation()));
            out.translate((float) cam.x, (float) cam.y, (float) cam.z);
            out.scale((float) scale.x(), (float) scale.y(), (float) scale.z());
        }
        return out;
    }
}
