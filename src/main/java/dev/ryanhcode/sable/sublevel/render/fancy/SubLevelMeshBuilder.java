package dev.ryanhcode.sable.sublevel.render.fancy;

import com.mojang.blaze3d.vertex.MeshData;
import dev.ryanhcode.sable.sublevel.render.dispatcher.SubLevelTextureCache;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.VisGraph;
import net.minecraft.client.renderer.chunk.VisibilitySet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3ic;

import java.util.List;

/**
 * 26.3 port of the upstream {@code SubLevelMeshBuilder}.
 * <p>
 * <b>Degraded.</b> Upstream built a custom per-section mesh: for axis-aligned cubes it packed each face's vertex
 * data (position/section id, light, sprite id and AO) into <i>two ints per quad</i> and let
 * {@code fancy_sublevel_vertex.glsl} unpack them on the GPU. That packed representation is useless without the
 * shader, and 26.3 has no host for it: shaders are pre-compiled {@code RenderPipeline}s (no runtime source
 * rewriting, no dynamic uniform block, no extra instanced vertex attribute). The quad packing path is therefore
 * not reproduced; {@link #compile} still produces the two things the rest of the pipeline genuinely consumes —
 * the visibility set used by the occlusion culler and the list of block entities to render.
 */
public class SubLevelMeshBuilder {

    private static final Direction[] DIRECTIONS = Direction.values();

    private final BlockEntityRenderDispatcher blockEntityRenderer;
    private final SubLevelTextureCache textureCache;

    public SubLevelMeshBuilder(
            final BlockEntityRenderDispatcher blockEntityRenderDispatcher,
            final SubLevelTextureCache textureCache) {
        this.blockEntityRenderer = blockEntityRenderDispatcher;
        this.textureCache = textureCache;
    }

    public Results compile(
            final Vector3ic origin,
            final SectionPos sectionPos,
            final RenderSectionRegion renderSectionRegion,
            final SectionBufferBuilderPack pack
    ) {
        final Results results = new Results();
        final BlockPos min = sectionPos.origin();
        final BlockPos max = min.offset(15, 15, 15);
        final VisGraph visGraph = new VisGraph();

        for (final BlockPos pos : BlockPos.betweenClosed(min, max)) {
            final BlockState blockState = renderSectionRegion.getBlockState(pos);
            if (blockState.isSolidRender()) {
                visGraph.setOpaque(pos);
            }

            if (blockState.hasBlockEntity()) {
                final BlockEntity blockEntity = renderSectionRegion.getBlockEntity(pos);
                if (blockEntity != null) {
                    this.handleBlockEntity(results, blockEntity);
                }
            }
        }

        results.visibilitySet = visGraph.resolve();
        return results;
    }

    public SubLevelTextureCache getTextureCache() {
        return this.textureCache;
    }

    private <E extends BlockEntity> void handleBlockEntity(final Results results, final E blockEntity) {
        // 26.3 dropped the renderer's type parameter on this lookup path; match the wildcard used by the
        // existing block-entity extraction mixin.
        final BlockEntityRenderer<?, ?> blockEntityRenderer = this.blockEntityRenderer.getRenderer(blockEntity);
        if (blockEntityRenderer != null) {
            if (blockEntityRenderer.shouldRenderOffScreen()) {
                results.globalBlockEntities.add(blockEntity);
            } else {
                results.blockEntities.add(blockEntity);
            }
        }
    }

    /**
     * Placeholder for the upstream packed-quad representation. 26.3 has no shader to unpack it, so meshes are no
     * longer produced and the texture-cache id mapping is retained only for API parity.
     */
    public static class QuadMesh {

        private final IntList[] faces;

        public QuadMesh() {
            this.faces = new IntArrayList[DIRECTIONS.length];
            for (int i = 0; i < this.faces.length; i++) {
                this.faces[i] = new IntArrayList();
            }
        }

        public IntList[] getFaces() {
            return this.faces;
        }
    }

    public static final class Results implements AutoCloseable {
        public final List<BlockEntity> globalBlockEntities = new ObjectArrayList<>();
        public final List<BlockEntity> blockEntities = new ObjectArrayList<>();
        public VisibilitySet visibilitySet = new VisibilitySet();
        public MeshData.SortState transparencyState;

        @Override
        public void close() {
        }
    }
}
