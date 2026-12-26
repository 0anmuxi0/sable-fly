package dev.ryanhcode.sable.fabric.platform;

import dev.ryanhcode.sable.platform.SablePlotPlatform;
import net.fabricmc.fabric.impl.attachment.AttachmentTargetImpl;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.chunk.LevelChunk;

@SuppressWarnings("UnstableApiUsage")
public class SablePlotPlatformImpl implements SablePlotPlatform {
   @Override
   public void readLightData(CompoundTag tag, RegistryAccess registryAccess, LevelChunk chunk) {
   }

   @Override
   public void readChunkAttachments(CompoundTag tag, RegistryAccess registryAccess, LevelChunk chunk) {
      ((AttachmentTargetImpl)chunk).fabric_readAttachmentsFromNbt(TagValueInput.create(ProblemReporter.DISCARDING, registryAccess, tag));
   }

   @Override
   public void postLoad(CompoundTag tag, LevelChunk chunk) {
   }

   @Override
   public void writeLightData(CompoundTag tag, RegistryAccess registryAccess, LevelChunk chunk) {
   }

   @Override
   public void writeChunkAttachments(CompoundTag tag, RegistryAccess registryAccess, LevelChunk chunk) {
      TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registryAccess);
      ((AttachmentTargetImpl)chunk).fabric_writeAttachmentsToNbt(output);
      tag.merge(output.buildResult());
   }
}
