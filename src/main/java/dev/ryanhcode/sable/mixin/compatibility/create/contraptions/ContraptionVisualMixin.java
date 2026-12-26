package dev.ryanhcode.sable.mixin.compatibility.create.contraptions;

import com.mojang.blaze3d.vertex.PoseStack;
import com.zurrtum.create.client.content.contraptions.render.ContraptionVisual;
import com.zurrtum.create.client.flywheel.api.visualization.VisualEmbedding;
import com.zurrtum.create.client.flywheel.api.visualization.VisualizationContext;
import com.zurrtum.create.client.flywheel.lib.visual.AbstractEntityVisual;
import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Contraption visuals created for entities inside a sub-level plot carry plot-virtual
 * coordinates (~+/-20.48M); the vanilla setEmbeddingMatrices feeds those straight into the
 * embedding transform, throwing the structure far off-screen. Project the entity position
 * through the sub-level render pose into parent-world space first (translation-only, matching
 * vanilla's setIdentity+translate shape).
 */
@Mixin(value = {ContraptionVisual.class}, remap = false)
public abstract class ContraptionVisualMixin extends AbstractEntityVisual<AbstractContraptionEntity> {
    @Shadow
    @Final
    protected VisualEmbedding embedding;

    public ContraptionVisualMixin(VisualizationContext ctx, AbstractContraptionEntity entity, float partialTick) {
        super(ctx, entity, partialTick);
    }

    @Inject(method = {"setEmbeddingMatrices"}, at = {@At(value = "HEAD")}, cancellable = true, remap = false)
    private void sable$setEmbeddingMatrices(float partialTick, CallbackInfo ci) {
        AbstractContraptionEntity contraption = this.entity;
        SubLevelContainer container = SubLevelContainer.getContainer(contraption.level());
        if (container == null) {
            return;
        }
        ChunkPos chunkPos = contraption.chunkPosition();
        if (!container.inBounds(chunkPos)) {
            return;
        }
        ClientSubLevel subLevel = (ClientSubLevel) Sable.HELPER.getContaining(contraption);
        if (subLevel == null) {
            return;
        }
        Pose3dc renderPose = subLevel.renderPose();

        Vector3d pos = new Vector3d();
        if (contraption.isPrevPosInvalid()) {
            pos.set(contraption.getX(), contraption.getY(), contraption.getZ());
        } else {
            pos.set(
                Mth.lerp(partialTick, contraption.xo, contraption.getX()),
                Mth.lerp(partialTick, contraption.yo, contraption.getY()),
                Mth.lerp(partialTick, contraption.zo, contraption.getZ())
            );
        }

        // 26.2 embedding pipeline: SubLevelEmbedding.updateTransforms already applies the
        // sub-level renderPose to this embedding every frame (see FlywheelCompatRenderDispatcherMixin
        // line 61). Applying renderPose.transformPosition here too is a double transform — it throws
        // the structure off-screen. Only normalize from plot-virtual coords to the embedding origin.
        net.minecraft.core.Vec3i origin = this.renderOrigin();
        pos.sub(origin.getX(), origin.getY(), origin.getZ());

        PoseStack matrix = new PoseStack();
        matrix.translate(pos.x, pos.y, pos.z);
        this.embedding.transforms(matrix.last().pose(), matrix.last().normal());
        ci.cancel();
    }
}
