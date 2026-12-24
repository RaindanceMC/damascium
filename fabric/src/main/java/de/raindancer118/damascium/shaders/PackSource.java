package de.raindancer118.damascium.shaders;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.List;

/** The files of a pack. Paths start at its "shaders" folder, see {@link PackPath}. */
interface PackSource extends AutoCloseable {
	/** Nothing in a pack is larger, so a zip bomb ends in an error instead of a full memory. */
	int MOST_BYTES = 64 << 20;

	static PackSource open(Path path) throws IOException {
		return Files.isDirectory(path) ? new DirSource(path) : new ZipSource(path);
	}

	boolean isFile(String path);

	/** The names of the files and folders directly in the folder. */
	List<String> list(String folder);

	byte[] read(String path) throws IOException;

	/** Feeds the whole pack to a hash. */
	void digest(MessageDigest hash) throws IOException;

	@Override
	void close();
}
