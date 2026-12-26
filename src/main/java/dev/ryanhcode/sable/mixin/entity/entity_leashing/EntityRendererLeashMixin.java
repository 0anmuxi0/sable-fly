package dev.ryanhcode.sable.mixin.entity.entity_leashing;

import dev.ryanhcode.sable.ActiveSableCompanion;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;

/**
 * 26.3: leash rendering is extracted into EntityRenderState.leashStates during finalizeRenderState
 * (offset relative to entity, world start/end positions). This hook projects the leash endpoints
 * between sub-level and parent world coordinate spaces so the rope spans correctly when the
 * leashed entity and/or its holder live in different levels.
 */
@Mixin(EntityRenderer.class)
public class EntityRendererLeashMixin {
    @Inject(method = {"finalizeRenderState"}, at = {@At("TAIL")})
    public <T extends Entity, S extends EntityRenderState> void sable$adjustLeashEndpoints(T entity, S state, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (state == null || state.leashStates == null || state.leashStates.isEmpty()) {
            return;
        }
        ActiveSableCompanion helper = Sable.HELPER;
        SubLevel entitySubLevel = helper.getContaining(entity);
        if (entitySubLevel == null) {
            return;
        }
        for (EntityRenderState.LeashState leashState : state.leashStates) {
            if (leashState == null) continue;
            leashState.offset = projectBetween(entitySubLevel, leashState.offset);
            leashState.start = projectBetween(entitySubLevel, leashState.start);
            leashState.end = projectBetween(entitySubLevel, leashState.end);
        }
    }

    private static Vec3 projectBetween(SubLevel subLevel, Vec3 worldPos) {
        Vector3d pos = new Vector3d(worldPos.x, worldPos.y, worldPos.z);
        subLevel.logicalPose().transformPositionInverse(pos);
        return new Vec3(pos.x, pos.y, pos.z);
    }
}
