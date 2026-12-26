package dev.ryanhcode.sable.render.water_occlusion;

import dev.ryanhcode.sable.render.region.SimpleCulledRenderRegion;
import dev.ryanhcode.sable.sublevel.water_occlusion.WaterOcclusionContainer;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.util.Collection;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * 26.3 port: the upstream depth-peel framebuffer pass depended on Veil (AdvancedFbo +
 * ShaderPreProcessor injecting samplers into rendertype_translucent), neither of which exists on
 * this port. Occlusion therefore resolves on the CPU through {@link WaterOcclusionContainer#isOccluded}
 * (camera/entity/particle checks in the mixins), while this manager keeps region meshes in sync for
 * future GPU passes and debug rendering.
 */
@ApiStatus.Internal
public class WaterOcclusionRenderer {
    private final Set<SimpleCulledRenderRegion> regions = new ObjectOpenHashSet<>();
    private Level level;

    private static boolean isEnabled = false;

    public static boolean isEnabled() {
        return isEnabled;
    }

    public static void setIsEnabled(boolean isEnabled) {
        WaterOcclusionRenderer.isEnabled = isEnabled;
    }

    @Nullable
    @ApiStatus.Internal
    public SimpleCulledRenderRegion addRegion(Collection<BlockPos> blocks) {
        if (blocks.isEmpty()) {
            return null;
        }
        SimpleCulledRenderRegion region = new WaterOcclusionRenderRegion(blocks);
        this.regions.add(region);
        return region;
    }

    public void removeRegion(SimpleCulledRenderRegion region) {
        if (region == null) {
            return;
        }
        region.free();
        this.regions.remove(region);
    }

    public void update() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != this.level) {
            this.level = minecraft.level;
            this.regions.forEach(SimpleCulledRenderRegion::free);
            this.regions.clear();
        }
        WaterOcclusionRenderer.isEnabled = minecraft.level != null
            && WaterOcclusionContainer.getContainer(minecraft.level) != null;
    }

    public boolean isOccluded(org.joml.Vector3dc position) {
        Minecraft minecraft = Minecraft.getInstance();
        WaterOcclusionContainer<?> container = this.level == null ? null : WaterOcclusionContainer.getContainer(this.level);
        return container != null && container.isOccluded(new net.minecraft.world.phys.Vec3(position.x(), position.y(), position.z()));
    }
}
