package de.raindancer118.damascium.shaders;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** A pack in a zip. Some authors zip the folder around "shaders" as well, so that one may lie deeper. */
final class ZipSource implements PackSource {
	private static final String SHADERS = "/shaders/";

	private final Path path;
	private final ZipFile zip;
	private final Map<String, ZipEntry> files = new HashMap<>();
	private final Map<String, TreeSet<String>> folders = new HashMap<>();

	ZipSource(Path path) throws IOException {
		this.path = path;
		zip = new ZipFile(path.toFile());
		var all = new HashMap<String, ZipEntry>();
		// Of all folders with the right name the one that lies the least deep
		String root = null;
		for (var entries = zip.entries(); entries.hasMoreElements();) {
			var entry = entries.nextElement();
			if (entry.isDirectory() || entry.getName().indexOf('\0') >= 0) {
				continue;
			}
			// Nobody checked the name: afterwards ".." can reach nothing outside
			String name = PackPath.normalize(entry.getName());
			all.put(name, entry);
			int end = name.indexOf(SHADERS);
			if (end >= 0 && (root == null || end < root.length())) {
				root = name.substring(0, end);
			}
		}
		if (root == null) {
			zip.close();
			throw new IOException(path.getFileName() + " has no shaders folder");
		}
		String start = root + SHADERS;
		all.forEach((name, entry) -> {
			if (name.startsWith(start)) {
				add(name.substring(start.length() - 1), entry);
			}
		});
	}

	/** Adds the file, and all folders on the way to it. */
	private void add(String file, ZipEntry entry) {
		files.put(file, entry);
		String child = file;
		while (!child.equals("/")) {
			String parent = PackPath.parent(child);
			if (!folders.computeIfAbsent(parent, key -> new TreeSet<>()).add(child.substring(child.lastIndexOf('/') + 1))) {
				break;
			}
			child = parent;
		}
	}

	@Override
	public boolean isFile(String path) {
		return files.containsKey(path);
	}

	@Override
	public List<String> list(String folder) {
		var names = folders.get(folder);
		return names == null ? List.of() : List.copyOf(names);
	}

	@Override
	public byte[] read(String path) throws IOException {
		var entry = files.get(path);
		if (entry == null) {
			throw new IOException("There is no " + path);
		}
		try (var stream = zip.getInputStream(entry)) {
			// The size in the entry may be a lie
			var bytes = stream.readNBytes(MOST_BYTES + 1);
			if (bytes.length > MOST_BYTES) {
				throw new IOException(path + " is too large");
			}
			return bytes;
		}
	}

	@Override
	public void digest(MessageDigest hash) throws IOException {
		hash.update(Files.readAllBytes(path));
	}

	@Override
	public void close() {
		try {
			zip.close();
		} catch (IOException ignored) {
			// It was only read
		}
	}
}
