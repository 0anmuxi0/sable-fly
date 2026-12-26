package dev.ryanhcode.sable.mixin.compatibility.create;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/**
 * 26.1.2: LineOutline renders through the legacy render/renderInner pipeline (VertexConsumer
 * based); the submitInner entry this mixin targeted on 26.3 does not exist here. Sub-level
 * outline projection on this version is handled by the legacy outline mixins, so this class
 * intentionally carries no injections. Kept registered so the plugin's modId gating
 * (com.zurrtum.create) stays uniform across branches.
 */
@Pseudo
@Mixin(targets={"com.zurrtum.create.client.catnip.outliner.LineOutline"})
public class LineOutlineMixin {
}
