package dev.ryanhcode.sable.sublevel.render.fancy;

/**
 * 26.3 port of the upstream {@code FancySubLevelShaderProcessor}.
 * <p>
 * <b>Degraded to a stub.</b> Upstream implemented Veil's {@code ShaderPreProcessor} and used a GLSL AST parser
 * (glslprocessor) to rewrite the vanilla chunk shaders: it stripped their vertex inputs and prepended
 * {@code fancy_sublevel_vertex.glsl}, which unpacked the two packed ints per quad (position/light/texture id and
 * section/AO) into real vertex data. 26.3 ships <i>pre-compiled</i> {@code RenderPipeline}s — there is no runtime
 * shader-source compilation and therefore no host where shader sources could be rewritten or an extra sampler/uniform
 * block ({@code SableSprites}) injected. The packed-quad path consequently degrades to vanilla section meshing
 * (see {@link SubLevelMeshBuilder}); the {@code fancy_sublevel_vertex.glsl} include that this processor consumed is
 * no longer referenced and was removed from the resources.
 * <p>
 * The class is kept because {@link dev.ryanhcode.sable.sublevel.render.dispatcher.SubLevelTextureCache} still owns
 * the {@link #BUFFER_SIZE} definition this processor used to publish.
 */
public final class FancySubLevelShaderProcessor {

    /** Name of the sprite-cache size definition that used to be injected into the dynamic sub-level shaders. */
    public static final String BUFFER_SIZE = "SABLE_TEXTURE_CACHE_SIZE";

    private FancySubLevelShaderProcessor() {
    }
}
