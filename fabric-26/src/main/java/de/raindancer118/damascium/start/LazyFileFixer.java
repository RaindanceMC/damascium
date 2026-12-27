package de.raindancer118.damascium.start;

import com.mojang.datafixers.DataFixerBuilder;
import com.mojang.serialization.Dynamic;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.util.filefix.FileFixException;
import net.minecraft.util.filefix.FileFixerUpper;
import net.minecraft.util.worldupdate.UpgradeProgress;
import net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess;

/**
 * Knows how to move the files of older worlds to where they are today. It is built together with the {@link LazyDataFixer}, so it can wait
 * for the first older world as well. docs/proof/start.md, theorem 1.
 */
public final class LazyFileFixer extends FileFixerUpper {
	private final int today;
	private final Supplier<FileFixerUpper> build;
	private FileFixerUpper built;

	public LazyFileFixer(DataFixerBuilder.Result nothing, int today, Supplier<FileFixerUpper> build) {
		super(nothing, List.of(), 0);
		this.today = today;
		this.build = build;
	}

	private synchronized FileFixerUpper built() {
		if (built == null) {
			built = build.get();
		}
		return built;
	}

	/** Asked for every world that is opened. */
	@Override
	public boolean requiresFileFixing(int version) {
		return version < today && built().requiresFileFixing(version);
	}

	@Override
	public Dynamic<?> fix(LevelStorageAccess world, Dynamic<?> levelData, UpgradeProgress progress) throws FileFixException {
		return built().fix(world, levelData, progress);
	}

	@Override
	public Dynamic<?> fix(LevelStorageAccess world, Dynamic<?> levelData, UpgradeProgress progress, int toVersion) throws FileFixException {
		return built().fix(world, levelData, progress, toVersion);
	}

	@Override
	public void applyFileFixers(UpgradeProgress progress, int from, int to, Path folder) throws IOException {
		built().applyFileFixers(progress, from, to, folder);
	}
}
