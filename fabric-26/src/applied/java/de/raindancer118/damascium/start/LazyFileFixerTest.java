package de.raindancer118.damascium.start;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.filefix.FileFixerUpper;
import net.minecraft.util.filefix.virtualfilesystem.CopyOnWriteFileSystem;
import net.minecraft.util.filefix.virtualfilesystem.FileMove;
import net.minecraft.util.worldupdate.UpgradeProgress;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Before 26.1 the files of a world stayed where they were. */
class LazyFileFixerTest {
	private static int today;

	@BeforeAll
	static void build() throws ReflectiveOperationException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		today = SharedConstants.getCurrentVersion().dataVersion().version();
		Unwrapped.build(today);
	}

	@Test
	void asksForNewFilesWhenMinecraftDoes() {
		int yes = 0;
		for (int version = 0; version < today + 10; version++) {
			boolean expected = Unwrapped.files.requiresFileFixing(version);
			assertEquals(expected, DataFixers.getFileFixer().requiresFileFixing(version));
			yes += expected ? 1 : 0;
		}
		assertTrue(yes > 4000 && !Unwrapped.files.requiresFileFixing(today));
	}

	@Test
	void movesTheSameFiles(@TempDir Path folder) throws Exception {
		LazyDataFixersTest.world(folder.resolve("world"), 4000);
		var expected = moved(Unwrapped.files, folder);
		assertEquals(expected, moved(DataFixers.getFileFixer(), folder));
		assertEquals(2, expected.stream().filter(file -> file.endsWith("region/r.0.0.mca") && !file.contains("DIM-1")).count(),
				expected::toString);
	}

	private static List<String> moved(FileFixerUpper fixer, Path folder) throws Exception {
		try (var copy = CopyOnWriteFileSystem.create("world", folder.resolve("world"), folder.resolve("copy"), file -> false)) {
			fixer.applyFileFixers(new UpgradeProgress(), 4000, today, copy.rootPath());
			var moves = copy.collectMoveOperations(folder.resolve("new"));
			return Stream
					.of(moves.directories().stream(), moves.copiedFiles().stream().map(FileMove::to),
							moves.preexistingFiles().stream().map(FileMove::to))
					.flatMap(files -> files).map(Path::toString).sorted().toList();
		}
	}
}
