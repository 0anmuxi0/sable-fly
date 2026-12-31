package dev.ryanhcode.sable.mixin.compatibility.create.contraptions;

import com.zurrtum.create.client.content.contraptions.render.ContraptionVisual;
import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import dev.ryanhcode.sable.compatibility.create.ContraptionTransforms;
import dev.ryanhcode.sable.compatibility.create.flywheel.FlywheelCompat;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = ContraptionVisual.class, remap = false)
public abstract class ContraptionVisualMixin {
    // EntityStorage supplies the plot embedding. Create owns its child embedding and must
    // run setEmbeddingMatrices unchanged, including the visual-specific pivot and rotation.
    // Section tracking, unlike that local transform, expects an absolute world box.
    @Redirect(method = "checkAndUpdateLightSections", at = @At(value = "INVOKE",
            target = "Lcom/zurrtum/create/content/contraptions/AbstractContraptionEntity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    private AABB sable$worldLightBounds(AbstractContraptionEntity entity) {
        ClientSubLevel parent = FlywheelCompat.getContainingSubLevel(entity);
        AABB box = entity.getBoundingBox();
        return parent == null ? box : ContraptionTransforms.worldBounds(box, parent.renderPose());
    }
}
