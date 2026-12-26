package dev.ryanhcode.sable.mixin.compatibility.create.frogports;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.zurrtum.create.client.content.kinetics.chainConveyor.ChainConveyorShape;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 26.1.2 的 ChainConveyorShape 只有 drawOutline(BlockPos, PoseStack, VertexConsumer)，
 * 26.3 的 submitOutline(Minecraft, BlockPos, PoseStack, SubmitNodeCollector, float) 不存在。
 */
@Mixin(value={ChainConveyorShape.class})
public interface ChainConveyorShapeAccessor {
    @Invoker("drawOutline")
    void invokeDrawOutline(BlockPos pos, PoseStack ms, VertexConsumer consumer);
}