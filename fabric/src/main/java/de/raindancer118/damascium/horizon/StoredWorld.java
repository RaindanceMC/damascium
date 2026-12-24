package de.raindancer118.damascium.horizon;

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

/** Reads chunks from the files of a world, those of older versions too. */
record StoredWorld(ServerLevel level) implements WorldImport.Source {
	/** Of chunks that do not say it. */
	private static final int OLDEST_VERSION = -1;

	/** @return where its tiles are */
	static Path folder(ServerLevel level) {
		return folder(level.getServer().getWorldPath(LevelResource.ROOT).resolve("damascium/horizon"), level);
	}

	/** @param root for all dimensions of the world */
	static Path folder(Path root, Level level) {
		var dimension = level.dimension().location();
		return root.resolve(dimension.getNamespace()).resolve(dimension.getPath());
	}

	/** @param folder where to remember which files are done */
	static Supply of(ServerLevel level, Path folder, ChunkBlocks.World world) {
		var files = DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)).resolve("region");
		return new WorldImport(files, folder.resolve("imported.txt"), new StoredWorld(level),
				tag -> ChunkBlocks.of(tag, world).map(chunk -> new Supply.Found(chunk.pos(), chunk)));
	}

	@Override
	public CompletableFuture<Optional<CompoundTag>> read(ChunkPos pos) {
		return level.getChunkSource().chunkMap.read(pos).thenApply(found -> found
				.map(tag -> DataFixTypes.CHUNK.updateToCurrentVersion(level.getServer().getFixerUpper(), tag, NbtUtils.getDataVersion(tag, OLDEST_VERSION))));
	}

	@Override
	public boolean isOpen() {
		return level.getServer().isRunning();
	}
}
