package de.raindancer118.damascium.horizon;

import com.mojang.datafixers.DataFixer;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.nbt.visitors.SkipFields;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

/** The files of a world on this computer, those of older versions too. */
final class StoredWorld {
	/** One more whenever {@link ChunkScan} comes to something else. Then all chunks are read once more. */
	private static final int SCAN = 4;
	/** Names of folders that stand for others, and what would be empty. */
	private static final Pattern OUTSIDE = Pattern.compile("(?<=^|/)(\\.{1,2}|)(?=/|$)");
	/** Of chunks that do not say it. */
	private static final int OLDEST_VERSION = -1;
	/** What nobody needs far away, and what would take most of the time. */
	private static final List<FieldSelector> UNUSED = List.of(new FieldSelector(CompoundTag.TYPE, "Heightmaps"),
			new FieldSelector(CompoundTag.TYPE, "structures"), new FieldSelector(ListTag.TYPE, "block_entities"),
			new FieldSelector(ListTag.TYPE, "block_ticks"), new FieldSelector(ListTag.TYPE, "fluid_ticks"),
			new FieldSelector(ListTag.TYPE, "PostProcessing"));

	/** Reads one file of chunks. */
	private record Region(RegionReader file, DataFixer fixer) implements WorldImport.Region {
		@Override
		public int[] times() throws IOException {
			return file.times();
		}

		@Override
		public Optional<CompoundTag> read(ChunkPos pos) throws IOException {
			CompoundTag chunk;
			try (var from = file.open(pos).orElse(null)) {
				if (from == null) {
					return Optional.empty();
				}
				chunk = readUsed(from);
			}
			int version = NbtUtils.getDataVersion(chunk, OLDEST_VERSION);
			return Optional
					.of(version == SharedConstants.getCurrentVersion().getDataVersion().getVersion() ? chunk : readOld(pos, version));
		}

		private static CompoundTag readUsed(DataInputStream from) throws IOException {
			var visitor = new SkipFields(UNUSED.toArray(FieldSelector[]::new));
			NbtIo.parse(from, visitor, NbtAccounter.unlimitedHeap());
			// The checksum is only looked at behind the last byte
			if (from.read() < 0 && visitor.getResult() instanceof CompoundTag chunk) {
				return chunk;
			}
			throw new IOException("This is not a chunk");
		}

		private CompoundTag readOld(ChunkPos pos, int version) throws IOException {
			try (var from = file.open(pos).orElseThrow(() -> new IOException("Somebody has removed the chunk"))) {
				return DataFixTypes.CHUNK.updateToCurrentVersion(fixer, NbtIo.read(from), version);
			}
		}

		@Override
		public void close() throws IOException {
			file.close();
		}
	}

	private StoredWorld() {}

	/** @return where its tiles are */
	static Path folder(ServerLevel level) {
		return folder(level.getServer().getWorldPath(LevelResource.ROOT).resolve("damascium/horizon"), level);
	}

	/** @param root for all dimensions of the world */
	static Path folder(Path root, Level level) {
		return folder(root, level.dimension().location());
	}

	/** A server may call its dimensions whatever it likes, and that must not lead anywhere else. */
	static Path folder(Path root, ResourceLocation dimension) {
		var name = dimension.getNamespace() + "/" + dimension.getPath();
		return root.resolve(OUTSIDE.matcher(name).replaceAll("_"));
	}

	/** @param folder where to remember what has been read */
	static Supply of(ServerLevel level, Path folder, ChunkBlocks.World world) {
		var files = DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)).resolve("region");
		return of(files, memory(folder), level.getServer().getFixerUpper(), world);
	}

	/** @return where a world remembers what has been read, next to its tiles */
	static Path memory(Path folder) {
		return folder.resolve("imported-" + SCAN);
	}

	static WorldImport of(Path files, Path memory, DataFixer fixer, ChunkBlocks.World world) {
		return of(files, memory, fixer, chunk -> ChunkBlocks.of(chunk, world).map(found -> new Supply.Found(found.pos(), found)));
	}

	/** @param reader knows what is in a chunk */
	static WorldImport of(Path files, Path memory, DataFixer fixer, Function<CompoundTag, Optional<Supply.Found>> reader) {
		return new WorldImport(files, memory, (x, z) -> new Region(new RegionReader(files, x, z), fixer), reader);
	}
}
