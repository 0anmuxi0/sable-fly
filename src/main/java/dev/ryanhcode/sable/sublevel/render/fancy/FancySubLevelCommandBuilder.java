package dev.ryanhcode.sable.sublevel.render.fancy;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import dev.ryanhcode.sable.sublevel.render.staging.StagingBuffer;
import java.util.Deque;
import java.util.concurrent.LinkedBlockingDeque;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;

/**
 * 26.3 port of the upstream {@code FancySubLevelCommandBuilder}.
 * <p>
 * The GL indirect-draw pair ({@code GL_DRAW_INDIRECT_BUFFER} + {@code glMultiDrawElementsIndirect}) maps directly
 * onto 26.3's {@link GpuBuffer} ({@code USAGE_INDIRECT_PARAMETERS}) plus
 * {@link RenderPass#drawIndexedIndirect(GpuBufferSlice, int)}: the staged command words are uploaded with
 * {@link StagingBuffer#copy} and drawn by the render pass the dispatcher binds via {@link #bind}.
 * <p>
 * <b>Degraded:</b> 26.3 produces no packed quad layers (see {@link SubLevelMeshBuilder}), so
 * {@link #draw} finds no slices and stages nothing — the class keeps the full command path for when a native
 * 26.3 shader pipeline for sub-levels is introduced.
 */
public class FancySubLevelCommandBuilder implements AutoCloseable {

    private static final int MAX_SECTIONS = 16 * 1024 / Integer.BYTES; // Min uniform buffer size
    private static final int INDIRECT_COMMAND_SIZE = 5 * Integer.BYTES;
    private static final Direction[] DIRECTIONS = Direction.values();

    private final StagingBuffer stagingBuffer;
    private final GpuBuffer commandBuffer;
    private final Deque<FancySubLevelSectionCompiler.RenderSection> sectionQueue;
    private RenderPass renderPass;
    private int drawCount;

    public FancySubLevelCommandBuilder(final StagingBuffer stagingBuffer) {
        this.stagingBuffer = stagingBuffer;
        this.commandBuffer = RenderSystem.getDevice().createBuffer(
            () -> "Sable sub-level indirect commands",
            GpuBuffer.USAGE_INDIRECT_PARAMETERS | GpuBuffer.USAGE_COPY_DST,
            (long) MAX_SECTIONS * INDIRECT_COMMAND_SIZE
        );
        this.sectionQueue = new LinkedBlockingDeque<>();
    }

    /** Binds the render pass the staged commands are drawn with; replaces upstream's GL state binding. */
    public void bind(final RenderPass renderPass) {
        this.renderPass = renderPass;
    }

    private void flush() {
        if (this.drawCount > 0 && this.renderPass != null) {
            this.stagingBuffer.copy(this.commandBuffer, 0);
            this.renderPass.drawIndexedIndirect(this.commandBuffer.slice(0, (long) this.drawCount * INDIRECT_COMMAND_SIZE), this.drawCount);
        }
        this.drawCount = 0;
    }

    /** Kept for API parity; 26.3 has no global indirect-buffer binding to install. */
    public void setup() {
    }

    public void clear() {
        this.flush();
        this.renderPass = null;
    }

    @Override
    public void close() {
        this.commandBuffer.close();
    }

    public void draw(final FancySubLevelRenderData data, final ChunkSectionLayer renderType, final int sectionX, final int sectionY, final int sectionZ) {
        for (final FancySubLevelSectionCompiler.RenderSection section : data.getOcclusionData().getVisibleSections()) {
            final SectionPos pos = section.getPos();
            final int dx = pos.getX() - sectionX;
            final int dy = pos.getY() - sectionY;
            final int dz = pos.getZ() - sectionZ;

            final FancySubLevelSectionCompiler.CompiledSection compiledSection = section.getCompiledSection();
            for (final Direction direction : DIRECTIONS) {
                final BucketRenderBuffer.Slice slice = compiledSection.get(renderType, direction);
                if (slice == null) {
                    continue;
                }

                // TODO upstream ported occlusion culling on top of the face dot product; kept as-is.
                final int dot = direction.getStepX() * dx + direction.getStepY() * dy + direction.getStepZ() * dz;
                if (dot > 0) {
                    continue;
                }

                final long pointer = this.stagingBuffer.reserve(INDIRECT_COMMAND_SIZE);
                this.stagingBuffer.data().putInt((int) pointer, 6);
                this.stagingBuffer.data().putInt((int) pointer + 4, slice.length());
                this.stagingBuffer.data().putInt((int) pointer + 8, 0);
                this.stagingBuffer.data().putInt((int) pointer + 12, direction.get3DDataValue() * 4);
                this.stagingBuffer.data().putInt((int) pointer + 16, slice.offset());

                this.drawCount++;
                if (this.drawCount >= MAX_SECTIONS) {
                    this.flush();
                }
            }
        }

        this.flush();
        this.sectionQueue.clear();
    }
}
