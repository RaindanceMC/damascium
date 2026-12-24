package de.raindancer118.damascium.duel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.lwjgl.opengl.ARBSparseBuffer;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GL45C;

/** What lies in the memory of the graphics card, by asking for every buffer and picture there is: {@code -Dduel.stock=true}. */
final class Stock {
	static final boolean WANTED = Boolean.getBoolean("duel.stock");
	/** Drivers hand out numbers from 1, with some gaps. */
	private static final int GAP = 4096;
	private static final int SHOWN = 30;
	private static final int[] BITS = {GL30C.GL_TEXTURE_RED_SIZE, GL30C.GL_TEXTURE_GREEN_SIZE, GL30C.GL_TEXTURE_BLUE_SIZE,
		GL30C.GL_TEXTURE_ALPHA_SIZE, GL30C.GL_TEXTURE_DEPTH_SIZE, GL30C.GL_TEXTURE_STENCIL_SIZE};

	private record Thing(String kind, long bytes) {}

	private Stock() {}

	private interface Look {
		/** @return null if there is nothing with this number */
		Thing at(int id);
	}

	private static List<Thing> all(Look look) {
		var found = new ArrayList<Thing>();
		for (int id = 1, last = 0; id - last < GAP; id++) {
			var thing = look.at(id);
			if (thing != null) {
				found.add(thing);
				last = id;
			}
		}
		return found;
	}

	private static Thing buffer(int id) {
		if (!GL15C.glIsBuffer(id)) {
			return null;
		}
		long size = GL45C.glGetNamedBufferParameteri64(id, GL15C.GL_BUFFER_SIZE);
		int flags = GL45C.glGetNamedBufferParameteri(id, GL44C.GL_BUFFER_STORAGE_FLAGS);
		boolean isSparse = (flags & ARBSparseBuffer.GL_SPARSE_STORAGE_BIT_ARB) != 0;
		return new Thing(
				isSparse ? "reserved " + size / 1_000_000 + " MB" : (flags & GL44C.GL_MAP_PERSISTENT_BIT) != 0 ? "mapped buffer" : "buffer",
				isSparse ? 0 : size);
	}

	private static Thing picture(int id) {
		if (!GL11C.glIsTexture(id)) {
			return null;
		}
		long bytes = 0;
		var kind = "";
		for (int level = 0; level < 16; level++) {
			int width = GL45C.glGetTextureLevelParameteri(id, level, GL11C.GL_TEXTURE_WIDTH);
			if (width == 0) {
				break;
			}
			int height = GL45C.glGetTextureLevelParameteri(id, level, GL11C.GL_TEXTURE_HEIGHT);
			int depth = Math.max(1, GL45C.glGetTextureLevelParameteri(id, level, GL12C.GL_TEXTURE_DEPTH));
			int bits = 0;
			for (int part : BITS) {
				bits += GL45C.glGetTextureLevelParameteri(id, level, part);
			}
			bytes += (long) width * height * depth * bits / 8;
			if (level == 0) {
				kind = "picture %d×%d×%d, %d bits".formatted(width, height, depth, bits);
			}
		}
		return new Thing(kind, bytes);
	}

	private static Thing surface(int id) {
		if (!GL30C.glIsRenderbuffer(id)) {
			return null;
		}
		int width = GL45C.glGetNamedRenderbufferParameteri(id, GL30C.GL_RENDERBUFFER_WIDTH);
		int height = GL45C.glGetNamedRenderbufferParameteri(id, GL30C.GL_RENDERBUFFER_HEIGHT);
		return new Thing("surface %d×%d".formatted(width, height), width * height * 4L);
	}

	static void print() {
		for (var part : List.of(Map.entry("buffers", all(Stock::buffer)), Map.entry("pictures", all(Stock::picture)),
				Map.entry("surfaces", all(Stock::surface)))) {
			var things = part.getValue();
			System.out.printf(Locale.ROOT, "STOCK %s: %d, %.1f MB%n", part.getKey(), things.size(),
					things.stream().mapToLong(Thing::bytes).sum() / 1e6);
			var groups = new TreeMap<String, long[]>();
			for (var thing : things) {
				var key = part.getKey().equals("buffers") && thing.bytes > 0 ? thing.kind + " of " + thing.bytes / 1000 + " kB"
						: thing.kind;
				var group = groups.computeIfAbsent(key, missing -> new long[2]);
				group[0]++;
				group[1] += thing.bytes;
			}
			groups.entrySet().stream().sorted(Comparator.comparingLong(group -> -group.getValue()[1])).limit(SHOWN)
					.forEach(group -> System.out.printf(Locale.ROOT, "STOCK   %d × %s, %.1f MB%n", group.getValue()[0], group.getKey(),
							group.getValue()[1] / 1e6));
		}
		// Parameters that a kind of texture does not have are no reason to complain later
		while (GL11C.glGetError() != GL11C.GL_NO_ERROR) {
			continue;
		}
	}
}
