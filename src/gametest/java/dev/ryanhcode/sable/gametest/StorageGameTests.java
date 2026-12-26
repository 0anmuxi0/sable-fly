package dev.ryanhcode.sable.gametest;

import com.mojang.serialization.Codec;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.holding.GlobalSavedSubLevelPointer;
import dev.ryanhcode.sable.sublevel.storage.holding.SavedSubLevelPointer;
import dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunk;
import dev.ryanhcode.sable.sublevel.storage.region.SubLevelStorageFile;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelData;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelSerializer;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelStorage;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.UUIDUtil;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3d;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Random;
import java.util.UUID;

public final class StorageGameTests {
    private static final AttachmentType<Integer> MARKER = AttachmentRegistry.createPersistent(
            Identifier.fromNamespaceAndPath("sable-gametest", "plot_marker"), Codec.INT);

    @GameTest
    public void attachmentsStayWithTheirOwnPlotChunk(final GameTestHelper helper) {
        final var container = SubLevelContainer.getContainer(helper.getLevel());
        final var source = SableTestHelper.spawnSingleBlockSubLevel(container,
                SableTestHelper.absolutePosition(helper, new Vector3d(2.5, 4, 2.5)), Blocks.STONE.defaultBlockState());
        final CompoundTag saved;
        final ChunkPos first;
        final ChunkPos second;
        try {
            final var plot = source.getPlot();
            first = plot.toLocal(plot.getCenterChunk());
            second = new ChunkPos(first.x - 1, first.z);
            plot.ensureChunkAt(plot.toGlobal(second));
            ((AttachmentTarget) plot.getChunk(first)).setAttached(MARKER, 11);
            ((AttachmentTarget) plot.getChunk(second)).setAttached(MARKER, 22);
            plot.getChunk(first).setLightCorrect(true);
            plot.getChunk(second).setLightCorrect(false);
            saved = plot.save();
            final CompoundTag chunks = saved.getCompoundOrEmpty("chunks");
            if (saved.contains("isLightOn")
                    || !chunks.getCompoundOrEmpty(Long.toString(first.pack())).getBooleanOr("isLightOn", false)
                    || chunks.getCompoundOrEmpty(Long.toString(second.pack())).getBooleanOr("isLightOn", true)) {
                helper.fail("Light flags were not saved separately for each chunk");
                return;
            }
        } finally {
            SableTestHelper.removeSubLevel(container, source);
        }

        final var restored = (ServerSubLevel) container.allocateNewSubLevel(new Pose3d(source.logicalPose()));
        try {
            final var plot = restored.getPlot();
            plot.load(saved);
            if (((AttachmentTarget) plot.getChunk(first)).getAttachedOrElse(MARKER, 0) != 11
                    || ((AttachmentTarget) plot.getChunk(second)).getAttachedOrElse(MARKER, 0) != 22) {
                helper.fail("Plot load lost or mixed persistent chunk attachments");
                return;
            }
        } finally {
            SableTestHelper.removeSubLevel(container, restored);
        }
        helper.succeed();
    }

