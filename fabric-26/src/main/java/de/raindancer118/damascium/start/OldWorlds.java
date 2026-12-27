package de.raindancer118.damascium.start;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.world.level.storage.LevelStorageException;
import net.minecraft.world.level.storage.LevelStorageSource;

/** Finds out if there is a world of an older version, because then the {@link LazyDataFixer} will soon be needed. */
public final class OldWorlds {
	private OldWorlds() {}

	public static boolean hasOldWorld(LevelStorageSource source) {
		int today = SharedConstants.getCurrentVersion().dataVersion().version();
		try {
			for (var world : source.findLevelCandidates()) {
				if (Files.isRegularFile(world.dataFile()) && dataVersion(world.dataFile()) < today) {
					return true;
				}
			}
			return false;
		} catch (LevelStorageException noWorlds) {
			return false;
		}
	}

	/** @return 0 for a file without a number, which is older than the numbers, and the highest one for a file that cannot be read */
	private static int dataVersion(Path file) {
		var visitor = new CollectFields(new FieldSelector("Data", IntTag.TYPE, "DataVersion"));
		try {
			NbtIo.parseCompressed(file, visitor, NbtAccounter.unlimitedHeap());
		} catch (IOException | RuntimeException unreadable) {
			// No fixer could help with this one
			return Integer.MAX_VALUE;
		}
		return visitor.getResult() instanceof CompoundTag tag ? tag.getCompoundOrEmpty("Data").getIntOr("DataVersion", 0)
				: Integer.MAX_VALUE;
	}
}
