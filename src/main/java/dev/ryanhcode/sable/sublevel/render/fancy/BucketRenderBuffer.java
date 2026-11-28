package dev.ryanhcode.sable.sublevel.render.fancy;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import dev.ryanhcode.sable.sublevel.render.staging.StagingBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.Queue;

/**
 * 26.3 port of the upstream {@code BucketRenderBuffer}.
 * <p>
 * The allocation bookkeeping (a growing quad-indexed bucket set with free-list reuse) is unchanged. The GL
 * implementation is replaced with 26.3 natives: the quad pairs live in a {@link GpuBuffer}
 * ({@code USAGE_VERTEX | USAGE_COPY_DST}) and are uploaded through {@link StagingBuffer#copy} instead of
 * {@code glCopyBufferSubData}.
 * <p>
 * <b>Degraded:</b> upstream's {@code bind(VertexArray)} attached this buffer as attribute 1 (divisor 1) of the
 * Veil {@code VertexArray} used by the dynamic sub-level shaders. 26.3 pre-compiled pipelines cannot take an
 * extra instanced vertex attribute, so the buffer is uploaded but never bound to a pipeline; it is kept because
 * the compiled-section lifecycle still allocates from it.
 */
public class BucketRenderBuffer implements AutoCloseable {

    public static final int QUAD_SIZE = Integer.BYTES * 2;
    private static final int DEFAULT_MAX_QUADS = 1000;

    private final StagingBuffer stagingBuffer;
    /** Buffers retired by a resize; kept alive until the next frame so pending encoder copies stay valid. */
    private final Queue<GpuBuffer> retiredBuffers = new ArrayDeque<>();
    private GpuBuffer buffer;
    private boolean dirty;

    private int size;
    private int maxSize;
    private BitSet closedBuckets;

    public BucketRenderBuffer(final StagingBuffer stagingBuffer) {
        this.stagingBuffer = stagingBuffer;
        this.buffer = RenderSystem.getDevice().createBuffer(
            () -> "Sable sub-level bucket buffer", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, (long) DEFAULT_MAX_QUADS * QUAD_SIZE
        );
        this.maxSize = DEFAULT_MAX_QUADS;
        this.closedBuckets = new BitSet(this.maxSize);
        this.dirty = true;
    }

    private void resize(final int newSize) {
        final GpuBuffer oldBuffer = this.buffer;
        final GpuBuffer newBuffer = RenderSystem.getDevice().createBuffer(
            () -> "Sable sub-level bucket buffer", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, (long) newSize * QUAD_SIZE
        );
        RenderSystem.getDevice().createCommandEncoder().copyToBuffer(
            oldBuffer.slice(0, (long) this.maxSize * QUAD_SIZE), newBuffer.slice(0, (long) this.maxSize * QUAD_SIZE)
        );
        this.retiredBuffers.add(oldBuffer);
        this.buffer = newBuffer;
        this.maxSize = newSize;
        final BitSet old = this.closedBuckets;
        this.closedBuckets = new BitSet(this.maxSize);
        this.closedBuckets.or(old);
        this.dirty = true;
    }

    public void clear() {
        this.size = 0;
        if (this.maxSize > DEFAULT_MAX_QUADS) {
            this.resize(DEFAULT_MAX_QUADS);
        } else {
            this.closedBuckets.clear();
        }
        // Retired buffers only survive until the next clear; the copies issued when they were retired have been
        // submitted by now.
        GpuBuffer retired;
        while ((retired = this.retiredBuffers.poll()) != null) {
            retired.close();
        }
    }

    public Slice allocate(final int quadCount) {
        if (this.size + quadCount > this.maxSize) {
            this.resize((int) ((this.size + quadCount) * 1.5));
        }

        int fromIndex = this.closedBuckets.nextClearBit(0);
        int toIndex;
        while (true) {
            toIndex = this.closedBuckets.nextSetBit(fromIndex);
            if (toIndex == -1) {
                toIndex = fromIndex + quadCount - 1;
                break;
            }
            if (toIndex - fromIndex >= quadCount) {
                break;
            }
            fromIndex = this.closedBuckets.nextClearBit(toIndex);
        }

        if (toIndex >= this.maxSize) {
            this.resize((int) (toIndex * 1.5));
        }

        this.closedBuckets.set(fromIndex, toIndex + 1);
        this.size += quadCount;
        return new Slice(this, fromIndex, quadCount);
    }

    public void free(final Slice slice) {
        if (slice.closed) {
            return;
        }

        // The bucket is free to be used again
        this.closedBuckets.clear(slice.offset, slice.offset + slice.length);
        this.size -= slice.length;
        slice.closed = true;
    }

    /** The dirty flag is kept for interface parity; 26.3 has no {@code VertexArray} to re-attach the buffer to. */
    public boolean isDirty() {
        return this.dirty;
    }

    @Override
    public void close() {
        this.buffer.close();
        GpuBuffer retired;
        while ((retired = this.retiredBuffers.poll()) != null) {
            retired.close();
        }
    }

    public static class Slice implements AutoCloseable {

        private final BucketRenderBuffer renderBuffer;
        private final int offset;
        private final int length;
        private boolean closed;

        private Slice(final BucketRenderBuffer renderBuffer, final int offset, final int length) {
            this.renderBuffer = renderBuffer;
            this.offset = offset;
            this.length = length;
        }

        public long write() {
            return this.renderBuffer.stagingBuffer.reserve((long) this.length * QUAD_SIZE);
        }

        public IntBuffer writeInt() {
            final long pointer = this.write();
            final int byteLength = this.length * QUAD_SIZE;
            return this.renderBuffer.stagingBuffer.data().slice((int) pointer, byteLength).order(ByteOrder.nativeOrder())
                .asIntBuffer();
        }

        public void free() {
            this.renderBuffer.free(this);
        }

        public void flush() {
            this.renderBuffer.stagingBuffer.copy(this.renderBuffer.buffer, (long) this.offset * QUAD_SIZE);
        }

        public int offset() {
            return this.offset;
        }

        public int length() {
            return this.length;
        }

        @Override
        public void close() {
            this.renderBuffer.free(this);
        }
    }
}
