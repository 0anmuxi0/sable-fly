package dev.ryanhcode.sable.sublevel.render.dispatcher;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.render.SubLevelRenderData;
import dev.ryanhcode.sable.sublevel.render.fancy.FancySubLevelCommandBuilder;
import dev.ryanhcode.sable.sublevel.render.fancy.FancySubLevelOcclusionData;
import dev.ryanhcode.sable.sublevel.render.fancy.FancySubLevelRenderData;
import dev.ryanhcode.sable.sublevel.render.fancy.FancySubLevelSectionCompiler;
import dev.ryanhcode.sable.sublevel.render.staging.StagingBuffer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3ic;

/**
 * 26.3 port of the upstream {@code FancySubLevelRenderDispatcher}.
 * <p>
 * <b>Degraded.</b> The dispatcher's rendering half was Veil-only: it compiled a dynamically built shader
 * ({@code ShaderProgram}) from the vanilla {@code ShaderInstance} sources, uploaded a per-section packed-quad
 * attribute buffer to a Veil {@code VertexArray} and issued multi-draw indirect commands from it. 26.3 has no
 * runtime shader compilation, no dynamic uniform block, no extra instanced vertex attribute, and — crucially —
 * the {@code SubLevelRenderDispatcher} interface no longer carries the {@code renderSectionLayer} /
 * {@code renderAfterSections} hooks this dispatcher used to render through. Those parts are therefore not
 * reproduced.
 * <p>
 * What is ported and still live: the per-sub-level {@link FancySubLevelRenderData} grid, the
 * {@link FancySubLevelOcclusionData} frustum culling, the off-thread {@link FancySubLevelSectionCompiler} and
 * its {@link StagingBuffer}-backed {@link FancySubLevelCommandBuilder}, the block-entity fan-out and the debug
 * stats. Because the quad layers are gone, the command builder stages nothing, but the dispatcher remains a
 * complete, wired implementation of the interface.
 */
public class FancySubLevelRenderDispatcher implements SubLevelRenderDispatcher {

    private final StagingBuffer stagingBuffer;
    private final FancySubLevelSectionCompiler sectionCompiler;
    private final FancySubLevelCommandBuilder commandBuilder;

    public FancySubLevelRenderDispatcher() {
        this.stagingBuffer = StagingBuffer.create();
        this.sectionCompiler = new FancySubLevelSectionCompiler(
            this.stagingBuffer,
            Minecraft.getInstance().getBlockEntityRenderDispatcher()
        );
        this.commandBuilder = new FancySubLevelCommandBuilder(this.stagingBuffer);
    }

    @Override
    public void onResourceManagerReload(final ResourceManager resourceManager) {
        // No dynamic shader programs to rebuild in 26.3.
    }

    @Override
    public SubLevelRenderData resize(final ClientSubLevel subLevel, final SubLevelRenderData renderData) {
        if (renderData instanceof FancySubLevelRenderData fancyRenderData) {
            fancyRenderData.resize();
        }
        return renderData;
    }

    @Override
    public SubLevelRenderData createRenderData(final ClientSubLevel subLevel) {
        return new FancySubLevelRenderData(subLevel, this.sectionCompiler);
    }

    @Override
    public void rebuild(final Iterable<ClientSubLevel> sublevels) {
        this.sectionCompiler.getBuffer().clear();
        SubLevelRenderDispatcher.super.rebuild(sublevels);
    }

    @Override
    public void updateCulling(final Iterable<ClientSubLevel> sublevels, final double cameraX, final double cameraY, final double cameraZ, final Frustum cullFrustum, final boolean isSpectator) {
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (final ClientSubLevel subLevel : sublevels) {
            final FancySubLevelRenderData renderData = (FancySubLevelRenderData) subLevel.getRenderData();
            final Pose3dc renderPose = subLevel.renderPose();
            final Vector3d plotPos = renderPose.transformPositionInverse(new Vector3d(cameraX, cameraY, cameraZ));
            final Vector3ic chunkOrigin = renderData.getChunkOrigin();

            pos.set(Mth.floor(plotPos.x), Mth.floor(plotPos.y), Mth.floor(plotPos.z));
            final ClientLevel level = subLevel.getLevel();

            boolean smartCull = Minecraft.getInstance().smartCull;
            if (isSpectator && level.getBlockState(pos).isSolidRender()) {
                smartCull = false;
            }

            renderData.getOcclusionData().update(
                (pos.getX() >> 4) - chunkOrigin.x(),
                (pos.getY() >> 4) - chunkOrigin.y(),
                (pos.getZ() >> 4) - chunkOrigin.z(),
                smartCull,
                cullFrustum
            );
        }
    }

    @Override
    public void renderBlockEntities(
        final Iterable<ClientSubLevel> sublevels,
        final SubLevelRenderDispatcher.BlockEntityRenderer blockEntityRenderer,
        final double cameraX, final double cameraY, final double cameraZ, final float partialTick
    ) {
        PoseStack poseStack = new PoseStack();
        for (final ClientSubLevel subLevel : sublevels) {
            final FancySubLevelRenderData renderData = (FancySubLevelRenderData) subLevel.getRenderData();
            // getTransformation already bakes the sub-level position, orientation and scale into model-view space.
            final Matrix4f transform = renderData.getTransformation(cameraX, cameraY, cameraZ);

            poseStack.pushPose();
            poseStack.last().pose().set(transform);

            for (final FancySubLevelSectionCompiler.RenderSection section : renderData.getOcclusionData().getVisibleSections()) {
                for (final BlockEntity blockEntity : section.getCompiledSection().getRenderableBlockEntities()) {
                    blockEntityRenderer.renderSingleBE(blockEntity, poseStack, partialTick, cameraX, cameraY, cameraZ);
                }
            }

            poseStack.popPose();
        }
    }

    @Override
    public void addDebugInfo(final Consumer<String> consumer) {
        consumer.accept("Staging Buffer: Used %.1f / %d MiB".formatted(
            this.stagingBuffer.getUsedSize() / 1024L / 1024.0,
            this.stagingBuffer.getSize() / 1024L / 1024L
        ));
    }

    @Override
    public void preRenderChunks(final net.minecraft.client.Camera camera) {
        this.stagingBuffer.updateFencedAreas();
    }

    @Override
    public void free() {
        this.commandBuilder.close();
        this.sectionCompiler.close();
        this.stagingBuffer.free();
    }
}
