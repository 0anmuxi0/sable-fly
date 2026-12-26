package dev.ryanhcode.sable.mixin.entity.entity_rendering.shadows;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.JOMLConversion;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.mixinhelpers.entity.entity_rendering.shadows.SubLevelEntityShadowRenderer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4d;
import org.joml.Vector3d;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;


/**
 * 26.3: shadows are extracted in EntityRenderer.finalizeRenderState into
 * EntityRenderState.shadowPieces (relative offsets + VoxelShape + alpha) and drawn later by
 * ShadowFeatureRenderer. This hook appends pieces for blocks belonging to intersecting sub-levels
 * by transforming the vanilla scan volume through each sub-level render pose.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @ModifyReturnValue(method = {"extractEntity"}, at = {@At("RETURN")})
    private static <T extends Entity> EntityRenderState sable$extractSubLevelShadows(EntityRenderState state, T entity, float partialTick) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || entity == null || state == null) {
            return state;
        }
        Level level = entity.level();
        float shadowRadius = state.shadowRadius;
        if (shadowRadius <= 0.0F || state.isInvisible) {
            return state;
        }
        List<EntityRenderState.ShadowPiece> pieces = state.shadowPieces;
        if (pieces == null) {
            return state;
        }

        Vec3 entityOrigin = entity.getPosition(partialTick);
        double strength = (1.0 - state.distanceToCameraSq / 256.0) * state.shadowRadius > 0.0F ? 0.5F : 0.0F;
        if (strength <= 0.0F && shadowRadius <= 0.0F) {
            return state;
        }

        float shadowHeight = Math.min(shadowRadius / 0.5F, shadowRadius) * 3.0F;
        BoundingBox3d bounds = new BoundingBox3d(
            entityOrigin.x - shadowRadius,
            entityOrigin.y - shadowHeight,
            entityOrigin.z - shadowRadius,
            entityOrigin.x + shadowRadius,
            entityOrigin.y + 0.2,
            entityOrigin.z + shadowRadius
        );

        MutableBlockPos pos = new MutableBlockPos();
        for (SubLevel subLevel : Sable.HELPER.getAllIntersecting(level, bounds)) {
            Pose3dc renderPose = ((ClientSubLevel)subLevel).renderPose();
            BoundingBox3d localBounds = new BoundingBox3d();
            bounds.transformInverse(renderPose, localBounds);

            int minY = Mth.floor(localBounds.minY);
            int maxY = Mth.floor(localBounds.maxY);
            for (int y = minY; y <= maxY; y++) {
                for (int x = Mth.floor(localBounds.minX); x <= Mth.floor(localBounds.maxX); x++) {
                    for (int z = Mth.floor(localBounds.minZ); z <= Mth.floor(localBounds.maxZ); z++) {
                        pos.set(x, y, z);
                        Level plotLevel = subLevel.getLevel();
                        var blockState = plotLevel.getBlockState(pos);
                        if (blockState.getRenderShape() == net.minecraft.world.level.block.RenderShape.INVISIBLE
                            || !blockState.isCollisionShapeFullBlock(plotLevel, pos)) {
                            continue;
                        }
                        VoxelShape shape = blockState.getShape(plotLevel, pos);
                        if (shape.isEmpty()) {
                            continue;
                        }

                        int brightness = plotLevel.getMaxLocalRawBrightness(pos);
                        if (brightness <= 3) {
                            continue;
                        }

                        Vector3d worldPosVec = renderPose.transformPosition(new Vector3d(x + 0.5, y + 0.5, z + 0.5), new Vector3d());
                        Vec3 worldPos = new Vec3(worldPosVec.x, worldPosVec.y, worldPosVec.z);
                        float alpha = Math.clamp((float)((entityOrigin.y - (y + 1)) * -0.5 * 0.5) * 2.0F, 0.0F, 1.0F);
                        alpha *= net.minecraft.client.renderer.Lightmap.getBrightness(plotLevel.dimensionType(), brightness);
                        if (alpha <= 0.0F) {
                            continue;
                        }

                        float relativeX = (float)(worldPos.x - state.x);
                        float relativeY = (float)(worldPos.y - state.y);
                        float relativeZ = (float)(worldPos.z - state.z);
                        pieces.add(new EntityRenderState.ShadowPiece(relativeX, relativeY, relativeZ, shape, alpha));
                    }
                }
            }
        }
        return state;
    }
}
