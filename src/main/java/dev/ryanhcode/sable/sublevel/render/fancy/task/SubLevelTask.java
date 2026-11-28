package dev.ryanhcode.sable.sublevel.render.fancy.task;

import dev.ryanhcode.sable.sublevel.render.fancy.BucketRenderBuffer;
import dev.ryanhcode.sable.sublevel.render.fancy.SubLevelMeshBuilder;
import net.minecraft.client.renderer.SectionBufferBuilderPack;

import java.util.concurrent.CompletableFuture;

/**
 * 26.3 port of the upstream {@code SubLevelTask}. Unchanged: {@link SectionBufferBuilderPack} still exists in 26.3.
 */
@FunctionalInterface
public interface SubLevelTask {

    void process(final SectionBufferBuilderPack pack, final MeshUploader uploader);

    interface MeshUploader {
        CompletableFuture<BucketRenderBuffer.Slice[]> upload(final SubLevelMeshBuilder.QuadMesh mesh);

        SubLevelMeshBuilder getMeshBuilder();
    }
}
