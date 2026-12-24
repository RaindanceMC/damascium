package de.raindancer118.damascium.shaders;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/** A pack in a folder. Links that lead out of it are not followed. */
final class DirSource implements PackSource {
	private final Path root;

	DirSource(Path folder) throws IOException {
		root = folder.resolve("shaders").toRealPath();
	}

	/** @throws IOException if the path leads out of the pack */
	private Path resolve(String path) throws IOException {
		var file = root.resolve(path.substring(1)).normalize();
		if (!file.startsWith(root) || Files.exists(file) && !file.toRealPath().startsWith(root)) {
			throw new IOException(path + " leads out of the pack");
		}
		return file;
	}

	@Override
	public boolean isFile(String path) {
		try {
			return Files.isRegularFile(resolve(path));
		} catch (IOException outside) {
			return false;
		}
	}

	@Override
	public List<String> list(String folder) {
		try (var files = Files.list(resolve(folder))) {
			var names = new ArrayList<String>();
			files.forEach(file -> names.add(file.getFileName().toString()));
			names.sort(null);
			return names;
		} catch (IOException missing) {
			return List.of();
		}
	}

	@Override
	public byte[] read(String path) throws IOException {
		var file = resolve(path);
		if (Files.size(file) > MOST_BYTES) {
			throw new IOException(path + " is too large");
		}
		return Files.readAllBytes(file);
	}

	@Override
	public void digest(MessageDigest hash) throws IOException {
		digest(hash, "");
	}

	private void digest(MessageDigest hash, String folder) throws IOException {
		for (var name : list(folder.isEmpty() ? "/" : folder)) {
			String path = folder + "/" + name;
			if (isFile(path)) {
				hash.update(path.getBytes(StandardCharsets.UTF_8));
				hash.update(read(path));
			} else if (!Files.isSymbolicLink(root.resolve(path.substring(1)))) {
				digest(hash, path);
			}
		}
	}

	@Override
	public void close() {}
}
