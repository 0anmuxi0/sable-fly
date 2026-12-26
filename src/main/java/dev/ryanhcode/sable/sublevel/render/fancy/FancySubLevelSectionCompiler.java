package dev.ryanhcode.sable.sublevel.render.fancy;

import com.mojang.blaze3d.vertex.MeshData;
import dev.ryanhcode.sable.sublevel.render.dispatcher.SubLevelTextureCache;
import dev.ryanhcode.sable.sublevel.render.fancy.task.FancySubLevelTaskScheduler;
import dev.ryanhcode.sable.sublevel.render.fancy.task.SubLevelTask;
import dev.ryanhcode.sable.sublevel.render.staging.StagingBuffer;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.VisibilitySet;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3ic;

/**
 * 26.3 port of the upstream {@code FancySubLevelSectionCompiler}.
 * <p>
 * The section lifecycle ({@link RenderSection} / {@link CompiledSection}, the async upload fan-out and the task
 * scheduler wiring) is unchanged. What changed:
 * <ul>
 *   <li>{@code VeilRenderSystem.renderThreadExecutor()} &rarr; {@link Minecraft} (the client event loop implements
 *       {@code Executor} via {@code ReentrantBlockableEventLoop}).</li>
 *   <li>{@code RenderChunkRegion} &rarr; {@code RenderSectionRegion}.</li>
 *   <li>The GL vertex/index buffers behind {@link BucketRenderBuffer} are {@code GpuBuffer}s.</li>
 *   <li>{@code BucketRenderBuffer.Slice#free()} is now {@link AutoCloseable#close} (upstream's {@code NativeResource}
 *       interface does not exist here).</li>
 *   <li>{@link CompiledSection} only tracks empty/visibility state: the packed-quad meshes themselves are gone with
 *       the shader path (see {@link SubLevelMeshBuilder}), so {@code get} returns {@code null} and
 *       {@code hasNoRenderableLayers} is always {@code true} — the occlusion data keeps its API shape.</li>
 * </ul>
 */
public class FancySubLevelSectionCompiler implements SubLevelTask.MeshUploader, AutoCloseable {

    private final BucketRenderBuffer buffer;
    private final SubLevelTextureCache textureCache;
    private final SubLevelMeshBuilder meshBuilder;
    private final FancySubLevelTaskScheduler scheduler;

    public FancySubLevelSectionCompiler(
            final StagingBuffer stagingBuffer,
            final BlockEntityRenderDispatcher blockEntityRenderDispatcher) {
        this.buffer = new BucketRenderBuffer(stagingBuffer);
        this.textureCache = new SubLevelTextureCache();
        this.meshBuilder = new SubLevelMeshBuilder(blockEntityRenderDispatcher, this.textureCache);
        this.scheduler = new FancySubLevelTaskScheduler(this, Runtime.getRuntime().availableProcessors());
        this.scheduler.start();
    }

    @Override
    public CompletableFuture<BucketRenderBuffer.Slice[]> upload(final SubLevelMeshBuilder.QuadMesh mesh) {
        return CompletableFuture.supplyAsync(() -> {
            final IntList[] faces = mesh.getFaces();
            final BucketRenderBuffer.Slice[] slices = new BucketRenderBuffer.Slice[faces.length];
            for (int i = 0; i < faces.length; i++) {
                final IntList array = faces[i];
                if (!array.isEmpty()) {
                    final BucketRenderBuffer.Slice slice = this.buffer
                        .allocate(array.size() * Integer.BYTES / BucketRenderBuffer.QUAD_SIZE);
                    slice.writeInt().put(array.toIntArray());
                    slice.flush();
                    slices[i] = slice;
                }
            }
            return slices;
        }, Minecraft.getInstance());
    }

    public BucketRenderBuffer getBuffer() {
        return this.buffer;
    }

    public SubLevelTextureCache getTextureCache() {
        return this.textureCache;
    }

    @Override
    public SubLevelMeshBuilder getMeshBuilder() {
        return this.meshBuilder;
    }

    public FancySubLevelTaskScheduler getScheduler() {
        return this.scheduler;
    }

