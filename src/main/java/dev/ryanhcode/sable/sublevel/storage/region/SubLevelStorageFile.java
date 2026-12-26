package dev.ryanhcode.sable.sublevel.storage.region;

import dev.ryanhcode.sable.Sable;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.BitSet;
import java.util.Objects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.jetbrains.annotations.Nullable;

public class SubLevelStorageFile implements AutoCloseable {
   public static final String FILE_EXTENSION = ".slvls";
   public static final String SINGLE_FILE_EXTENSION = ".slvl";
   private static final ByteBuffer PADDING_BUFFER = ByteBuffer.allocateDirect(1);
   public static boolean COMPRESS_DATA = true;
   public static int EXTERNAL_MASK = 16;
   // Do not set the legacy bit: old readers must not load an unrelated shared payload.
   private static final byte ISOLATED_EXTERNAL = 32;
   protected final BitSet usedSectors = new BitSet();
   protected final BitSet usedIndices = new BitSet();
   private final int beginningSectorSize = 4096;
   private final int sectorSize;
   private final Path path;
   private final Path externalFileDir;
   private final @Nullable Path legacyExternalFileDir;
   private final FileChannel file;
   private final ByteBuffer header;
   private final IntBuffer sectorSpans;

   public SubLevelStorageFile(Path path, Path externalFileDir, int sectorSize) throws IOException {
      this(path, externalFileDir, sectorSize, null);
   }

   public SubLevelStorageFile(Path path, Path externalFileDir, Path legacyExternalFileDir) throws IOException {
      this(path, externalFileDir, 4096, legacyExternalFileDir);
   }

   protected SubLevelStorageFile(Path path, Path externalFileDir, int sectorSize, @Nullable Path legacyExternalFileDir) throws IOException {
      this.path = path;
      this.externalFileDir = externalFileDir;
      this.legacyExternalFileDir = legacyExternalFileDir;
      this.sectorSize = sectorSize;
      this.file = FileChannel.open(path, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE, StandardOpenOption.DSYNC);
      int totalIndexCount = 4096 / 4;
      this.header = ByteBuffer.allocateDirect(4096);
      this.sectorSpans = this.header.asIntBuffer();
      this.sectorSpans.limit(totalIndexCount);
      this.header.position(0);
      this.usedSectors.set(0, 4096 / this.sectorSize, true);
      long existingSize = Files.size(path);
      this.readFully(this.header, 0L);
      int headerBytesRead = this.header.position();
      if (headerBytesRead != 0) {
         if (headerBytesRead != 4096) {
            Sable.LOGGER.error("Sub-level storage file {} has truncated header: {}", path, headerBytesRead);
         }

         for (int spanIndex = 0; spanIndex < totalIndexCount; spanIndex++) {
            int span = this.sectorSpans.get(spanIndex);
            this.usedIndices.set(spanIndex, span != 0);
            if (span != 0) {
               int spanStart = this.getSpanStart(span);
               int spanLength = this.getSpanLength(span);
               if ((long)spanStart * sectorSize > existingSize) {
                  Sable.LOGGER
                     .warn(
                        "SubLevelStorageFile: Start of span at index {} in file {} is out of bounds (span start: {}, span length: {}, file size: {})",
                        new Object[]{spanIndex, path, spanStart, spanLength, existingSize}
                     );
               }

               if (spanStart >= 0 && spanLength > 0) {
                  for (int i = spanStart; i < spanStart + spanLength; i++) {
                     if (this.usedSectors.get(i)) {
                        Sable.LOGGER.warn("SubLevelStorageFile: Overlapping span at index {} in file {}", spanIndex, path);
                     }
                  }

                  this.usedSectors.set(spanStart, spanStart + spanLength, true);
               } else {
                  Sable.LOGGER.warn("SubLevelStorageFile: Invalid span at index {} in file {}", spanIndex, path);
               }
            }
         }
      }
   }

   public SubLevelStorageFile(Path path, Path externalFileDir) throws IOException {
      this(path, externalFileDir, 4096);
   }

   private static boolean isExternalStreamChunk(byte b) {
      return b == ISOLATED_EXTERNAL || (b & EXTERNAL_MASK) != 0;
   }

   public int findFreeIndex() {
      return this.usedIndices.nextClearBit(0);
   }

   public int getTotalIndexCapacity() {
      return 4096 / 4;
   }

   private int sizeToSectors(int sizeBytes) {
      return (sizeBytes + this.sectorSize - 1) / this.sectorSize;
   }

   private Path getExternalFilePath(int index) {
      String string = index + ".slvl";
      return this.externalFileDir.resolve(string);
   }

   private InputStream createExternalSubLevelInputStream(int index, byte dataType) throws IOException {
      Path path = this.getExternalFilePath(index);
      if (this.legacyExternalFileDir != null && dataType != ISOLATED_EXTERNAL) {
         path = this.legacyExternalFileDir.resolve(path.getFileName());
      }
      if (Files.isRegularFile(path)) {
         return Files.newInputStream(path);
      } else {
         throw new IOException("External sub-level path " + path + " is not file");
      }
   }

