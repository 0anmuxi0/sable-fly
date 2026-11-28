package dev.ryanhcode.sable.sublevel.render.staging;

import com.mojang.renderpearl.api.buffers.GpuBuffer;

/**
 * 26.3 port of the upstream {@code sublevel/render/staging/StagingBuffer.java}.
 * <p>
 * Upstream picked between LEGACY/ARB/DSA GL staging implementations behind Veil's
 * {@code VeilRenderSystem.directStateAccessSupported()} probe and staged data into persistent-mapped GL buffers with
 * {@code glCopyNamedBufferSubData} + GPU fences. 26.3 replaces that whole stack: {@code GpuBuffer} +
 * {@code CommandEncoder#writeToBuffer} already provide a per-frame CPU&rarr;GPU upload path that is ordered by the
 * render thread's encoder submissions, so there is exactly one implementation and no fence bookkeeping.
 * <p>
 * The interface is kept: {@link #updateFencedAreas()} (now the per-frame reclaim hook), {@link #reserve(long)}
 * (still returns a write offset into the staging ring), {@link #copy(GpuBuffer, long)}, {@link #getSize()} and
 * {@link #getUsedSize()}; {@code free()} becomes {@link #close()}. Consumers write through {@link #data()}.
 */
public abstract class StagingBuffer implements AutoCloseable {

    public static StagingBuffer create() {
        return create(16L * 1024L * 1024L);
    }

    public static StagingBuffer create(final long size) {
        return new DSAStagingBuffer(size);
    }

    /**
     * Attempts to free space in the ring by reclaiming regions that were already uploaded. Upstream polled GL fence
     * objects here; in the per-frame upload model every staged region is uploaded (and thereby released) by
     * {@link #copy(GpuBuffer, long)} within the same frame, so the frame boundary itself is the reclaim point.
     */
    public abstract void updateFencedAreas();

    /**
     * Queues the specified data to be written to the staging buffer for a future copy.
     *
     * @param size The size of the region to allocate
     * @return The offset into {@link #data()} the region can be written at
     */
    public abstract long reserve(final long size);

    /**
     * Copies the current region of the buffer into the specified buffer.
     *
     * @param buffer The buffer to copy into
     * @param offset The offset into the buffer to copy at
     */
    public abstract void copy(final GpuBuffer buffer, final long offset);

    /**
     * @return The CPU-side staging ring. Offsets returned by {@link #reserve(long)} index into this buffer.
     */
    public abstract java.nio.ByteBuffer data();

    /**
     * @return The total size of the buffer
     */
    public abstract long getSize();

    /**
     * @return The size of the used portion of the buffer
     */
    public abstract long getUsedSize();

    /** Releases the staging resources. Kept under the upstream name; also invoked by {@link #close()}. */
    public abstract void free();

    @Override
    public void close() {
        this.free();
    }
}