    @Override
    public void close() {
        this.scheduler.stop();
        this.buffer.close();
        this.textureCache.free();
    }

    public static class RenderSection implements AutoCloseable {

        private final SectionPos pos;
        private final Vector3ic origin;
        private final AtomicReference<CompiledSection> compiledSection;
        private boolean dirty;
        private boolean dirtyFromPlayer;

        public RenderSection(final SectionPos pos, final Vector3ic origin) {
            this.pos = pos;
            this.origin = origin;
            this.compiledSection = new AtomicReference<>(CompiledSection.UNCOMPILED);
            this.dirty = true;
            this.dirtyFromPlayer = false;
        }

        public void setCompiledSection(final CompiledSection compiledSection) {
            final CompiledSection oldSection = this.compiledSection.getAndSet(compiledSection);
            if (oldSection != null) {
                // Make sure the old section waits until the next frame to be destroyed
                Minecraft.getInstance().execute(oldSection::close);
            }
        }

        public void setDirty(final boolean playerChanged) {
            this.dirty = true;
            this.dirtyFromPlayer |= playerChanged;
        }

        public void setNotDirty() {
            this.dirty = false;
            this.dirtyFromPlayer = false;
        }

        public SectionPos getPos() {
            return this.pos;
        }

        public Vector3ic getOrigin() {
            return this.origin;
        }

        public CompiledSection getCompiledSection() {
            return this.compiledSection.get();
        }

        public boolean isDirty() {
            return this.dirty;
        }

        public boolean isDirtyFromPlayer() {
            return this.dirtyFromPlayer;
        }

        @Override
        public void close() {
            this.compiledSection.getAndSet(CompiledSection.UNCOMPILED).close();
        }
    }

    public static class CompiledSection implements AutoCloseable {

        public static final CompiledSection UNCOMPILED = new CompiledSection() {
            @Override
            public boolean facesCanSeeEachother(final Direction face, final Direction otherFace) {
                return false;
            }
        };
        public static final CompiledSection EMPTY = new CompiledSection() {
            @Override
            public boolean facesCanSeeEachother(final Direction face, final Direction otherFace) {
                return true;
            }
        };

        private final List<BlockEntity> renderableBlockEntities = new ObjectArrayList<>();
        private VisibilitySet visibilitySet = new VisibilitySet();
        @Nullable
        private MeshData.SortState transparencyState;
        private final Map<ChunkSectionLayer, BucketRenderBuffer.Slice[]> quadLayers = new Reference2ObjectArrayMap<>();

        public static CompiledSection create(final SubLevelMeshBuilder.Results results, final SubLevelTask.MeshUploader meshUploader) {
            final CompiledSection compiledSection = new CompiledSection();
            compiledSection.visibilitySet = results.visibilitySet;
            compiledSection.renderableBlockEntities.addAll(results.blockEntities);
            compiledSection.transparencyState = results.transparencyState;
            // The packed-quad meshes are not produced in 26.3 (see SubLevelMeshBuilder); nothing to upload here.
            return compiledSection;
        }

        public List<BlockEntity> getRenderableBlockEntities() {
            return this.renderableBlockEntities;
        }

        public boolean facesCanSeeEachother(final Direction face, final Direction otherFace) {
            return this.visibilitySet.visibilityBetween(face, otherFace);
        }

        /** Kept for API parity; always {@code true} because 26.3 produces no quad layers. */
        public boolean hasNoRenderableLayers() {
            return this.quadLayers.isEmpty();
        }

        /** Kept for API parity; always {@code null} because 26.3 produces no quad layers. */
        @Nullable
        public BucketRenderBuffer.Slice get(final ChunkSectionLayer renderType, final Direction face) {
            final BucketRenderBuffer.Slice[] slices = this.quadLayers.get(renderType);
            return slices != null ? slices[face.get3DDataValue()] : null;
        }

        public VisibilitySet getVisibilitySet() {
            return this.visibilitySet;
        }

        @Nullable
        public MeshData.SortState getTransparencyState() {
            return this.transparencyState;
        }

        @Override
        public void close() {
            this.quadLayers.clear();
            this.renderableBlockEntities.clear();
        }
    }
}
