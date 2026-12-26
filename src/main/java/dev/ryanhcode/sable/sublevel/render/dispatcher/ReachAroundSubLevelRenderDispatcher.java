package dev.ryanhcode.sable.sublevel.render.dispatcher;

import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.render.SubLevelRenderData;
import dev.ryanhcode.sable.sublevel.render.vanilla.VanillaChunkedSubLevelRenderData;
import dev.ryanhcode.sable.sublevel.render.vanilla.VanillaSingleSubLevelRenderData;
import net.minecraft.util.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SectionBufferBuilderPool;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * 26.3 port of the upstream {@code ReachAroundSubLevelRenderDispatcher}.
 * <p>
 * Upstream spawned a dedicated {@link SectionRenderDispatcher} + {@link SectionBufferBuilderPool} so sub-level
 * sections compile on their own worker threads ("reach-around" rendering for Sodium worlds). The 26.3 constructor
 * also needs a {@link SectionCompiler}; it is rebuilt on every resource reload with the current model sets, which
 * mirrors what vanilla's {@code LevelRenderer#invalidateCompiledGeometry} does.
 */
public class ReachAroundSubLevelRenderDispatcher extends VanillaSubLevelRenderDispatcher {

    private SectionBufferBuilderPool sectionBufferPool;
    private SectionRenderDispatcher sectionRenderDispatcher;

    public ReachAroundSubLevelRenderDispatcher() {
        final int processors = Runtime.getRuntime().availableProcessors();
        final int num = Math.max(1, processors / 4);
        this.sectionBufferPool = SectionBufferBuilderPool.allocate(num);
    }

    private SectionRenderDispatcher getSectionRenderDispatcher(final ClientLevel level) {
        if (this.sectionRenderDispatcher == null) {
            final Minecraft minecraft = Minecraft.getInstance();
            final RenderBuffers renderBuffers = minecraft.gameRenderer.renderBuffers();

            this.sectionRenderDispatcher = new SectionRenderDispatcher(
                Util.backgroundExecutor(),
                renderBuffers,
                new SectionCompiler(
                    minecraft.options.ambientOcclusion().get(),
                    minecraft.options.cutoutLeaves().get(),
                    minecraft.getModelManager().getBlockStateModelSet(),
                    minecraft.getModelManager().getFluidStateModelSet(),
                    minecraft.getBlockColors()
                ),
                section -> {
                }
            );
        }

        return this.sectionRenderDispatcher;
    }

    @Override
    public void rebuild(final Iterable<ClientSubLevel> sublevels) {
        if (this.sectionRenderDispatcher != null) {
            this.sectionRenderDispatcher.clearCompileQueue();
        }

        super.rebuild(sublevels);
    }

    @Override
    public SubLevelRenderData createRenderData(final ClientSubLevel subLevel) {
        if (isSingleBlock(subLevel)) {
            return new VanillaSingleSubLevelRenderData(subLevel);
        }

        final ClientLevel level = subLevel.getLevel();
        final SectionRenderDispatcher sectionRenderDispatcher = this.getSectionRenderDispatcher(level);

        return new VanillaChunkedSubLevelRenderData(subLevel, sectionRenderDispatcher);
    }

    @Override
    public void preRenderChunks(final Camera camera) {
        if (this.sectionRenderDispatcher != null) {
            final Minecraft minecraft = Minecraft.getInstance();
            this.sectionRenderDispatcher.setCameraPosition(camera.position());

            ProfilerFiller profiler = Profiler.get();
            profiler.push("sub_level_upload");
            this.sectionRenderDispatcher.uploadTerrainBuffersToGpu();
            profiler.pop();
        }
    }

    @Override
    public void free() {
        if (this.sectionRenderDispatcher != null) {
            this.sectionRenderDispatcher.dispose();
            this.sectionRenderDispatcher = null;
        }
        if (this.sectionBufferPool != null) {
            this.sectionBufferPool.close();
            this.sectionBufferPool = null;
        }

        super.free();
    }
}
