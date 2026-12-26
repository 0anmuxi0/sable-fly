package dev.ryanhcode.sable.render.sky_light_shadow;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.ryanhcode.sable.sublevel.render.SubLevelBatchedTerrainRenderer;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

/**
 * 26.3 port of the upstream sky-light shadow system.
 * <p>
 * Upstream relied on Veil: an {@code AdvancedFbo} managed by Veil's framebuffer manager, a
 * {@code VeilRenderLevelStageEvent} hook, and a GLSL pre-processor that injected a shadow sampler into every
 * vanilla {@code rendertype_*} terrain shader. None of those exist on this port (Veil is cut, and 26.3 ships
 * pre-compiled {@code RenderPipeline}s instead of runtime-assembled {@code ShaderInstance}s).
 * <p>
 * What is rebuilt here with native 26.3 APIs:
 * <ol>
 *   <li>A depth-only {@link TextureTarget} ({@link GpuFormat#D32_FLOAT}) sized to the shadow volume.</li>
 *   <li>An orthographic "sun" projection looking straight down from {@link #SHADOW_VOLUME_SIZE} above the camera.</li>
 *   <li>A depth pass that re-submits the sub-level terrain draw lists already built by
 *       {@link SubLevelBatchedTerrainRenderer} for this frame, through the vanilla terrain pipelines, into the
 *       shadow target. Only the solid + cutout groups are drawn; translucent geometry does not block sky light.</li>
 *   <li>{@link #getDepthTextureView()} exposes the resulting depth texture so that any consumer can sample it.</li>
 * </ol>
 * The shader-sampling half ({@link SableDynamicSkyLightShadowPreProcessor}) has no host in 26.3 and is kept as
 * a documented stub; see that class for the technical reason.
 */
public final class SableSkyLightShadows {

    public static final float SHADOW_VOLUME_SIZE = 256f / 2f;

    /** Resolution of the shadow depth map. Matches the volume so one texel == one block. */
    private static final int SHADOW_MAP_SIZE = (int) (SHADOW_VOLUME_SIZE * 2f);

    private static final Matrix4f PROJECTION_MAT = new Matrix4f();
    private static final Vector3d SHADOW_CAMERA_POSITION = new Vector3d();
    private static final Quaternionf SHADOW_CAMERA_ORIENTATION = new Quaternionf();
    private static final Matrix4f SHADOW_MODEL_VIEW = new Matrix4f();

    private static boolean isRenderingShadowMap = false;
    private static boolean isEnabled = false;
    private static boolean projectThisFrame = false;
    private static @Nullable TextureTarget shadowTarget;
    private static @Nullable ProjectionMatrixBuffer projectionBuffer;
    private static @Nullable GpuSampler depthSampler;

    private SableSkyLightShadows() {
    }

    public static boolean isEnabled() {
        return isEnabled;
    }

    public static void setIsEnabled(final boolean enabled) {
        if (isEnabled == enabled) {
            return;
        }
        isEnabled = enabled;
        if (!enabled) {
            free();
        }
    }

    /**
     * Called by the sub-level terrain builder once per frame, before the main pass, with the shadow camera
     * position so that the depth pass can reuse the draw lists that were built for the regular camera.
     */
    public static void prepareFrame(final double cameraX, final double cameraY, final double cameraZ) {
        if (!isEnabled) {
            projectThisFrame = false;
            return;
        }

        final Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            projectThisFrame = false;
            return;
        }