   @org.jetbrains.annotations.Nullable
   public DataInputStream getSubLevelDataInputStream(int index) throws IOException {
      int span = this.sectorSpans.get(index);
      int spanStart = this.getSpanStart(span);
      int spanLength = this.getSpanLength(span);
      if (spanStart == 0) {
         return null;
      } else if (spanLength > 0 && spanStart + spanLength <= this.usedSectors.length()) {
         int bufferSize = spanLength * this.sectorSize;
         ByteBuffer byteBuffer = ByteBuffer.allocate(bufferSize);
         this.readFully(byteBuffer, (long)spanStart * this.sectorSize);
         byteBuffer.flip();
         if (byteBuffer.remaining() < 5) {
            Sable.LOGGER.error("SubLevelStorageFile: Not enough data to read sector data header at index {} in file {}", index, this.path);
            return null;
         } else {
            int subLevelRemainingBytes = byteBuffer.getInt();
            byte dataType = byteBuffer.get();
            if (subLevelRemainingBytes == 0) {
               Sable.LOGGER
                  .warn("SubLevelStorageFile: Invalid sector data size at index {} in file {}: {}", new Object[]{index, this.path, subLevelRemainingBytes});
               return null;
            } else {
               int actualRemainingBytes = subLevelRemainingBytes - 1;
               if (isExternalStreamChunk(dataType)) {
                  if (actualRemainingBytes != 0) {
                     Sable.LOGGER.warn("Sub-level has both internal and external streams");
                  }

                  return new DataInputStream(this.createExternalSubLevelInputStream(index, dataType));
               } else if (actualRemainingBytes > byteBuffer.remaining()) {
                  Sable.LOGGER
                     .error("Sub-level {} stream is truncated: expected {} but read {}", new Object[]{index, actualRemainingBytes, byteBuffer.remaining()});
                  return null;
               } else if (actualRemainingBytes < 0) {
                  Sable.LOGGER.error("Declared size {} of sub-level {} is negative", subLevelRemainingBytes, index);
                  return null;
               } else {
                  return new DataInputStream(new ByteArrayInputStream(byteBuffer.array(), byteBuffer.position(), actualRemainingBytes));
               }
            }
         }
      } else {
         Sable.LOGGER.error("SubLevelStorageFile: Invalid span at index {} in file {}", index, this.path);
         return null;
      }
   }

   private void writeHeader() throws IOException {
      this.header.position(0);
      this.writeFully(this.header, 0L);
   }

   private void writeFully(ByteBuffer data, long position) throws IOException {
      while (data.hasRemaining()) {
         position += this.file.write(data, position);
      }
   }

   private void readFully(ByteBuffer data, long position) throws IOException {
      while (data.hasRemaining()) {
         int count = this.file.read(data, position);
         if (count < 0) {
            break;
         }
         position += count;
      }
   }

   private ByteBuffer createExternalStub() {
      ByteBuffer byteBuffer = ByteBuffer.allocate(5);
      byteBuffer.putInt(1);
      byteBuffer.put(this.legacyExternalFileDir == null ? (byte)EXTERNAL_MASK : ISOLATED_EXTERNAL);
      byteBuffer.flip();
      return byteBuffer;
   }

   protected void write(int index, ByteBuffer byteBuffer) throws IOException {
      int oldSpan = this.sectorSpans.get(index);
      int sectorsNeeded = this.sizeToSectors(byteBuffer.remaining());
      boolean external = sectorsNeeded > 255;
      if (external && this.getSpanLength(oldSpan) == 1) {
         ByteBuffer stub = this.createExternalStub();
         ByteBuffer previous = ByteBuffer.allocate(stub.remaining());
         this.readFully(previous, (long)this.getSpanStart(oldSpan) * this.sectorSize);
         if (stub.equals(previous.flip())) {
            // The existing stub already points here. The rename is the only commit needed.
            this.writeToExternalFile(index, byteBuffer);
            return;
         }
      }
      int length = external ? 1 : sectorsNeeded;
      int start = this.allocateSpace(length);
      try {
         long offset = (long)start * this.sectorSize;
         if (external) {
            this.writeFully(this.createExternalStub(), offset);
            // Publish the payload before the header can point to the new stub.
            this.writeToExternalFile(index, byteBuffer);
         } else {
            this.writeFully(byteBuffer, offset);
         }
         this.sectorSpans.put(index, this.packSpan(start, length));
         this.writeHeader();
      } catch (IOException e) {
         this.sectorSpans.put(index, oldSpan);
         this.usedSectors.clear(start, start + length);
         throw e;
      }
      this.usedIndices.set(index);
      if (oldSpan != 0) {
         int oldStart = this.getSpanStart(oldSpan);
         this.usedSectors.clear(oldStart, oldStart + this.getSpanLength(oldSpan));
      }
      if (!external) {
         Files.deleteIfExists(this.getExternalFilePath(index));
      }
   }

