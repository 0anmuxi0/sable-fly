package dev.ryanhcode.sable.mixin.compatibility.create.contraptions;

import com.zurrtum.create.client.content.contraptions.render.ClientContraption;
import com.zurrtum.create.client.content.contraptions.render.ContraptionVisual;
import com.zurrtum.create.client.flywheel.api.visual.BlockEntityVisual;
import com.zurrtum.create.client.flywheel.api.visual.DynamicVisual;
import com.zurrtum.create.client.flywheel.api.visualization.VisualizationContext;
import com.zurrtum.create.client.flywheel.lib.visual.AbstractBlockEntityVisual;
import com.zurrtum.create.client.flywheel.lib.visual.AbstractEntityVisual;
import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import com.zurrtum.create.content.contraptions.Contraption;
import dev.ryanhcode.sable.compatibility.create.ContraptionTransforms;
import dev.ryanhcode.sable.compatibility.create.flywheel.FlywheelCompat;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.BlockAndLightGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ContraptionVisual.class, remap = false)
public abstract class ContraptionVisualMixin extends AbstractEntityVisual<AbstractContraptionEntity> {
    @Shadow @Final protected List<BlockEntityVisual<?>> children;

    @Shadow public abstract ClientContraption getOrCreateClientContraptionLazy(Contraption contraption);

    protected ContraptionVisualMixin(VisualizationContext context, AbstractContraptionEntity entity, float partialTick) {
        super(context, entity, partialTick);
    }

    // Nested visuals are not registered with the world light updater. Feed them the same
    // external light that Create supplies to block entities in its non-instanced renderer.
    @Inject(method = "beginFrame", at = @At("TAIL"), require = 1)
    private void sable$relightChildren(DynamicVisual.Context context, CallbackInfo ci) {
        if (children.isEmpty()) return;
        ClientSubLevel parent = FlywheelCompat.getContainingSubLevel(entity);
        if (parent == null) return;

        float pt = context.partialTick();
        var pose = parent.renderPose(pt);
        var virtual = getOrCreateClientContraptionLazy(entity.getContraption()).getRenderLevel();
        for (BlockEntityVisual<?> child : children) {
            if (!(child instanceof AbstractBlockEntityVisual<?> visual)) continue;
            // Create gives the child embedding a zero origin, so this position is contraption-local.
            Vec3 local = Vec3.atCenterOf(visual.getVisualPosition());
            Vec3 world = pose.transformPosition(entity.toGlobalVector(local, pt));
            int light = LightCoordsUtil.getLightCoords((BlockAndLightGetter) entity.level(),
                    BlockPos.containing(world.x, world.y, world.z));
            virtual.setExternalLight(light);
            try {
                visual.updateLight(pt);
            } finally {
                virtual.resetExternalLight();
            }
        }
    }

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