        SHADOW_CAMERA_POSITION.set(Math.floor(cameraX), cameraY + SHADOW_VOLUME_SIZE / 2.0, Math.floor(cameraZ));
        projectThisFrame = true;
    }

    /**
     * Renders the sub-level depth map. Must be called on the render thread, before the main terrain pass.
     *
     * @param groups The sub-level draw lists built for this frame by {@link SubLevelBatchedTerrainRenderer#build}.
     */
    public static void renderShadowMap(final Iterable<ChunkSectionsToRender> groups) {
        if (!isEnabled || !projectThisFrame || isRenderingShadowMap) {
            return;
        }

        final TextureTarget target = getOrCreateTarget();
        if (target == null || target.getDepthTextureView() == null) {
            return;
        }

        final TextureManager textureManager = Minecraft.getInstance().getTextureManager();
        final AbstractTexture blockAtlas = textureManager.getTexture(TextureAtlas.LOCATION_BLOCKS);
        final GpuTextureView atlasView = blockAtlas == null ? null : blockAtlas.getTextureView();
        if (atlasView == null) {
            return;
        }

        // Orthographic projection covering [-S, S] in X/Z and [0.5, S] looking straight down.
        PROJECTION_MAT.identity().ortho(-SHADOW_VOLUME_SIZE, SHADOW_VOLUME_SIZE, -SHADOW_VOLUME_SIZE, SHADOW_VOLUME_SIZE, 0.5f, SHADOW_VOLUME_SIZE);
        SHADOW_CAMERA_ORIENTATION.identity().rotateX((float) (Math.PI / 2));

        // Model-view: vanilla expects camera-relative coordinates, so offset by the shadow camera position.
        SHADOW_MODEL_VIEW.identity()
                .rotation(SHADOW_CAMERA_ORIENTATION)
                .translate((float) -SHADOW_CAMERA_POSITION.x, (float) -SHADOW_CAMERA_POSITION.y, (float) -SHADOW_CAMERA_POSITION.z);

        final ProjectionMatrixBuffer projection = getOrCreateProjectionBuffer();
        final GpuBufferSlice projectionSlice = projection.getBuffer(PROJECTION_MAT);

        // Backup the vanilla projection so the main pass is unaffected.
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(projectionSlice, ProjectionType.ORTHOGRAPHIC);

        isRenderingShadowMap = true;
        try {
            final GpuTextureView depthView = target.getDepthTextureView();
            final GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);

            // Depth-only render pass: 26.3 has no color attachment here, so the descriptor is built explicitly.
            final RenderPassDescriptor descriptor = RenderPassDescriptor.builder(() -> "Sable sky light shadow")
                    .withDepthAttachment(depthView, OptionalDouble.of(1.0))
                    .build();
            try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor)) {
                RenderSystem.bindDefaultUniforms(renderPass);
                for (final ChunkSectionsToRender group : groups) {
                    // Only the OPAQUE group (SOLID + CUTOUT) casts sky-light shadows; translucent geometry does not.
                    group.renderGroup(ChunkSectionLayerGroup.OPAQUE, renderPass, sampler, atlasView, false);
                }
            }
        } finally {
            isRenderingShadowMap = false;
            RenderSystem.restoreProjectionMatrix();
        }
    }

    /**
     * @return The depth texture of the shadow map, or {@code null} if disabled or not yet rendered.
     */
    public static @Nullable GpuTextureView getDepthTextureView() {
        final TextureTarget target = shadowTarget;
        return target == null ? null : target.getDepthTextureView();
    }

    public static @Nullable GpuSampler getDepthSampler() {
        if (depthSampler == null) {
            depthSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        }
        return depthSampler;
    }

    /**
     * @return The world-space origin of the shadow camera for this frame. {@code x}/{@code z} are floored so the
     * shadow map does not swim as the player moves.
     */
    public static Vector3d getShadowCameraPosition() {
        return SHADOW_CAMERA_POSITION;
    }

    public static boolean renderingShadowMap() {
        return isRenderingShadowMap;
    }

    public static boolean isProjectingThisFrame() {
        return projectThisFrame;
    }

    private static @Nullable TextureTarget getOrCreateTarget() {
        if (shadowTarget == null) {
            try {
                shadowTarget = new TextureTarget("Sable sky light shadow", SHADOW_MAP_SIZE, SHADOW_MAP_SIZE, null, GpuFormat.D32_FLOAT);
            } catch (final RuntimeException e) {
                // Device may not support a depth-only target of this size; disable rather than crash.
                isEnabled = false;
                return null;
            }
        }
        return shadowTarget;
    }

    private static ProjectionMatrixBuffer getOrCreateProjectionBuffer() {
        if (projectionBuffer == null) {
            projectionBuffer = new ProjectionMatrixBuffer("sable sky light shadow");
        }
        return projectionBuffer;
    }

    /** Releases the GPU resources. Called when the feature is disabled or the client shuts down. */
    public static void free() {
        if (shadowTarget != null) {
            shadowTarget.destroyBuffers();
            shadowTarget = null;
        }
        if (projectionBuffer != null) {
            projectionBuffer.close();
            projectionBuffer = null;
        }
        depthSampler = null;
        projectThisFrame = false;
    }
}
