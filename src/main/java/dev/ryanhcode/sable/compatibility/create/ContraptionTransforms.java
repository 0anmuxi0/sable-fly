package dev.ryanhcode.sable.compatibility.create;

import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4d;
import org.joml.Matrix4f;

/** Coordinate conversions for Create Fly render state and world-space lighting. */
public final class ContraptionTransforms {
    private ContraptionTransforms() {}

    public static AABB worldBounds(AABB box, Pose3dc parent) {
        return new BoundingBox3d(box).transform(parent).toMojang();
    }

    public static Matrix4f worldLightTransform(Matrix4f dest, Pose3dc parent, double x, double y, double z) {
        // Project before narrowing: a float cannot retain block offsets at plot coordinates.
        return dest.set(parent.bakeIntoMatrix(new Matrix4d()).translate(x, y, z));
    }
}
