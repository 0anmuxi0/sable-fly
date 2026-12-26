package dev.ryanhcode.sable.mixin.compatibility.create.render_fixes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.zurrtum.create.client.foundation.blockEntity.behaviour.ValueBox;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.util.SublevelRenderOffsetHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Position;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value={ValueBox.class})
public abstract class ValueBoxMixin {
    // 26.1.2 的 ValueBox 只有 legacy render(Minecraft, PoseStack, SuperRenderTypeBuffer, Vec3, float)，
    // submit 是 26.3 的入口；这里改注入 render，require=0 仍保留作为兜底
    @Redirect(require = 0, method={"render"}, at=@At(value="INVOKE", target="Lcom/mojang/blaze3d/vertex/PoseStack;translate(DDD)V", ordinal=0))
    public void sable$translate(PoseStack ms, double pX, double pY, double pZ) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
        Vec3 center = new Vec3(pX + camera.x, pY + camera.y, pZ + camera.z);
        SublevelRenderOffsetHelper.posePlotToProjected(Sable.HELPER.getContainingClient((Position)center), ms);
        Vec3 translation = SublevelRenderOffsetHelper.translation(center);
        ms.translate(pX - translation.x, pY - translation.y, pZ - translation.z);
    }
}

