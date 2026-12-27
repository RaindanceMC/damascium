package de.raindancer118.damascium.duel;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.GpuTexture;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

/** What fills the graphics card, with -Dduel.card=true: every buffer and picture of the game by its name, whoever asked for it. */
public final class CardMemory {
	private static final boolean IS_ON = Boolean.getBoolean("duel.card");
	private static final double MEGABYTE = 1 << 20;
	private static final Map<GpuBuffer, String> BUFFERS = new IdentityHashMap<>();
	private static final Map<GpuTexture, String> PICTURES = new IdentityHashMap<>();
	private static Supplier<String> heaps;

	private CardMemory() {}

	/** @param all tells about the memory as a whole */
	public static synchronized void add(Supplier<String> all, String name, GpuBuffer buffer) {
		if (IS_ON) {
			heaps = all;
			BUFFERS.put(buffer, group(name));
		}
	}

	/** The same for a picture. */
	public static synchronized void add(Supplier<String> all, String name, GpuTexture picture) {
		if (IS_ON) {
			heaps = all;
			PICTURES.put(picture, group(name));
		}
	}

	/** Those of a ring and the like count as one. */
	private static String group(String name) {
		return name == null || name.isEmpty() ? "without a name" : name.replaceAll("\\s*#?\\d+$", "");
	}

	private static long bytes(GpuTexture picture) {
		long texels = 0;
		for (int level = 0; level < picture.getMipLevels(); level++) {
			texels += (long) picture.getWidth(level) * picture.getHeight(level);
		}
		return texels * picture.getDepthOrLayers() * picture.getFormat().blockSize();
	}

	static synchronized void print(String key) {
		if (!IS_ON || heaps == null) {
			return;
		}
		BUFFERS.keySet().removeIf(GpuBuffer::isClosed);
		PICTURES.keySet().removeIf(GpuTexture::isClosed);
		var sums = new TreeMap<String, Long>();
		boolean isOurs = Loader.isLoaded("damascium");
		BUFFERS.forEach((buffer, name) -> sums.merge(name, isOurs ? ComputeDevice.filled(buffer) : buffer.size(), Long::sum));
		PICTURES.forEach((picture, name) -> sums.merge("picture " + name, bytes(picture), Long::sum));
		System.out.println("DUEL %-22s card %s".formatted(key, isOurs ? Switches.sections() : "without us"));
		sums.entrySet().stream().filter(part -> part.getValue() >= MEGABYTE).sorted(Map.Entry.<String, Long>comparingByValue().reversed())
				.forEach(part -> System.out
						.println("DUEL %-22s card   %-48s %7.1f MB".formatted(key, part.getKey(), part.getValue() / MEGABYTE)));
		double small = sums.values().stream().filter(bytes -> bytes < MEGABYTE).mapToLong(bytes -> bytes).sum() / MEGABYTE;
		System.out.println("DUEL %-22s card   %-48s %7.1f MB".formatted(key, "smaller ones", small));
		System.out.println("DUEL %-22s card   %s".formatted(key, heaps.get()));
	}
}
