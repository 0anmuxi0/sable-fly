package dev.ryanhcode.sable.mixin.compatibility.create;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * 26.1.2: the outliner pipeline renders through render(Minecraft, PoseStack,
 * SuperRenderTypeBuffer, Vec3, float) with a VertexConsumer; the 26.3 submit/SubmitNodeCollector
 * entry points targeted do not exist here. Sub-level outline projection on this branch is
 * handled by the legacy outline mixins. Registered to keep the plugin com.zurrtum.create
 * modId gating uniform.
 */
@Pseudo
@Mixin(targets={"com.zurrtum.create.client.catnip.outliner.BlockClusterOutline"})
public class BlockClusterOutlineMixin {
}
