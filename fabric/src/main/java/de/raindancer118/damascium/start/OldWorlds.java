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

/** Whoever has a world of an older version will need the {@link LazyDataFixer} soon. */
public final class OldWorlds {
	private OldWorlds() {}

	public static boolean isThereOne(LevelStorageSource source) {
		try {
			for (var world : source.findLevelCandidates()) {
				if (Files.isRegularFile(world.dataFile())
						&& version(world.dataFile()) < SharedConstants.getCurrentVersion().getDataVersion().getVersion()) {
					return true;
				}
			}
			return false;
		} catch (LevelStorageException noWorlds) {
			return false;
		}
	}

	/** Without a number it is older than numbers, and an unreadable one is nothing a fixer could help with. */
	private static int version(Path file) {
		var visitor = new CollectFields(new FieldSelector("Data", IntTag.TYPE, "DataVersion"));
		try {
			NbtIo.parseCompressed(file, visitor, NbtAccounter.unlimitedHeap());
		} catch (IOException | RuntimeException unreadable) {
			return Integer.MAX_VALUE;
		}
		return visitor.getResult() instanceof CompoundTag tag ? tag.getCompound("Data").getInt("DataVersion") : Integer.MAX_VALUE;
	}
}
