package dev.ryanhcode.sable.compatibility.create;

import com.zurrtum.create.content.contraptions.AbstractContraptionEntity;
import com.zurrtum.create.foundation.collision.Matrix3d;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.mixin.compatibility.create.contraptions.Matrix3dAccessor;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Matrix4f;

/** Coordinate conversions shared by Create Fly’s separate server and client collision loops. */
public final class ContraptionTransforms {
    private static final Vec3 PIVOT = new Vec3(0.5, 0.5, 0.5);

    private ContraptionTransforms() {}

    public static AABB worldBounds(AABB box, Pose3dc parent) {
        return new BoundingBox3d(box).transform(parent).toMojang();
    }

    public static Matrix4f worldLightTransform(Matrix4f dest, Pose3dc parent, double x, double y, double z) {
        // Project before narrowing: a float cannot retain block offsets at plot coordinates.
        return dest.set(parent.bakeIntoMatrix(new Matrix4d()).translate(x, y, z));
    }

    public static Vec3 worldAnchor(Vec3 anchor, Pose3dc parent) {
        // Create subtracts this anchor and then the half-block pivot from a world position.
        return parent.transformPosition(anchor.add(PIVOT)).subtract(PIVOT);
    }

    public static Matrix3d collisionMatrix(Matrix3d rotation, Pose3dc parent) {
        // Create stores rows, JOML stores columns. Compose the transposed world-to-local
        // matrix in forward order, without mutating the rotation cached by Create.
        Matrix3dAccessor in = (Matrix3dAccessor) rotation;
        org.joml.Matrix3d matrix = new org.joml.Matrix3d(
                in.getM00(), in.getM01(), in.getM02(),
                in.getM10(), in.getM11(), in.getM12(),
                in.getM20(), in.getM21(), in.getM22()).rotateLocal(parent.orientation());
        Matrix3d result = new Matrix3d();
        Matrix3dAccessor out = (Matrix3dAccessor) result;
        out.setM00(matrix.m00);
        out.setM01(matrix.m01);
        out.setM02(matrix.m02);
        out.setM10(matrix.m10);
        out.setM11(matrix.m11);
        out.setM12(matrix.m12);
        out.setM20(matrix.m20);
        out.setM21(matrix.m21);
        out.setM22(matrix.m22);
        return result;
    }

    public static Vec3 contactMotion(AbstractContraptionEntity entity, Vec3 point, SubLevel parent) {
        Pose3dc pose = parent.logicalPose();
        Vec3 local = pose.transformPositionInverse(point);
        return pose.transformNormal(entity.getContactPointMotion(local))
                .add(point.subtract(parent.lastPose().transformPosition(local)));
    }
}
