package de.raindancer118.damascium.horizon;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.util.FastBufferedInputStream;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;

/**
 * Reads the chunks in a file of Minecraft on any number of threads. The game may write into it meanwhile: then a chunk may come out
 * damaged, which its checksum shows.
 */
final class RegionReader implements AutoCloseable {
	/** Chunks along each axis. */
	static final int SIDE = 32;
	private static final int SECTOR = 4096;
	/** Of the number that says where a chunk is, those that say how many sectors it has. */
	private static final int COUNT_BITS = 8;
	/** In front of a chunk: how many bytes it has, and how they are packed. */
	private static final int HEAD = 5;
	/** Added to that if the chunk is so large that it has a file of its own. */
	private static final int ALONE = 0x80;

	private final Path folder;
	private final FileChannel file;

	RegionReader(Path folder, int x, int z) throws IOException {
		this.folder = folder;
		file = FileChannel.open(folder.resolve("r." + x + "." + z + ".mca"));
	}

	/** @return for each chunk the second in which it was written, line after line. 0 where there is none */
	int[] times() throws IOException {
		var times = new int[SIDE * SIDE];
		if (file.size() >= 2 * SECTOR) {
			read(SECTOR, SECTOR).asIntBuffer().get(times);
		}
		return times;
	}

	/** @return what is stored of a chunk, empty if there is none */
	Optional<DataInputStream> open(ChunkPos pos) throws IOException {
		long entry = Integer.BYTES * (long) (pos.getRegionLocalZ() * SIDE + pos.getRegionLocalX());
		if (file.size() < 2 * SECTOR) {
			return Optional.empty();
		}
		int place = read(entry, Integer.BYTES).getInt();
		if (place == 0) {
			return Optional.empty();
		}
		long at = (long) (place >>> COUNT_BITS) * SECTOR;
		var head = read(at, HEAD);
		int length = head.getInt() - 1;
		int kind = head.get() & 0xFF;
		if (length < 0 || length > (place & (1 << COUNT_BITS) - 1) * SECTOR) {
			throw new IOException("Chunk " + pos + " has " + length + " bytes");
		}
		var version = RegionFileVersion.fromId(kind & ~ALONE);
		if (version == null || version == RegionFileVersion.VERSION_CUSTOM) {
			throw new IOException("Chunk " + pos + " is packed in an unknown way: " + kind);
		}
		var bytes = (kind & ALONE) != 0
				? Files.newInputStream(folder.resolve("c." + pos.x + "." + pos.z + ".mcc"))
				: new ByteArrayInputStream(read(at + HEAD, length).array());
		return Optional.of(unpacked(version, bytes));
	}

	private static DataInputStream unpacked(RegionFileVersion version, InputStream bytes) throws IOException {
		return new DataInputStream(new FastBufferedInputStream(version.wrap(bytes)));
	}

	private ByteBuffer read(long at, int length) throws IOException {
		var to = ByteBuffer.allocate(length);
		while (to.hasRemaining()) {
			if (file.read(to, at + to.position()) < 0) {
				throw new EOFException("The file ends after " + file.size() + " bytes");
			}
		}
		return to.flip();
	}

	@Override
	public void close() throws IOException {
		file.close();
	}
}
