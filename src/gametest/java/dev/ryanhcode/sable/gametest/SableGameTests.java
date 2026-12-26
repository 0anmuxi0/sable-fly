package dev.ryanhcode.sable.gametest;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3d;

/**
 * Boot / lifecycle contracts. These are the canaries: if the mod fails to initialize,
 * mixins fail to apply, or sub-level allocation regresses, they fail before any gameplay test.
 */
public final class SableGameTests {

    @GameTest
    public void serverBootsWithSable(final GameTestHelper helper) {
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(helper.getLevel());
        if (container == null) {
            helper.fail("SubLevelContainer was not attached to the server level - sable did not initialize");
            return;
        }
        if (container.physicsSystem() == null) {
            helper.fail("Sub-level container has no physics system");
            return;
        }
        if (Sable.HELPER == null) {
            helper.fail("ActiveSableCompanion was not initialized");
            return;
        }
        helper.succeed();
    }

    @GameTest
    public void subLevelLifecycle(final GameTestHelper helper) {
        final ServerSubLevelContainer container = SubLevelContainer.getContainer(helper.getLevel());
        if (container == null) {
            helper.fail("Sub-level container not found");
            return;
        }

        final BlockPos origin = SableTestHelper.origin(helper);
        final ServerSubLevel subLevel = SableTestHelper.spawnSingleBlockSubLevel(
                container,
                new Vector3d(origin.getX() + 2.5, origin.getY() + 4.0, origin.getZ() + 2.5),
                Blocks.STONE.defaultBlockState());

        if (subLevel.getPlot().getEmbeddedLevelAccessor().environmentAttributes() != helper.getLevel().environmentAttributes()) {
            helper.fail("Embedded plot did not delegate environment access to its level");
            return;
        }

        if (subLevel.getPlot().getEmbeddedLevelAccessor().getBlockState(BlockPos.ZERO).isAir()) {
            helper.fail("Sub-level plot did not receive the source block");
            return;
        }

        if (!container.getAllSubLevels().contains(subLevel)) {
            helper.fail("Sub-level was not registered with the container");
            return;
        }

        boolean found = false;
        for (final var candidate : container.queryIntersecting(new BoundingBox3d(subLevel.boundingBox()))) {
            if (candidate == subLevel) {
                found = true;
                break;
            }
        }
        if (!found) {
            helper.fail("Sub-level not found by spatial query");
            return;
        }

        SableTestHelper.removeSubLevel(container, subLevel);
        helper.succeed();
    }

    @GameTest(structure = "sable-gametest:brittlebreak", maxTicks = 100)
    public void structureTemplateLoaded(final GameTestHelper helper) {
        final BlockPos origin = SableTestHelper.origin(helper);
        int nonAir = 0;
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 3; x++) {
                for (int z = 0; z < 3; z++) {
                    if (!helper.getLevel().getBlockState(origin.offset(x, y, z)).isAir()) {
                        nonAir++;
                    }
                }
            }
        }
        if (!helper.getLevel().getBlockState(origin).is(Blocks.STONE)) {
            helper.fail("Expected stone at the structure origin, the .snbt templates are not loading");
            return;
        }
        // brittlebreak contains one air state inside the 3x3x3 template (an intentional gap),
        // so require "mostly filled" rather than an exact 27.
        if (nonAir < 20) {
            helper.fail("Structure template did not place its blocks (nonAir=" + nonAir + ")");
            return;
        }
        helper.succeed();
    }
    @GameTest
    public void commandsRegistered(final GameTestHelper helper) {
        final var root = helper.getLevel().getServer().getCommands().suggestionBox().dumpReport().getAsJsonObject();
        final var sable = root.getAsJsonObject("children").getAsJsonObject("sable");
        if (sable == null) {
            helper.fail("/sable command is not registered");
            return;
        }
        for (final String sub : new String[]{"paused", "info", "forceload", "physics", "spawn", "assemble", "storage", "debug", "engage_gizmo"}) {
            if (!sable.getAsJsonObject("children").has(sub)) {
                helper.fail("/sable " + sub + " is not registered");
                return;
            }
        }
        helper.succeed();
    }
}