    @GameTest
    public void externalSlotsSurviveRegionAndVolumeWrites(final GameTestHelper helper) throws IOException {
        final Path dir = Files.createTempDirectory("sable-storage-");
        final ChunkPos pos = new ChunkPos(0, 0);
        final var first = new GlobalSavedSubLevelPointer(pos, (short) 0, (short) 0);
        final var second = new GlobalSavedSubLevelPointer(pos, (short) 1, (short) 0);
        final var original = largeSubLevel();
        final var other = largeSubLevel();
        final var updated = largeSubLevel();
        final var holding = new SubLevelHoldingChunk(pos);
        final var pointers = holding.getSubLevelPointers();
        pointers.add(first.local());
        pointers.add(second.local());
        // Exceed 255 holding sectors even after compression.
        final var random = new Random(91);
        for (int i = 0; i < 16_384; i++) {
            pointers.add(new SavedSubLevelPointer((short) random.nextInt(1024), (short) random.nextInt(1024)));
        }
        try {
            // Reproduce the original shared external directory before opening the new storage.
            Files.createDirectory(dir.resolve("r.0.0.r"));
            try (var legacy = new SubLevelStorageFile(dir.resolve("r.0.0.0.slvls"), dir.resolve("r.0.0.r"))) {
                legacy.write(0, original.fullTag());
            }
            try (var storage = new SubLevelStorage(dir)) {
                storage.attemptSaveSubLevel(second, other);
                storage.attemptSaveHoldingChunk(pos, holding);
            }
            try (var storage = new SubLevelStorage(dir)) {
                final var loaded = storage.attemptLoadHoldingChunk(pos);
                if (loaded == null || !pointers.equals(loaded.getSubLevelPointers())
                        || !matches(original, storage.attemptLoadSubLevel(pos, first.local()))
                        || !matches(other, storage.attemptLoadSubLevel(pos, second.local()))) {
                    helper.fail("Region and volume writes corrupted a same-index external payload");
                    return;
                }
                storage.attemptSaveSubLevel(first, updated);
                storage.attemptSaveSubLevel(second, null);
            }
            try (var storage = new SubLevelStorage(dir)) {
                if (!Files.isRegularFile(dir.resolve("r.0.0.r/holding/0.slvl"))
                        || Files.exists(dir.resolve("r.0.0.1.s/0.slvl"))
                        || !matches(updated, storage.attemptLoadSubLevel(pos, first.local()))) {
                    helper.fail("Clearing one volume damaged another volume");
                    return;
                }
                updated.fullTag().putInt("revision", 2);
                storage.attemptSaveSubLevel(first, updated);
            }
            try (var storage = new SubLevelStorage(dir)) {
                if (!matches(updated, storage.attemptLoadSubLevel(pos, first.local()))) {
                    helper.fail("An external-to-external replacement was not persisted");
                    return;
                }
            }
            // A lost modern payload must not resurrect an old or unrelated shared slot.
            Files.delete(dir.resolve("r.0.0.0.s/0.slvl"));
            try (var volume = new SubLevelStorageFile(dir.resolve("r.0.0.0.slvls"),
                    dir.resolve("r.0.0.0.s"), dir.resolve("r.0.0.r"))) {
                try {
                    volume.read(0);
                    helper.fail("Missing migrated payload was silently replaced by a shared legacy slot");
                    return;
                } catch (IOException expected) {
                    if (!Files.isRegularFile(dir.resolve("r.0.0.r/0.slvl"))) {
                        helper.fail("Migrating a slot removed the shared legacy payload");
                        return;
                    }
                }
            }
        } finally {
            deleteFixture(dir);
        }
        helper.succeed();
    }

    @GameTest
    public void failedExternalWritePreservesPreviousSlot(final GameTestHelper helper) throws IOException {
        final Path dir = Files.createTempDirectory("sable-replace-");
        final Path file = dir.resolve("data.slvls");
        final Path external = dir.resolve("external");
        final CompoundTag original = new CompoundTag();
        original.putInt("marker", 31);
        try {
            try (var storage = new SubLevelStorageFile(file, external, 128)) {
                storage.write(0, original);
                // A nonempty directory at the destination forces the final move to fail.
                Files.createDirectories(external.resolve("0.slvl/occupied"));
                try {
                    storage.write(0, largeSubLevel().fullTag());
                    helper.fail("Expected external replacement to fail");
                    return;
                } catch (IOException expected) {
                    if (!original.equals(storage.read(0))) {
                        helper.fail("Failed replacement changed the in-memory slot");
                        return;
                    }
                }
            }
            try (var storage = new SubLevelStorageFile(file, external, 128)) {
                if (!original.equals(storage.read(0))) {
                    helper.fail("Failed replacement changed the on-disk slot");
                    return;
                }
            }
        } finally {
            deleteFixture(dir);
        }
        helper.succeed();
    }

    private static boolean matches(SubLevelData expected, SubLevelData actual) {
        return actual != null && expected.fullTag().equals(actual.fullTag());
    }

    private static SubLevelData largeSubLevel() {
        final CompoundTag tag = new CompoundTag();
        tag.store("uuid", UUIDUtil.CODEC, UUID.randomUUID());
        final byte[] payload = new byte[1024 * 1024];
        new Random(37).nextBytes(payload);
        tag.putByteArray("payload", payload);
        return SubLevelSerializer.fromData(tag);
    }

    private static void deleteFixture(final Path dir) throws IOException {
        try (var paths = Files.walk(dir)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        }
    }
}
