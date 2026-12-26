package dev.ryanhcode.sable.sublevel.render.staging;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.jetbrains.annotations.ApiStatus;

/**
 * 26.3 port of the upstream {@code DSAStagingBuffer}.
 * <p>
 * Upstream mapped a persistent GL buffer ({@code GL_MAP_PERSISTENT_BIT} / {@code GL_CLIENT_STORAGE_BIT}) and copied
 * staged regions to their destination with {@code glCopyNamedBufferSubData} plus GPU fence syncs. 26.3 has no such
 * DSA path in this port; instead this keeps a CPU-side direct ring (the {@code Cpu} branch of vanilla's
 * {@code com.mojang.blaze3d.vertex.StagingBuffer}) and uploads each frame's staged regions with
 * {@code CommandEncoder#writeToBuffer}, which the render thread's encoder ordering already fences. The ring rotates
 * back to offset 0 from {@link #updateFencedAreas()} once every staged region has been uploaded.
 */
@ApiStatus.Internal
public class DSAStagingBuffer extends StagingBuffer {

    private final long size;
    private final ByteBuffer data;
    /** Pairs of (offset, length) describing the regions staged since the last {@link #copy(GpuBuffer, long)}. */
    private final LongList stagedRegions;
    /** Offset of the next region to be written in the ring. */
    private long writePointer;

    DSAStagingBuffer(final long size) {
        if (size <= 0L) {
            throw new IllegalArgumentException("Staging buffer size must be positive");
        }
        this.size = size;
        this.data = ByteBuffer.allocateDirect((int) size).order(ByteOrder.nativeOrder());
        this.stagedRegions = new LongArrayList();
        this.writePointer = 0L;
    }

    @Override
    public void updateFencedAreas() {
        if (this.writePointer > 0L && this.stagedRegions.isEmpty()) {
            // Every region staged last frame was uploaded by copy(); rotate the ring back to the start.
            this.writePointer = 0L;
        }
    }

    @Override
    public long reserve(final long size) {
        if (size <= 0L) {
            throw new IllegalArgumentException("Allocation size must be positive");
        }
        if (size > this.size) {
            throw new IllegalArgumentException("Cannot fit allocation of size " + size + " into staging buffer of size " + this.size);
        }
        if (this.writePointer + size > this.size) {
            if (this.stagedRegions.isEmpty()) {
                // Nothing outstanding, so wrap the ring.
                this.writePointer = 0L;
            } else {
                // The pending regions have not been uploaded yet, so the wrapped area is still live; callers must
                // copy() (upload) before staging this much again.
                throw new IllegalStateException(
                    "Staging buffer overflow: " + size + " bytes requested with " + this.writePointer + " bytes still staged; call copy() first"
                );
            }
        }

        final long pointer = this.writePointer;
        if (!this.stagedRegions.isEmpty()) {
            final int last = this.stagedRegions.size() - 1;
            final long lastOffset = this.stagedRegions.getLong(last - 1);
            final long lastLength = this.stagedRegions.getLong(last);
            if (lastOffset + lastLength == pointer) {
                // Adjacent to the previous region: grow it instead of appending.
                this.stagedRegions.set(last, lastLength + size);
            } else {
                this.stagedRegions.add(pointer);
                this.stagedRegions.add(size);
            }
        } else {
            this.stagedRegions.add(pointer);
            this.stagedRegions.add(size);
        }
        this.writePointer += size;
        return pointer;
    }

    @Override
    public void copy(final GpuBuffer buffer, final long writeOffset) {
        if (this.stagedRegions.isEmpty()) {
            return;
        }

        final com.mojang.renderpearl.api.commands.CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        long destinationOffset = writeOffset;
        long regionOffset = this.stagedRegions.getLong(0);
        long regionLength = this.stagedRegions.getLong(1);
        for (int i = 2; i < this.stagedRegions.size(); i += 2) {
            final long nextOffset = this.stagedRegions.getLong(i);
            final long nextLength = this.stagedRegions.getLong(i + 1);
            if (regionOffset + regionLength == nextOffset) {
                regionLength += nextLength;
            } else {
                this.uploadRegion(encoder, buffer, destinationOffset, regionOffset, regionLength);
                destinationOffset += regionLength;
                regionOffset = nextOffset;
                regionLength = nextLength;
            }
        }
        this.uploadRegion(encoder, buffer, destinationOffset, regionOffset, regionLength);
        this.stagedRegions.clear();
    }

    private void uploadRegion(
        final com.mojang.renderpearl.api.commands.CommandEncoder encoder,
        final GpuBuffer buffer,
        final long destinationOffset,
        final long regionOffset,
        final long regionLength
    ) {
        encoder.writeToBuffer(
            buffer.slice(destinationOffset, regionLength),
            this.data.slice((int) regionOffset, (int) regionLength)
        );
    }

    @Override
    public ByteBuffer data() {
        this.data.clear();
        return this.data;
    }

    @Override
    public long getSize() {
        return this.size;
    }

    @Override
    public long getUsedSize() {
        return this.writePointer;
    }

    @Override
    public void free() {
        // The direct ByteBuffer is reclaimed by the GC once this instance is unreachable.
    }
}
