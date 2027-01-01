package dev.ryanhcode.sable.mixin.compatibility.create.contraptions;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zurrtum.create.client.content.contraptions.render.ContraptionEntityRenderer;
import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import dev.ryanhcode.sable.compatibility.create.ContraptionTransforms;
import dev.ryanhcode.sable.compatibility.create.flywheel.FlywheelCompat;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ContraptionEntityRenderer.class, remap = false)
public abstract class ContraptionEntityRendererMixin {
    // Create shares this matrix between buffered blocks, block entities and actors.
    // Keep the render state in plot space: only light queries need absolute world positions.
    @ModifyExpressionValue(method = "extractRenderState(Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;"
            + "Lcom/zurrtum/create/client/content/contraptions/render/ContraptionEntityRenderer$AbstractContraptionState;F)V",
            at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;setTranslation(FFF)Lorg/joml/Matrix4f;"), require = 1)
    private Matrix4f sable$worldLightTransform(Matrix4f original, AbstractContraptionEntity entity,
                                               ContraptionEntityRenderer.AbstractContraptionState state, float partialTick) {
        ClientSubLevel parent = FlywheelCompat.getContainingSubLevel(entity);
        return parent == null ? original : ContraptionTransforms.worldLightTransform(
                original, parent.renderPose(partialTick), state.x, state.y, state.z);
    }
}
