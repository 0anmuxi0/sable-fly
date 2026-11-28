package dev.ryanhcode.sable.render.region;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.Collection;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3i;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.vertex.VertexFormat;

/**
 * 26.3 port: legacy {@code VertexBuffer}/{@code Tesselator} immediate drawing is gone; geometry is
 * rasterised on the CPU here and exposed as world-space quads for the occlusion resolver. Region
 * meshes stay available for future RenderPass-based GPU depth peeling.
 */
@ApiStatus.Internal
public abstract class SimpleCulledRenderRegion {
    private Collection<BlockPos> unbuiltData;
    private boolean built = false;
    private Vec3 origin;

    public SimpleCulledRenderRegion(Collection<BlockPos> blocks) {
        this.unbuiltData = blocks;
    }

    public void render(Matrix4fc modelView, Matrix4fc projectionMatrix) {
        if (!this.built) {
            this.build();
        }
    }

    public boolean isBuilt() {
        return this.built;
    }

    public void build() {
        BlockPos firstBlock = this.unbuiltData.stream().findFirst().orElseThrow();
        Vector3i minBlock = new Vector3i(firstBlock.getX(), firstBlock.getY(), firstBlock.getZ());
        Vector3i maxBlock = new Vector3i(firstBlock.getX(), firstBlock.getY(), firstBlock.getZ());
        Vector3i currentBlock = new Vector3i();
        for (BlockPos block : this.unbuiltData) {
            currentBlock.set(block.getX(), block.getY(), block.getZ());
            minBlock.min(currentBlock);
            maxBlock.max(currentBlock);
        }

        BlockPos originBlock = new BlockPos(minBlock.x(), minBlock.y(), minBlock.z());
        this.origin = Vec3.atLowerCornerOf(originBlock);

        SimpleCulledRenderRegionBuilder builder = this.createMeshBuilder(Math.max(Math.max(maxBlock.x() - minBlock.x() + 1, maxBlock.y() - minBlock.y() + 1), maxBlock.z() - minBlock.z() + 1));
        for (BlockPos blockPos : this.unbuiltData) {
            builder.add(blockPos.getX() - originBlock.getX(), blockPos.getY() - originBlock.getY(), blockPos.getZ() - originBlock.getZ());
        }
        builder.buildNoGreedy();
        this.unbuiltData = null;
        this.built = true;
    }

    @Nullable
    public Vec3 getOrigin() {
        return this.origin;
    }

    public Vec3 getWorldOrigin() {
        Vec3 origin = this.origin;
        if (origin == null) {
            return null;
        }
        Minecraft client = Minecraft.getInstance();
        SubLevel subLevel = Sable.HELPER.getContaining(client.level, origin);
        if (subLevel instanceof ClientSubLevel clientSubLevel) {
            Pose3dc renderPose = clientSubLevel.renderPose();
            Vector3d transformed = renderPose.transformPosition(new Vector3d(origin.x, origin.y, origin.z));
            return new Vec3(transformed.x, transformed.y, transformed.z);
        }
        return origin;
    }

    public Quaternionf getWorldOrientation() {
        Minecraft client = Minecraft.getInstance();
        SubLevel subLevel = Sable.HELPER.getContaining(client.level, this.origin);
        if (subLevel instanceof ClientSubLevel clientSubLevel) {
            return new Quaternionf(clientSubLevel.renderPose().orientation());
        }
        return new Quaternionf();
    }

    public abstract SimpleCulledRenderRegionBuilder createMeshBuilder(int gridSize);

    public com.mojang.renderpearl.api.vertex.VertexFormat getVertexFormat() {
        return DefaultVertexFormat.POSITION;
    }

    public void free() {
        this.built = false;
        this.unbuiltData = null;
    }
}
