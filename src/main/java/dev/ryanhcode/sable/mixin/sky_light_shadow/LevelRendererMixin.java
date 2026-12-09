package dev.ryanhcode.sable.mixin.sky_light_shadow;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.ryanhcode.sable.render.sky_light_shadow.SableSkyLightShadows;
import dev.ryanhcode.sable.sublevel.render.SubLevelBatchedTerrainRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.3 port of the upstream {@code mixin/sky_light_shadow/LevelRendererMixin.java}.
 * <p>
 * Upstream (1.21.1 + Veil) hooked four points in {@code LevelRenderer}; the 26.3 terrain pipeline no longer has
 * hosts for two of them, and the shadow map itself is now driven from this mixin instead of a Veil stage event:
 * <ol>
 *   <li>{@code renderSectionLayer} + {@code ShaderInstance#apply} shadow-texture bind: <b>not portable</b>. 26.3
 *       ships pre-compiled {@code RenderPipeline}s; terrain draws take their uniforms from
 *       {@code RenderSystem.getDynamicUniforms()} and cannot accept an extra sampler. The depth texture stays
 *       exposed via {@link SableSkyLightShadows#getDepthTextureView()} for any consumer that can sample it.</li>
 *   <li>{@code CompiledSection#isEmpty} wrap: <b>not portable</b>. {@code CompiledSection} no longer exists; the
 *       26.3 shadow pass re-submits the batched sub-level draw lists directly, so there is no empty-section path
 *       to force.</li>
 *   <li>Entity suppression during the shadow pass: ported as a {@code submitEntities} guard.</li>
 *   <li>Particle suppression during the shadow pass: <b>not ported</b> — 26.3 submits particles before the shadow pass runs and the shadow pass never consumes the shared submit-node storage, so the guard has no observable effect.</li>
 * </ol>
 * In place of the removed {@code VeilRenderLevelStageEvent} host, this mixin also drives the shadow map itself:
 * the frame camera is published at {@code LevelRenderer#render} HEAD and the depth pass runs right after the
 * sub-level draw lists have been (re)built by {@code prepareChunkRenders}, before the main terrain pass.
 */
@Mixin(LevelRenderer.class)
public class LevelRendererMixin {

    /**
     * Publish the frame camera position to the shadow system, replacing the camera argument of the removed
     * Veil render-level stage event.
     */
    @Inject(method = "render", at = @At("HEAD"))
    private void sable$prepareSkyLightShadowFrame(
        final GraphicsResourceAllocator resourceAllocator,
        final boolean renderOutline,
        final CameraRenderState cameraState,
        final GpuBufferSlice terrainFog,
        final Vector4f fogColor,
        final boolean shouldRenderSky,
        final boolean consistentDepthRequired,
        final CallbackInfo ci
    ) {
        SableSkyLightShadows.prepareFrame(cameraState.pos.x, cameraState.pos.y, cameraState.pos.z);
    }

    /**
     * Render the sky-light shadow depth map from the sub-level draw lists that were just (re)built for this
     * frame, before the main terrain pass consumes the projection matrix again.
     */
    @Inject(method = "prepareChunkRenders", at = @At("TAIL"))
    private void sable$renderSkyLightShadowMap(final Matrix4fc modelViewMatrix, final boolean respectTranslucentOrder, final CallbackInfoReturnable<ChunkSectionsToRender> cir) {
        SableSkyLightShadows.renderShadowMap(SubLevelBatchedTerrainRenderer.getFrameGroups());
    }

    @Inject(method = "prepareChunkRendersIndirect", at = @At("TAIL"))
    private void sable$renderSkyLightShadowMapIndirect(final Matrix4fc modelViewMatrix, final boolean respectTranslucentOrder, final CallbackInfoReturnable<ChunkSectionsToRender> cir) {
        SableSkyLightShadows.renderShadowMap(SubLevelBatchedTerrainRenderer.getFrameGroups());
    }

    /**
     * Don't render entities if we're rendering the shadow map (upstream: {@code renderLevel} wrap of
     * {@code EntityRenderDispatcher#shouldRender}; 26.3 extracts entities before this point, so the guard moved
     * to the submission step).
     */
    @Inject(method = "submitEntities", at = @At("HEAD"), cancellable = true)
    private void sable$skipEntitiesDuringShadowMap(
        final PoseStack poseStack, final LevelRenderState levelRenderState, final SubmitNodeCollector output, final CallbackInfo ci
    ) {
        if (SableSkyLightShadows.renderingShadowMap()) {
            ci.cancel();
        }
    }

    /**
     * Particle suppression is intentionally not ported. Upstream wrapped
     * {@code ParticleEngine#render(LightTexture, Camera, float)}; in 26.3 particles are submitted from
     * {@code LevelRenderer#submitFeatures}, which runs <em>before</em> the shadow map is rendered (the depth pass
     * runs at the tail of {@code prepareChunkRenders}, after {@code submitFeatures} has already returned) and the
     * shadow pass uses its own {@code RenderPass} that never consumes the shared {@code SubmitNodeCollector}. The
     * upstream guard therefore has no observable effect here, so no equivalent injection is kept.
     */
}