   private void writeToExternalFile(int index, ByteBuffer byteBuffer) throws IOException {
      Files.createDirectories(this.externalFileDir);
      Path tempFile = Files.createTempFile(this.externalFileDir, "tmp", null);
      try {
         try (FileChannel channel = FileChannel.open(tempFile, StandardOpenOption.WRITE)) {
            byteBuffer.position(5);
            while (byteBuffer.hasRemaining()) {
               channel.write(byteBuffer);
            }
            channel.force(true);
         }
         Files.move(tempFile, this.getExternalFilePath(index), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } finally {
         Files.deleteIfExists(tempFile);
      }
   }

   public int allocateSpace(int spaceNeeded) {
      int j = 0;

      while (true) {
         int start = this.usedSectors.nextClearBit(j);
         int nextSetBit = this.usedSectors.nextSetBit(start);
         if (nextSetBit == -1 || nextSetBit - start >= spaceNeeded) {
            this.usedSectors.set(start, start + spaceNeeded);
            return start;
         }

         j = nextSetBit;
      }
   }

   public void write(int index, @org.jetbrains.annotations.Nullable CompoundTag compoundTag) throws IOException {
      if (compoundTag == null) {
         this.clear(index);
      } else {
         try (DataOutputStream dataOutputStream = this.getSubLevelDataOutputStream(index)) {
            if (COMPRESS_DATA) {
               NbtIo.writeCompressed(compoundTag, dataOutputStream);
            } else {
               NbtIo.write(compoundTag, dataOutputStream);
            }
         }
      }
   }

   public CompoundTag read(int index) throws IOException {
      DataInputStream dataInputStream = this.getSubLevelDataInputStream(index);
      if (dataInputStream == null) {
         return null;
      } else {
         DataInputStream var3 = dataInputStream;

         CompoundTag var8;
         label47: {
            try {
               if (COMPRESS_DATA) {
                  var8 = NbtIo.readCompressed(dataInputStream, NbtAccounter.unlimitedHeap());
                  break label47;
               }

               var8 = NbtIo.read(dataInputStream);
            } catch (Throwable var7) {
               if (dataInputStream != null) {
                  try {
                     var3.close();
                  } catch (Throwable var6) {
                     var7.addSuppressed(var6);
                  }
               }

               throw var7;
            }

            if (dataInputStream != null) {
               dataInputStream.close();
            }

            return var8;
         }

         if (dataInputStream != null) {
            dataInputStream.close();
         }

         return var8;
      }
   }

   private void clear(int index) throws IOException {
      int span = this.sectorSpans.get(index);
      if (span != 0) {
         this.sectorSpans.put(index, 0);
         try {
            this.writeHeader();
         } catch (IOException e) {
            this.sectorSpans.put(index, span);
            throw e;
         }
         this.usedIndices.clear(index);
         int spanStart = this.getSpanStart(span);
         this.usedSectors.clear(spanStart, spanStart + this.getSpanLength(span));
         Files.deleteIfExists(this.getExternalFilePath(index));
      }
   }

   public DataOutputStream getSubLevelDataOutputStream(int index) {
      return new DataOutputStream(new SubLevelStorageFile.SectorSpanDataBuffer(index));
   }

   public Path getPath() {
      return this.path;
   }

   public int getSpanStart(int span) {
      return span >> 8 & 16777215;
   }

   public int getSpanLength(int span) {
      return span & 0xFF;
   }

   public int packSpan(int start, int length) {
      if (start >= 0 && length > 0 && length <= 255) {
         return start << 8 | length;
      } else {
         throw new IllegalArgumentException("Invalid span: start=" + start + ", length=" + length);
      }
   }

   @Override
   public void close() throws IOException {
      try {
         this.padOrTruncateToFullSector();
      } finally {
         try {
            this.file.force(true);
         } finally {
            this.file.close();
         }
      }
   }

   public void flush() throws IOException {
      this.file.force(true);
   }

   private void padOrTruncateToFullSector() throws IOException {
      int bytesNeededForFile = this.usedSectors.length() * this.sectorSize;
      int currentFileSize = (int)this.file.size();
      if (currentFileSize > bytesNeededForFile) {
         this.file.truncate((long)bytesNeededForFile);
      } else if (currentFileSize < bytesNeededForFile) {
         ByteBuffer byteBuffer = PADDING_BUFFER.duplicate();
         byteBuffer.position(0);
         this.file.write(byteBuffer, bytesNeededForFile - 1);
      }
   }

   class SectorSpanDataBuffer extends ByteArrayOutputStream {
      private final int subLevelIndex;

      public SectorSpanDataBuffer(final int subLevelIndex) {
         Objects.requireNonNull(SubLevelStorageFile.this);
         super(SubLevelStorageFile.this.sectorSize);
         super.write(0);
         super.write(0);
         super.write(0);
         super.write(0);
         super.write(0);
         this.subLevelIndex = subLevelIndex;
      }

      @Override
      public void close() throws IOException {
         ByteBuffer byteBuffer = ByteBuffer.wrap(this.buf, 0, this.count);
         int start = this.count - 4;
         byteBuffer.putInt(0, start);
         SubLevelStorageFile.this.write(this.subLevelIndex, byteBuffer);
      }
   }
}
