package dev.ryanhcode.sable.sublevel.render.dispatcher;

import dev.ryanhcode.sable.sublevel.render.fancy.FancySubLevelShaderProcessor;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntMaps;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.client.resources.model.geometry.BakedQuad;

/**
 * 26.3 port of the upstream {@code SubLevelTextureCache}.
 * <p>
 * The CPU side — mapping each distinct quad UV packing to a small integer sprite id — is unchanged (26.3's
 * {@link BakedQuad} stores {@code packedUV} longs instead of a float array, so the key is built from those).
 * <p>
 * <b>Degraded:</b> the GPU side is gone. Upstream uploaded the sprite UV rectangles into a Veil
 * {@code DynamicShaderBlock} and bound it as the {@code SableSprites} uniform block of the dynamically compiled
 * sub-level shaders (sized by the {@link FancySubLevelShaderProcessor#BUFFER_SIZE} definition). 26.3 pipelines are
 * pre-compiled and cannot accept a dynamic uniform block, so {@link #flush()} and {@link #bind()} are no-ops and
 * the id mapping exists only to keep the compiled-section API intact.
 */
public class SubLevelTextureCache {

    private final Object2IntMap<PackedTexture> textures = Object2IntMaps.synchronize(new Object2IntOpenHashMap<>());

    public int getTextureId(final BakedQuad quad) {
        return this.textures.computeIfAbsent(
            new PackedTexture(quad.packedUV(0), quad.packedUV(1), quad.packedUV(2), quad.packedUV(3)),
            texture -> this.textures.size()
        );
    }

    /** No-op in 26.3: there is no dynamic uniform block to upload the sprite rectangles into. */
    public void flush() {
    }

    /** No-op in 26.3: there is no shader program to bind the {@code SableSprites} block to. */
    public void bind() {
    }

    public void free() {
        this.textures.clear();
    }

    private record PackedTexture(long uv0, long uv1, long uv2, long uv3) {
    }
}
