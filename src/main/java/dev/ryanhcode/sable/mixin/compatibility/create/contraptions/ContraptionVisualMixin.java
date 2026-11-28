package dev.ryanhcode.sable.mixin.compatibility.create.contraptions;

import com.mojang.blaze3d.vertex.PoseStack;
import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import com.zurrtum.create.client.content.contraptions.render.ContraptionVisual;
import com.zurrtum.create.client.flywheel.api.visualization.VisualEmbedding;
import com.zurrtum.create.client.flywheel.api.visualization.VisualizationContext;
import com.zurrtum.create.client.flywheel.lib.visual.AbstractEntityVisual;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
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
 * Single-writer rule for the embedding transform: FlywheelCompatRenderDispatcherMixin writes the
 * sub-level renderPose into the shared embedding every frame (SubLevelEmbedding.updateTransforms).
 * This mixin only normalizes the contraption position from plot-virtual coordinates (~+/-20.48M)
 * down to the embedding origin (plot center) so the shared transform places it correctly.
 *
 * Previously this class fought with the render dispatcher over the same embedding (two writers,
 * alternating transforms frame to frame) which produced flickering and "sometimes invisible"
 * contraptions. The NeoForge-style lightingInfo path (FlywheelCompatFabric) is not wired into
 * the 26.3 embedding pipeline and is intentionally not used here.
 */
@Mixin(value = {ContraptionVisual.class})
public abstract class ContraptionVisualMixin extends AbstractEntityVisual<AbstractContraptionEntity> {
    @Shadow
    @Final
    protected VisualEmbedding embedding;

    public ContraptionVisualMixin(VisualizationContext ctx, AbstractContraptionEntity entity, float partialTick) {
        super(ctx, entity, partialTick);
    }

    @Inject(method = {"setEmbeddingMatrices"}, at = {@At(value = "HEAD")}, cancellable = true)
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
        ClientSubLevel subLevel = Sable.HELPER.getContainingClient(contraption);
        if (subLevel == null) {
            return;
        }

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

        net.minecraft.core.Vec3i origin = this.renderOrigin();
        pos.sub(origin.getX(), origin.getY(), origin.getZ());

        PoseStack matrix = new PoseStack();
        matrix.translate(pos.x, pos.y, pos.z);
        this.embedding.transforms(matrix.last().pose(), matrix.last().normal());
        ci.cancel();
    }
}
