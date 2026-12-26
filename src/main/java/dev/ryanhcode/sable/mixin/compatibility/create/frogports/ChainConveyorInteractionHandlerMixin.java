package dev.ryanhcode.sable.mixin.compatibility.create.frogports;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zurrtum.create.client.content.kinetics.chainConveyor.ChainConveyorInteractionHandler;
import com.zurrtum.create.client.content.kinetics.chainConveyor.ChainConveyorShape;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.mixin.compatibility.create.frogports.ChainConveyorShapeAccessor;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value={ChainConveyorInteractionHandler.class})
public class ChainConveyorInteractionHandlerMixin {
    @Shadow
    public static BlockPos selectedLift;
    @Shadow
    public static ChainConveyorShape selectedShape;

    @Redirect(require = 0, method={"clientTick"}, at=@At(value="INVOKE", target="Lnet/minecraft/world/phys/Vec3;distanceToSqr(Lnet/minecraft/world/phys/Vec3;)D"))
    private static double sable$addParticleInternal(Vec3 instance, Vec3 vec3) {
        return Sable.HELPER.distanceSquaredWithSubLevels((Level)Minecraft.getInstance().level, (Position)instance, (Position)vec3);
    }

    @Redirect(require = 0, method={"clientTick"}, at=@At(value="INVOKE", target="Lnet/minecraft/world/phys/Vec3;subtract(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", ordinal=0))
    private static Vec3 sable$fromSubLiftVec(Vec3 from, Vec3 liftVec, @Local(ordinal=0) ChainConveyorShape shape) {
        ClientSubLevel subLevel = Sable.HELPER.getContainingClient((Position)liftVec);
        if (subLevel != null) {
            return subLevel.logicalPose().transformPositionInverse(from).subtract(liftVec);
        }
        return from.subtract(liftVec);
    }

    @Redirect(require = 0, method={"clientTick"}, at=@At(value="INVOKE", target="Lnet/minecraft/world/phys/Vec3;subtract(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", ordinal=1))
    private static Vec3 sable$toSubLiftVec(Vec3 to, Vec3 liftVec, @Local(ordinal=0) ChainConveyorShape shape) {
        ClientSubLevel subLevel = Sable.HELPER.getContainingClient((Position)liftVec);
        if (subLevel != null) {
            return subLevel.logicalPose().transformPositionInverse(to).subtract(liftVec);
        }
        return to.subtract(liftVec);
    }

    /**
     * 26.1.2 的目标签名为
     * {@code drawCustomBlockSelection(PoseStack, MultiBufferSource, Vec3)}，靠
     * {@code buffer.getBuffer(RenderTypes.lines())} 拿到顶点缓冲后调用
     * {@code ChainConveyorShape.drawOutline(BlockPos, PoseStack, VertexConsumer)}；
     * 26.3 的 {@code SubmitNodeCollector} / {@code submitOutline} 在这里并不存在。
     * 这里保留原有的子关卡坐标与朝向修正，只把渲染入口换成 26.1.2 的 legacy 管线。
     */
    @Overwrite
    public static void drawCustomBlockSelection(PoseStack ms, MultiBufferSource buffer, Vec3 camera) {
        if (selectedLift == null || selectedShape == null) {
            return;
        }
        VertexConsumer consumer = buffer.getBuffer(RenderTypes.lines());
        ms.pushPose();
        Vec3 pos = Vec3.atLowerCornerOf(selectedLift);
        ClientSubLevel subLevel = Sable.HELPER.getContainingClient((Position)pos);
        if (subLevel != null) {
            Pose3dc renderPose = subLevel.renderPose();
            pos = renderPose.transformPosition(pos);
            ms.translate(pos.x() - camera.x, pos.y() - camera.y, pos.z() - camera.z);
            ms.mulPose(new Quaternionf(renderPose.orientation()));
        } else {
            ms.translate(pos.x() - camera.x, pos.y() - camera.y, pos.z() - camera.z);
        }
        ((ChainConveyorShapeAccessor)selectedShape).invokeDrawOutline(selectedLift, ms, consumer);
        ms.popPose();
    }
}
