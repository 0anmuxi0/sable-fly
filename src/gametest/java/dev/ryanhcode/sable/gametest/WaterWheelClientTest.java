package dev.ryanhcode.sable.gametest;

import com.zurrtum.create.AllBlocks;
import com.zurrtum.create.content.contraptions.ControlledContraptionEntity;
import com.zurrtum.create.content.contraptions.bearing.MechanicalBearingBlockEntity;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

/** Checks water-wheel visuals nested in rotating Create contraptions on a Sable structure. */
public final class WaterWheelClientTest implements FabricClientGameTest {
    private static final BlockPos BASE = new BlockPos(0, 157, 0);
    private static final int[] AXLES = {-2, 3};

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (var world = ctx.worldBuilder().create()) {
            var server = world.getServer();
            server.runCommand("gamemode spectator @a");
            server.runCommand("tp @a 0.5 161 -8 0 6");
            server.runCommand("time set noon");
            server.runCommand("weather clear");
            ctx.waitTicks(18);
            world.getConnection().waitForChunksDownload();
            server.runOnServer(s -> build(s.overworld()));
            ctx.runOnClient(mc -> {
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            });
            ctx.waitTicks(25);
            BlockPos anchor = server.computeOnServer(s -> SubLevelAssemblyHelper.assembleBlocks(s.overworld(), BASE,
                    BlockPos.betweenClosed(BASE.offset(-5, 0, -1), BASE.offset(5, 5, 1)),
                    new BoundingBox3i(-5, 157, -1, 5, 162, 1)).getPlot().getCenterBlock().immutable());
            ctx.waitTicks(50);
            int[] stationary = measure(ctx, "stationary");
            server.runOnServer(s -> {
                for (int x : AXLES) {
                    s.overworld().setBlockAndUpdate(anchor.offset(x, 3, 2), AllBlocks.CREATIVE_MOTOR.defaultBlockState()
                            .setValue(BlockStateProperties.FACING, Direction.NORTH));
                }
            });
            ctx.waitTicks(58);
            server.runOnServer(s -> {
                for (int x : AXLES) {
                    if (!(s.overworld().getBlockEntity(anchor.offset(x, 3, 1)) instanceof MechanicalBearingBlockEntity be)
                            || !be.isRunning() || be.getSpeed() == 0) {
                        throw new AssertionError("Bearing not turning at x=" + x);
                    }
                }
            });
            ctx.waitFor(mc -> {
                int count = 0;
                for (var entity : mc.level.entitiesForRendering()) {
                    if (entity instanceof ControlledContraptionEntity) count++;
                }
                return count == AXLES.length;
            }, 100);
            int[] turning = measure(ctx, "turning");
            for (int i = 0; i < AXLES.length; i++) {
                if (stationary[i] < 100 || turning[i] < stationary[i] * 0.6) {
                    throw new AssertionError("Wheel at x=" + AXLES[i] + " lost lighting: "
                            + stationary[i] + " stationary, " + turning[i] + " turning");
                }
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
        for (int x : AXLES) {
            level.setBlockAndUpdate(BASE.offset(x, 1, 1), Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(BASE.offset(x, 2, 1), Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(BASE.offset(x, 3, 1), AllBlocks.MECHANICAL_BEARING.defaultBlockState()
                    .setValue(BlockStateProperties.FACING, Direction.NORTH));
        }
        level.setBlockAndUpdate(BASE.offset(-2, 3, 0), AllBlocks.LARGE_WATER_WHEEL.defaultBlockState()
                .setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        level.setBlockAndUpdate(BASE.offset(3, 3, 0), AllBlocks.WATER_WHEEL.defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.NORTH));
    }

    private static int[] measure(ClientGameTestContext ctx, String phase) {
        Path screenshot = ctx.takeScreenshot("wheels-" + phase);
        try {
            BufferedImage image = ImageIO.read(screenshot.toFile());
            int h = image.getHeight();
            int mid = image.getWidth() / 2;
            // Count lit wood above the axles, excluding the support blocks and blue sky.
            return new int[] {
                    litWood(image, mid - h * 3 / 100, mid + h * 38 / 100, h * 39 / 100, h * 59 / 100),
                    litWood(image, mid - h / 3, mid - h * 14 / 100, h * 51 / 100, h * 59 / 100)
            };
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static int litWood(BufferedImage image, int startX, int endX, int startY, int endY) {
        int count = 0;
        for (int y = startY; y < endY; y++) {
            for (int x = Math.max(0, startX); x < Math.min(image.getWidth(), endX); x++) {
                int rgb = image.getRGB(x, y);
                int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
                if (r > 45 && r > g * 1.14 && g > b * 1.18) count++;
            }
        }
        // Normalize counts to the reference 854 by 480 framebuffer.
        return (int) (count * Math.pow(480.0 / image.getHeight(), 2));
    }
}
