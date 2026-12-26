package dev.ryanhcode.sable.gametest;

import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertPosException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3i;
import org.joml.Vector3ic;

import java.util.ArrayList;
import java.util.List;

/**
 * Port of upstream Sable's {@code AssemblyTest.testBrittleBreaking}.
 * Assembles the brittlebreak structure into a sub-level and validates that every block
 * survives the round trip from world -> plot. This is the contract Create schematics,
 * contraptions and drills depend on.
 *
 * <p>26.x note: {@link GameTestHelper#absolutePos(BlockPos)} already points at the structure's
 * minimum corner, so the 1.21.x {@code (0,1,0)..(2,3,2)} offsets used upstream become
 * {@code (0,0,0)..(2,2,2)} here.
 */
public final class AssemblyGameTests {

    @GameTest(structure = "sable-gametest:brittlebreak", maxTicks = 200)
    public void testBrittleBreaking(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container == null) {
            helper.fail("Sub-level container not found in level");
            return;
        }

        final SubLevelPhysicsSystem physicsSystem = container.physicsSystem();

        final BlockPos min = helper.absolutePos(new BlockPos(0, 0, 0));
        final BlockPos max = helper.absolutePos(new BlockPos(2, 2, 2));
        final BoundingBox3i bounds = new BoundingBox3i(
                min.getX(), min.getY(), min.getZ(),
                max.getX(), max.getY(), max.getZ()
        );

        final List<BlockState> expectedStates = new ArrayList<>(bounds.volume());
        for (final BlockPos pos : BlockPos.betweenClosed(min, max)) {
            expectedStates.add(level.getBlockState(pos));
        }

        final ServerSubLevel subLevel = SubLevelAssemblyHelper.assembleBlocks(level, min, BlockPos.betweenClosed(min, max), bounds);
        physicsSystem.getPipeline().teleport(subLevel,
                new Vector3d(min.getX() + (1 + max.getX() - min.getX()) / 2.0,
                        min.getY() + (1 + max.getY() - min.getY()) / 2.0,
                        min.getZ() + (1 + max.getZ() - min.getZ()) / 2.0),
                new Quaterniond());

        helper.runAtTickTime(10, () -> {
            final Level plot = subLevel.getLevel();
            final BoundingBox3ic subLevelBounds = subLevel.getPlot().getBoundingBox();
            final Vector3ic actualSize = subLevelBounds.size(new Vector3i());
            final Vector3ic expectedSize = bounds.size(new Vector3i());
            if (!actualSize.equals(expectedSize)) {
                helper.fail("Expected %dx%dx%d region, got %dx%dx%d".formatted(
                        expectedSize.x(), expectedSize.y(), expectedSize.z(),
                        actualSize.x(), actualSize.y(), actualSize.z()));
                return;
            }

            int i = 0;
            for (final BlockPos pos : BlockPos.betweenClosed(subLevelBounds.minX(),
                    subLevelBounds.minY(),
                    subLevelBounds.minZ(),
                    subLevelBounds.maxX(),
                    subLevelBounds.maxY(),
                    subLevelBounds.maxZ())) {
                final BlockState expected = expectedStates.get(i);
                final BlockState actual = plot.getBlockState(pos);
                if (!actual.equals(expected)) {
                    throw new GameTestAssertPosException(
                            Component.literal("Expected " + expected + ", got " + actual),
                            pos, pos, (int) helper.getTick());
                }
                i++;
            }
            helper.succeed();
        });
    }
}
