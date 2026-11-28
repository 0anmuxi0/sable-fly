package dev.ryanhcode.sable.mixin.compatibility.create.depot;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.zurrtum.create.client.content.logistics.depot.DepotRenderer;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.Random;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.Position;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.21.1 在 {@code DepotRenderer.renderItem} 内拦截 {@code Camera.getPosition()}，
 * 把相机位置换算到子关卡本地空间。
 *
 * <p>Create 26.3 的渲染流程改为 1.21.9+ 的 RenderState 体系：相机位置不再由
 * {@code renderItem} 自己从 {@code Camera} 读取，而是由 {@code submit(DepotRenderState, PoseStack,
 * SubmitNodeCollector, CameraRenderState)} 经 {@code cameraState.pos} 传给
 * {@code renderItemsOf(incoming, outputs, pos, cameraPos, queue, ms, light)}，
 * 再作为第 11 个参数传给 {@code renderItem(..., Vec3 itemPosition, Vec3 cameraPos, boolean)}。
 * 原 {@code @ModifyExpressionValue(target = Camera.getPosition())} 的注入点已不存在
 * （MC 26.x 中该方法亦已改名为 {@code Camera.position()}），因此改为在
 * {@code renderItemsOf} 调用 {@code renderItem} 处用 {@code @WrapOperation} 对 {@code cameraPos}
 * 做同样的子关卡逆变换；{@code renderItem} 内部只用 {@code itemPosition.subtract(cameraPos)}
 * 计算物品朝向，因此只需保证两者处于同一（子关卡本地）坐标系即可。
 *
 * <p>与 {@code belt/BeltRendererMixin} 的差异：Belt 的 {@code renderItem} 不再接收相机位置参数
 * （直接由 SubmitNodeCollector 的相机状态处理），故那边仅能移除注入；Depot 仍显式传递
 * {@code cameraPos}，因此这里可以保留功能。
 */
@Mixin(value={DepotRenderer.class})
public class DepotRendererMixin {
    @WrapOperation(require = 0, method={"renderItemsOf"},
        at=@At(value="INVOKE",
            target="Lcom/zurrtum/create/client/content/logistics/depot/DepotRenderer;renderItem(Lnet/minecraft/client/renderer/SubmitNodeCollector;Lcom/mojang/blaze3d/vertex/PoseStack;ILnet/minecraft/client/renderer/item/ItemStackRenderState;IZZILjava/util/Random;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Z)V"))
    private static void sable$renderItemInSubLevelSpace(SubmitNodeCollector queue, PoseStack ms, int light, ItemStackRenderState state, int angle,
                                                         boolean upright, boolean box, int count, @Nullable Random r, Vec3 itemPosition, Vec3 cameraPos,
                                                         boolean alwaysUpright, Operation<Void> original) {
        original.call(queue, ms, light, state, angle, upright, box, count, r, itemPosition, sable$toSubLevelLocal(cameraPos, itemPosition), alwaysUpright);
    }

    /**
     * 备查：与原 1.21.1 注入（{@code @ModifyExpressionValue} 拦截 {@code Camera.getPosition()}）
     * 方法体语义一致：以物品位置判断所属子关卡，再把相机位置逆变换到该子关卡本地空间。
     */
    @Unique
    private static Vec3 sable$toSubLevelLocal(Vec3 original, Vec3 itemPosition) {
        ClientSubLevel subLevel = Sable.HELPER.getContainingClient((Position)itemPosition);
        if (subLevel != null) {
            return subLevel.renderPose().transformPositionInverse(original);
        }
        return original;
    }
}
