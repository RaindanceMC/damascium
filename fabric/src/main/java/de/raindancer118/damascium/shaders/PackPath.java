package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.List;

/** Paths inside a pack start at its "shaders" folder, with "/" and without "." or "..". They can never leave it. */
final class PackPath {
	private PackPath() {
	}

	/** Cuts "..", "." and empty segments. A ".." at the root stays at the root, like in Iris. */
	static String normalize(String path) {
		if (path.indexOf('\\') >= 0) {
			path = path.replace('\\', '/');
		}
		if (path.indexOf('\0') >= 0) {
			throw new PackException("Path with a null character: " + path.replace('\0', '?'));
		}
		List<String> kept = new ArrayList<>();
		int start = 0;
		int length = path.length();
		while (start <= length) {
			int end = path.indexOf('/', start);
			if (end < 0) {
				end = length;
			}
			String part = path.substring(start, end);
			if (part.equals("..")) {
				if (!kept.isEmpty()) {
					kept.removeLast();
				}
			} else if (!part.isEmpty() && !part.equals(".")) {
				kept.add(part);
			}
			start = end + 1;
		}
		if (kept.isEmpty()) {
			return "/";
		}
		StringBuilder builder = new StringBuilder(length + 1);
		for (String part : kept) {
			builder.append('/').append(part);
		}
		return builder.toString();
	}

	static String parent(String path) {
		int slash = path.lastIndexOf('/');
		return slash <= 0 ? "/" : path.substring(0, slash);
	}

	/** An absolute target starts at the pack root, a relative one at the directory of the including file. */
	static String resolve(String directory, String target) {
		if (target.startsWith("/")) {
			return normalize(target);
		}
		return normalize(directory + "/" + target);
	}
}
