package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Reads what Minecraft has written. */
class RegionReaderTest {
	private static final ChunkPos SMALL = new ChunkPos(-1, 33);
	/** More than fits into 255 sectors, however it is packed. */
	private static final ChunkPos LARGE = new ChunkPos(-32, 63);
	private static final ChunkPos NOWHERE = new ChunkPos(-5, 40);

	@TempDir
	Path folder;

	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static CompoundTag chunk(ChunkPos pos, int bytes) {
		var tag = new CompoundTag();
		tag.putLong("pos", pos.toLong());
		var noise = new byte[bytes];
		new Random(1).nextBytes(noise);
		tag.putByteArray("noise", noise);
		return tag;
	}

	private void write(RegionFileVersion version) throws IOException {
		try (var file = new RegionFile(new RegionStorageInfo("test", Level.OVERWORLD, "chunk"), folder.resolve("r.-1.1.mca"), folder,
				version,
				false)) {
			for (var pos : new ChunkPos[] {SMALL, LARGE}) {
				try (var to = file.getChunkDataOutputStream(pos)) {
					NbtIo.write(chunk(pos, pos == SMALL ? 10_000 : 2_000_000), to);
				}
			}
		}
	}

	private static CompoundTag read(RegionReader file, ChunkPos pos) throws IOException {
		try (var from = file.open(pos).orElseThrow()) {
			return NbtIo.read(from);
		}
	}

	@Test
	void findsTheSameAsMinecraft() throws IOException {
		for (var version : new RegionFileVersion[] {RegionFileVersion.VERSION_GZIP, RegionFileVersion.VERSION_DEFLATE,
			RegionFileVersion.VERSION_NONE, RegionFileVersion.VERSION_LZ4}) {
			write(version);
			try (var file = new RegionReader(folder, -1, 1)) {
				assertEquals(chunk(SMALL, 10_000), read(file, SMALL));
				assertEquals(chunk(LARGE, 2_000_000), read(file, LARGE));
				assertTrue(file.open(NOWHERE).isEmpty());
			}
			Files.delete(folder.resolve("r.-1.1.mca"));
		}
	}

	@Test
	void knowsWhenChunksWereWritten() throws IOException {
		long before = System.currentTimeMillis() / 1000;
		write(RegionFileVersion.VERSION_DEFLATE);
		long after = System.currentTimeMillis() / 1000;
		try (var file = new RegionReader(folder, -1, 1)) {
			var times = file.times();
			assertEquals(1024, times.length);
			assertTrue(times[1 * 32 + 31] >= before && times[1 * 32 + 31] <= after);
			assertTrue(times[31 * 32] >= before && times[31 * 32] <= after);
			assertEquals(2, Arrays.stream(times).filter(time -> time != 0).count());
		}
	}

	@Test
	void anEmptyFileHasNoChunks() throws IOException {
		Files.createFile(folder.resolve("r.0.0.mca"));
		try (var file = new RegionReader(folder, 0, 0)) {
			assertTrue(Arrays.stream(file.times()).allMatch(time -> time == 0));
			assertTrue(file.open(new ChunkPos(3, 3)).isEmpty());
		}
	}

	@Test
	void seesDamage() throws IOException {
		write(RegionFileVersion.VERSION_DEFLATE);
		var path = folder.resolve("r.-1.1.mca");
		var bytes = Files.readAllBytes(path);
		// In the middle of the first chunk
		bytes[2 * 4096 + 6000] ^= 1;
		Files.write(path, bytes);
		try (var file = new RegionReader(folder, -1, 1)) {
			assertThrows(Exception.class, () -> read(file, SMALL));
		}
		Files.write(path, Arrays.copyOf(bytes, 2 * 4096 + 100));
		try (var file = new RegionReader(folder, -1, 1)) {
			assertThrows(Exception.class, () -> read(file, SMALL));
		}
	}
}
