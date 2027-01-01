package dev.ryanhcode.sable.gametest;

import com.zurrtum.create.AllBlocks;
import com.zurrtum.create.content.contraptions.ContraptionCollider;
import com.zurrtum.create.content.contraptions.ControlledContraptionEntity;
import com.zurrtum.create.content.contraptions.bearing.BearingContraption;
import com.zurrtum.create.content.contraptions.bearing.MechanicalBearingBlockEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.KinematicContraption;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.compatibility.create.ContraptionTransforms;
import dev.ryanhcode.sable.gametest.mixin.ContraptionColliderInvoker;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

public final class ContraptionGameTests {
    private static final BlockPos ARM = new BlockPos(2, 0, 0);

    private static ControlledContraptionEntity bearing(ServerLevel level, ServerSubLevel parent) {
        BlockPos center = parent.getPlot().getCenterBlock();
        BlockPos anchor = center.above(2);
        parent.logicalPose().rotationPoint().set(center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5);
        parent.logicalPose().orientation().rotationY(Math.PI / 2);
        parent.updateLastPose();

        var controller = new MechanicalBearingBlockEntity(anchor.below(), AllBlocks.MECHANICAL_BEARING.defaultBlockState());
        var structure = new BearingContraption(false, Direction.UP);
        structure.anchor = anchor;
        structure.bounds = new AABB(-2, 0, -2, 3, 1, 3);
        structure.getBlocks().put(ARM, new StructureTemplate.StructureBlockInfo(ARM, Blocks.STONE.defaultBlockState(), null));
        var entity = ControlledContraptionEntity.create(level, controller, structure);
        entity.setPos(Vec3.atLowerCornerOf(anchor));
        entity.angle = 90;
        return entity;
    }

    private static void near(GameTestHelper helper, String label, Vec3 expected, Vec3 actual, double tolerance) {
        if (!(expected.distanceTo(actual) <= tolerance)) {
            helper.fail(label + ": expected " + expected + ", got " + actual);
        }
    }

    @GameTest
    public void bearingRenderAndCollisionSpaces(GameTestHelper helper) {
        var container = SubLevelContainer.getContainer(helper.getLevel());
        Vector3d origin = SableTestHelper.absolutePosition(helper, new Vector3d(3.5, 2.5, 3.5));
        var parent = SableTestHelper.spawnSingleBlockSubLevel(container, origin, Blocks.STONE.defaultBlockState());
        try {
            var entity = bearing(helper.getLevel(), parent);
            if (Sable.HELPER.getContaining(entity) != parent || !(entity instanceof KinematicContraption kinematic)) {
                helper.fail("Create entity was not attached to the test plot or its mixin did not apply");
                return;
            }
            var pose = parent.logicalPose();
            Vec3 pivot = new Vec3(origin.x, origin.y + 2, origin.z);
            Vec3 tip = Vec3.atCenterOf(ARM);
            // A half tick rotates the two-block arm by 45 degrees inside a 90 degree plot.
            var axis = kinematic.sable$getOrientation(0.5).transform(new Vector3d(2, 0, 0));
            near(helper, "interpolated bearing", new Vec3(Math.sqrt(2), 0, -Math.sqrt(2)),
                    new Vec3(axis.x, axis.y, axis.z), 0.001);
            AABB localBox = AABB.ofSize(entity.toGlobalVector(tip, 0.5f), 1, 1, 1);
            Vec3 rendered = ContraptionTransforms.worldBounds(localBox, pose).getCenter();
            near(helper, "render section", pivot.add(-Math.sqrt(2), 0, -Math.sqrt(2)), rendered, 0.001);
            pose.position().add(18.25, 0.75, -4.5);
            near(helper, "render displacement", rendered.add(18.25, 0.75, -4.5),
                    ContraptionTransforms.worldBounds(localBox, pose).getCenter(), 1e-6);

            Vec3 worldTip = pivot.add(18.25 - 2, 0.75, -4.5);
            var state = entity.getRotationState();
            Vec3 local = ContraptionCollider.worldToLocalPos(worldTip,
                    ContraptionTransforms.worldAnchor(entity.getAnchorVec(), pose),
                    ContraptionTransforms.collisionMatrix(state.asMatrix(), pose), state.getYawOffset());
            near(helper, "world to collider", tip, local, 0.001);
            near(helper, "parent contact motion", new Vec3(18.25, 0.75, -4.5),
                    ContraptionTransforms.contactMotion(entity, worldTip, parent), 1e-6);
        } finally {
            SableTestHelper.removeSubLevel(container, parent);
        }
        helper.succeed();
    }

