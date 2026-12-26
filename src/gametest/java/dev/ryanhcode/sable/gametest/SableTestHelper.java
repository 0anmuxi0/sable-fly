package dev.ryanhcode.sable.gametest;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.CommonLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector2i;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.function.Consumer;

/**
 * Port of upstream Sable's NeoForge gametest helper (dev.ryanhcode.sable.neoforge.gametest.SableTestHelper)
 * to the Fabric Game Test API. Minecraft 26.x exposes the test origin through {@link GameTestHelper#absolutePos(BlockPos)}
 * instead of the 1.21.x {@code helper.testInfo} field, so the coordinate helpers are expressed through that.
 */
public final class SableTestHelper {

    private SableTestHelper() {
    }

    /** World-space corner of the test structure. */
    public static BlockPos origin(final GameTestHelper helper) {
        return helper.absolutePos(BlockPos.ZERO);
    }

    public static ServerSubLevel spawnSubLevel(final SubLevelContainer container, final Vector3dc pos, final Consumer<CommonLevelAccessor> setter) {
        final Pose3d pose = new Pose3d();
        pose.position().set(pos);

        final SubLevel subLevel = container.allocateNewSubLevel(pose);
        final LevelPlot plot = subLevel.getPlot();

        final ChunkPos center = plot.getCenterChunk();
        plot.newEmptyChunk(center);

        setter.accept(plot.getEmbeddedLevelAccessor());
        subLevel.updateLastPose();
        return (ServerSubLevel) subLevel;
    }

    public static ServerSubLevel spawnSingleBlockSubLevel(final SubLevelContainer container, final Vector3dc pos, final BlockState state) {
        return spawnSubLevel(container, pos, accessor -> accessor.setBlock(BlockPos.ZERO, state, 3));
    }

    // Use vanilla for the rotated test origin, including its half-block pivot.
    public static Vector3d absolutePosition(final GameTestHelper helper, final Vector3dc localPosition) {
        final Vec3 p = helper.absoluteVec(new Vec3(localPosition.x(), localPosition.y(), localPosition.z()));
        return new Vector3d(p.x, p.y, p.z);
    }

    public static Vector3d localPosition(final GameTestHelper helper, final Vector3dc globalPosition) {
        final Vector3d offset = new Vector3d(globalPosition).sub(absolutePosition(helper, new Vector3d()));
        return new Vector3d(offset.dot(absoluteDirection(helper, new Vector3d(1, 0, 0))), offset.y,
                offset.dot(absoluteDirection(helper, new Vector3d(0, 0, 1))));
    }

    public static Vector3d absoluteDirection(final GameTestHelper helper, final Vector3dc localDirection) {
        return absolutePosition(helper, localDirection).sub(absolutePosition(helper, new Vector3d()));
    }

    public static boolean isInBounds(final GameTestHelper helper, final Vector3dc globalPosition) {
        final AABB box = helper.getBounds();
        return box.contains(globalPosition.x(), globalPosition.y(), globalPosition.z());
    }

    public static void removeSubLevel(final SubLevelContainer container, final ServerSubLevel subLevel) {
        final LevelPlot plot = subLevel.getPlot();
        final Vector2i origin = container.getOrigin();
        container.removeSubLevel(plot.plotPos.x - origin.x, plot.plotPos.z - origin.y, SubLevelRemovalReason.REMOVED);
    }
}
