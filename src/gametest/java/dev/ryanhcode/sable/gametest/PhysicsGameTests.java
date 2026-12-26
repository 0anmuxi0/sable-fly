package dev.ryanhcode.sable.gametest;

import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertPosException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import static dev.ryanhcode.sable.gametest.SableTestHelper.absoluteDirection;
import static dev.ryanhcode.sable.gametest.SableTestHelper.absolutePosition;
import static dev.ryanhcode.sable.gametest.SableTestHelper.isInBounds;
import static dev.ryanhcode.sable.gametest.SableTestHelper.localPosition;
import static dev.ryanhcode.sable.gametest.SableTestHelper.spawnSingleBlockSubLevel;

/**
 * Port of upstream Sable's {@code PhysicsTest} (NeoForge gametest) to Fabric.
 * These are the behavioural contracts the official build ships with.
 */
public final class PhysicsGameTests {

    @GameTest(structure = "sable-gametest:continuouscollision", maxTicks = 300)
    public void testContinuousCollision(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container == null) {
            helper.fail("Sub-level container not found in level");
            return;
        }

        final SubLevelPhysicsSystem physicsSystem = container.physicsSystem();
        if (physicsSystem == null) {
            helper.fail("Sub-level container does not have physics");
            return;
        }

        final ServerSubLevel subLevel = spawnSingleBlockSubLevel(container, absolutePosition(helper, new Vector3d(2.5, 4, 1.5)), Blocks.GLASS.defaultBlockState());
        final RigidBodyHandle handle = physicsSystem.getPhysicsHandle(subLevel);
        final Vector3d impulse = absoluteDirection(helper, new Vector3d(0, 10, 20));

        helper.startSequence()
                .thenExecuteAfter(10, () -> handle.applyLinearImpulse(impulse))
                .thenExecuteFor(40, () -> {
                    final Vector3d globalPos = subLevel.logicalPose().position();
                    final Vector3d localPos = localPosition(helper, globalPos);
                    if (localPos.z >= 9 || !isInBounds(helper, globalPos)) {
                        helper.fail(Component.literal("Sub-level passed through wall"), BlockPos.containing(localPos.x, localPos.y, localPos.z));
                    }
                }).thenSucceed();
    }

    @GameTest(structure = "sable-gametest:gravity", maxTicks = 200)
    public void testGravity(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container == null) {
            helper.fail("Sub-level container not found in level");
            return;
        }

        final SubLevelPhysicsSystem physicsSystem = container.physicsSystem();
        if (physicsSystem == null) {
            helper.fail("Sub-level container does not have physics");
            return;
        }

        final Vector3dc spawnPos = absolutePosition(helper, new Vector3d(2.5, 12, 2.5));
        final ServerSubLevel subLevel = spawnSingleBlockSubLevel(container, spawnPos, Blocks.DIAMOND_BLOCK.defaultBlockState());

        helper.runAfterDelay(20, () -> {
            if (subLevel.isRemoved()) {
                helper.fail("Sub-level was removed");
                return;
            }

            final Vector3dc gravity = DimensionPhysicsData.getGravity(helper.getLevel(), spawnPos);
            final RigidBodyHandle handle = physicsSystem.getPhysicsHandle(subLevel);
            final Vector3dc linearVelocity = handle.getLinearVelocity(new Vector3d());

            // Rapier integrates gravity in solver steps, then applies implicit linear damping.
            final int steps = physicsSystem.getConfig().substepsPerTick;
            final int iterations = physicsSystem.getConfig().solverIterations;
            final double dt = 0.05 / steps;
            final double damping = 1.0 / (1.0 + DimensionPhysicsData.getUniversalDrag(level) * dt);
            final Vector3d expectedVelocity = new Vector3d();
            final Vector3d expectedDelta = new Vector3d();
            for (int step = 0; step < 20 * steps; step++) {
                for (int i = 0; i < iterations; i++) {
                    expectedVelocity.fma(dt / iterations, gravity);
                    expectedDelta.fma(dt / iterations, expectedVelocity);
                }
                expectedVelocity.mul(damping);
            }
            if (!expectedVelocity.equals(linearVelocity, 1e-2)) {
                final Vector3d localPos = localPosition(helper, spawnPos);
                helper.fail(Component.literal("Sub-level velocity didn't follow gravity: Delta: " + expectedVelocity.distance(linearVelocity)), BlockPos.containing(localPos.x, localPos.y, localPos.z));
                return;
            }

            final Vector3d delta = subLevel.logicalPose().position().sub(spawnPos, new Vector3d());

            if (!expectedDelta.equals(delta, 1e-2)) {
                final Vector3d localPos = localPosition(helper, spawnPos);
                helper.fail(Component.literal("Expected displacement " + expectedDelta + ", got " + delta + ", error " + expectedDelta.distance(delta)), BlockPos.containing(localPos.x, localPos.y, localPos.z));
            }

            helper.succeed();
        });
    }

    @GameTest(structure = "sable-gametest:snag", maxTicks = 400)
    public void testSnag(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container == null) {
            helper.fail("Sub-level container not found in level");
            return;
        }

        final SubLevelPhysicsSystem physicsSystem = container.physicsSystem();
        if (physicsSystem == null) {
            helper.fail("Sub-level container does not have physics");
            return;
        }

        final Vector3dc spawnPos = absolutePosition(helper, new Vector3d(13, 3.5, 3.5));
        final ServerSubLevel subLevel = spawnSingleBlockSubLevel(container, spawnPos, Blocks.DIAMOND_BLOCK.defaultBlockState());
        final RigidBodyHandle handle = physicsSystem.getPhysicsHandle(subLevel);
        final Vector3d impulse = absoluteDirection(helper, new Vector3d(-60, 0, 0));

        helper.startSequence()
                .thenExecuteAfter(10, () -> handle.applyLinearImpulse(impulse))
                .thenExecuteFor(40, () -> {
                    final Vector3d globalPos = subLevel.logicalPose().position();
                    final Vector3d localPos = localPosition(helper, globalPos);
                    if (localPos.x <= 9 && isInBounds(helper, globalPos)) {
                        helper.succeed();
                    }
                }).thenFail(() -> {
                    final Vector3dc position = subLevel.logicalPose().position();
                    final BlockPos globalPos = BlockPos.containing(position.x(), position.y(), position.z());
                    return new GameTestAssertPosException(Component.literal("Sub-level got stuck"), globalPos, helper.relativePos(globalPos), (int) helper.getTick());
                });
    }
}