    @GameTest
    public void bearingLightFollowsParent(GameTestHelper helper) {
        final BlockPos lamp = new BlockPos(2, 1, 2);
        helper.setBlock(lamp, Blocks.GLOWSTONE);
        final BlockPos lit = helper.absolutePos(lamp).above();
        final Pose3d parent = new Pose3d();
        parent.rotationPoint().set(20480000.5, 64.5, -20479999.5);
        parent.orientation().rotationY(Math.PI / 2);
        parent.position().set(lit.getX() + 2.5, lit.getY() - 1.5, lit.getZ() + 0.5);
        final BlockPos first = lightSample(parent);
        parent.position().add(0, 2, 0);
        final BlockPos second = lightSample(parent);
        parent.position().add(-17, 0, 0);
        if (!first.equals(lit) || !second.equals(lit.above(2)) || !lightSample(parent).equals(lit.above(2).west(17))) {
            helper.fail("Bearing lighting did not follow the rotated parent across sections: " + first + ", " + second);
            return;
        }
        helper.succeedWhen(() -> {
            int near = helper.getLevel().getBrightness(LightLayer.BLOCK, first);
            int far = helper.getLevel().getBrightness(LightLayer.BLOCK, second);
            if (near != 14 || far != 12) {
                helper.fail("Expected glowstone light levels 14 and 12, got " + near + " and " + far);
            }
        });
    }

    private static BlockPos lightSample(Pose3d parent) {
        // Create appends the bearing rotation to the shared light transform.
        Matrix4f light = ContraptionTransforms.worldLightTransform(new Matrix4f(), parent, 20480000, 66, -20480000);
        light.rotateAround(new Quaternionf().rotationY((float) (Math.PI / 2)), 0.5f, 0.5f, 0.5f);
        Vector3f tip = light.transformPosition(new Vector3f(ARM.getX() + 0.5f, 0.5f, 0.5f));
        return BlockPos.containing(tip.x, tip.y, tip.z);
    }

    @GameTest
    public void rotatedBearingPushesWorldEntity(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var container = SubLevelContainer.getContainer(level);
        Vector3d origin = SableTestHelper.absolutePosition(helper, new Vector3d(3.5, 2.5, 3.5));
        var parent = SableTestHelper.spawnSingleBlockSubLevel(container, origin, Blocks.STONE.defaultBlockState());
        var probe = new ArmorStand(EntityType.ARMOR_STAND, level);
        try {
            var entity = bearing(level, parent);
            entity.prevAngle = entity.angle;
            // The two quarter turns place the arm west of the anchor. Start 1/8 block inside.
            Vec3 surface = new Vec3(origin.x - 2, origin.y + 2.5, origin.z);
            probe.setPos(surface.add(0, -0.125, 0));
            if (!level.addFreshEntity(probe) || !entity.canCollideWith(probe)) {
                helper.fail("Could not spawn a collidable probe");
                return;
            }
            ContraptionColliderInvoker.sable$collideEntities(entity);
            near(helper, "world entity separation", surface, probe.position(), 0.005);
        } finally {
            probe.discard();
            SableTestHelper.removeSubLevel(container, parent);
        }
        helper.succeed();
    }
}
