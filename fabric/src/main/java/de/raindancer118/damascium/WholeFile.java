package de.raindancer118.damascium;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ThreadLocalRandom;

/** Files that are there with everything in them or not at all, even if the game crashes or the disk is full. */
public final class WholeFile {
	private WholeFile() {}

	public static void write(Path file, CharSequence text) throws IOException {
		write(file, text.toString().getBytes(StandardCharsets.UTF_8));
	}

	/** Replaces what was there. If this fails, it stays. */
	public static void write(Path file, byte[] bytes) throws IOException {
		var target = Files.exists(file) ? file.toRealPath() : file.toAbsolutePath();
		Files.createDirectories(target.getParent());
		// Several threads, or games, may write the same file
		var part = target.resolveSibling(target.getFileName() + "." + Long.toHexString(ThreadLocalRandom.current().nextLong()) + ".part");
		try {
			Files.write(part, bytes);
			Files.move(part, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(part);
		}
	}
}
