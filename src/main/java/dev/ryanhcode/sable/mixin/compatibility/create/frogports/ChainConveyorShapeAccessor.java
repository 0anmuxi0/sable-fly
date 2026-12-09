package dev.ryanhcode.sable.mixin.compatibility.create.frogports;

import com.mojang.blaze3d.vertex.PoseStack;
import com.zurrtum.create.client.content.kinetics.chainConveyor.ChainConveyorShape;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value={ChainConveyorShape.class})
public interface ChainConveyorShapeAccessor {
    @Invoker
    public void invokeSubmitOutline(BlockPos var1, PoseStack var2, SubmitNodeCollector var3, float var4);
}

