package dev.ryanhcode.sable.gametest;

import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Optional real-client lighting regression, run with {@code ./gradlew -PclientTests runClientGameTest}.
 * The world is fresh and disposable. A blackstone roof shades a physical platform, its two
 * supports and a normal-world oak column. A local glowstone validates block light in the shade;
 * removing it must darken the platform again, and removing the roof must restore daylight.
 * Screenshot sample positions are expressed at 854x480 and scaled to the actual framebuffer.
 */
public final class StructureLightClientTest implements FabricClientGameTest {
    private static final BlockPos BASE = new BlockPos(0, 157, 0);
    private static final int[] SUPPORT_X = {-2, 3};
    private static final int REFERENCE_WIDTH = 854;
    private static final int REFERENCE_HEIGHT = 480;
    private static final int[] LEFT_SUPPORT = {270, 260};
    private static final int[] RIGHT_SUPPORT = {540, 260};
    private static final int[] PHYSICAL_BASE = {425, 380};
    private static final int[] CONTROL_COLUMN = {420, 272};
    private static final int[][] STATIC_POINTS = {LEFT_SUPPORT, RIGHT_SUPPORT, PHYSICAL_BASE};
    private static final int[][] CONTROL_POINT = {CONTROL_COLUMN};

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (var world = ctx.worldBuilder().create()) {
            var server = world.getServer();
            server.runCommand("gamemode spectator @a");
            server.runCommand("tp @a 0.5 159 -5 0 6");
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            world.getClientLevel().waitForChunksDownload();
            server.runOnServer(s -> build(s.overworld()));
            hideHud(ctx);
            ctx.waitTicks(25);
            BlockPos anchor = server.computeOnServer(s -> {
                ServerLevel level = s.overworld();
                var subLevel = SubLevelAssemblyHelper.assembleBlocks(level, BASE,
                        BlockPos.betweenClosed(BASE.offset(-5, 0, -1), BASE.offset(5, 5, 1)),
                        new BoundingBox3i(-5, 157, -1, 5, 162, 1));
                subLevel.updateLastPose();
                return subLevel.getPlot().getCenterBlock().immutable();
            });
            ctx.waitTicks(50);

            Path daylightShot = ctx.takeScreenshot("structure-light-day");
            double[] daylightStatic = brightness(daylightShot, STATIC_POINTS);
            double daylightControl = brightness(daylightShot, CONTROL_POINT)[0];
            requireAbove("daylight physical base or static support", min(daylightStatic), 25.0);
            requireAbove("daylight normal-world control column", daylightControl, 35.0);

            server.runCommand("fill -20 166 -20 20 166 20 minecraft:blackstone");
            ctx.waitTicks(50);
            Path roofShot = ctx.takeScreenshot("structure-light-roof");
            double[] roofStatic = brightness(roofShot, STATIC_POINTS);
            double roofControl = brightness(roofShot, CONTROL_POINT)[0];
            requireBelow("ordinary oak column shaded by blackstone roof", roofControl, daylightControl * 0.50);
            for (int i = 0; i < STATIC_POINTS.length; i++) {
                requireBelow(staticName(i) + " shaded by blackstone roof", roofStatic[i], daylightStatic[i] * 0.60);
            }

            server.runOnServer(s -> {
                if (!s.overworld().setBlockAndUpdate(anchor.offset(0, 1, 0), Blocks.GLOWSTONE.defaultBlockState())) {
                    throw new AssertionError("Could not place the glowstone inside the physical structure");
                }
            });
            ctx.waitTicks(50);
            double[] lampStatic = brightness(ctx.takeScreenshot("structure-light-lamp"), STATIC_POINTS);
            for (int i = 0; i < STATIC_POINTS.length; i++) {
                requireAbove(staticName(i) + " lit by an internal glowstone under the roof", lampStatic[i], roofStatic[i] * 1.25);
                requireAbove(staticName(i) + " internal-light visibility threshold", lampStatic[i], 25.0);
            }

            server.runOnServer(s -> {
                if (!s.overworld().setBlockAndUpdate(anchor.offset(0, 1, 0), Blocks.AIR.defaultBlockState())) {
                    throw new AssertionError("Could not remove the test glowstone");
                }
            });
            ctx.waitTicks(50);
            double[] lampOffStatic = brightness(ctx.takeScreenshot("structure-light-lamp-off"), STATIC_POINTS);
            for (int i = 0; i < STATIC_POINTS.length; i++) {
                requireBelow(staticName(i) + " after removing the only local light source",
                        lampOffStatic[i], daylightStatic[i] * 0.60);
            }

            server.runCommand("fill -20 166 -20 20 166 20 minecraft:air");
            ctx.waitTicks(50);
            Path openShot = ctx.takeScreenshot("structure-light-open");
            double[] openStatic = brightness(openShot, STATIC_POINTS);
            for (int i = 0; i < STATIC_POINTS.length; i++) {
                requireAbove(staticName(i) + " after removing the roof", openStatic[i], daylightStatic[i] * 0.75);
            }
        }
    }

    private static void build(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(BASE.offset(-12, -1, -8), BASE.offset(12, -1, 8))) {
            level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        }
        for (BlockPos p : BlockPos.betweenClosed(BASE.offset(-5, 0, -1), BASE.offset(5, 0, 1))) {
            level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        }
        for (int x : SUPPORT_X) {
            level.setBlockAndUpdate(BASE.offset(x, 1, 1), Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(BASE.offset(x, 2, 1), Blocks.OAK_PLANKS.defaultBlockState());
        }
        for (int y = 157; y <= 160; y++) {
            level.setBlockAndUpdate(new BlockPos(0, y, 3), Blocks.OAK_PLANKS.defaultBlockState());
        }
    }

    private static void hideHud(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.options.hideGui = true);
    }

    private static double[] brightness(Path screenshot, int[][] referencePoints) {
        try {
            BufferedImage image = ImageIO.read(screenshot.toFile());
            double[] result = new double[referencePoints.length];
            int radius = Math.max(3, (int) Math.round(image.getWidth() / 170.0));
            for (int i = 0; i < referencePoints.length; i++) {
                int cx = (int) Math.round(referencePoints[i][0] * image.getWidth() / (double) REFERENCE_WIDTH);
                int cy = (int) Math.round(referencePoints[i][1] * image.getHeight() / (double) REFERENCE_HEIGHT);
                long sum = 0;
                int count = 0;
                for (int y = Math.max(0, cy - radius); y <= Math.min(image.getHeight() - 1, cy + radius); y++) {
                    for (int x = Math.max(0, cx - radius); x <= Math.min(image.getWidth() - 1, cx + radius); x++) {
                        int rgb = image.getRGB(x, y);
                        sum += ((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255);
                        count += 3;
                    }
                }
                result[i] = sum / (double) count;
            }
            return result;
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static String staticName(int index) {
        return switch (index) {
            case 0 -> "left physical support";
            case 1 -> "right physical support";
            default -> "physical platform";
        };
    }

    private static double min(double[] values) {
        double min = Double.POSITIVE_INFINITY;
        for (double value : values) min = Math.min(min, value);
        return min;
    }

    private static void requireAbove(String subject, double actual, double minimum) {
        if (!(actual > minimum)) {
            throw new AssertionError(subject + " brightness " + format(actual) + ", expected above " + format(minimum));
        }
    }

    private static void requireBelow(String subject, double actual, double maximum) {
        if (!(actual < maximum)) {
            throw new AssertionError(subject + " brightness " + format(actual) + ", expected below " + format(maximum));
        }
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
