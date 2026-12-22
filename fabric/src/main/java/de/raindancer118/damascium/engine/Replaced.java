package de.raindancer118.damascium.engine;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.slf4j.LoggerFactory;

/** Whether a resource pack has its own shaders for the terrain. Ours know nothing about them, so then Minecraft has to draw it. */
public final class Replaced {
	static final List<ResourceLocation> FILES = Stream.concat(
		Stream.of("solid", "cutout_mipped", "cutout", "translucent", "tripwire").flatMap(layer -> Stream.of(".json", ".vsh", ".fsh").map(end -> "core/rendertype_" + layer + end)),
		Stream.of("include/light.glsl", "include/fog.glsl")).map(file -> ResourceLocation.withDefaultNamespace("shaders/" + file)).toList();

	private static boolean terrain;

	private Replaced() {
	}

	/** Changes when resources are loaded. */
	public static boolean terrain() {
		return terrain;
	}

	/** @param resources the ones in use from now on. @param minecrafts null for what Minecraft does not have */
	public static void look(ResourceProvider resources, Function<ResourceLocation, IoSupplier<InputStream>> minecrafts) {
		var first = FILES.stream().filter(file -> isReplaced(file, resources, minecrafts.apply(file))).findFirst();
		terrain = first.isPresent();
		first.ifPresent(file -> LoggerFactory.getLogger("Damascium").warn("The resource pack {} has its own {}, so Minecraft draws the terrain",
			resources.getResource(file).map(resource -> resource.sourcePackId()).orElse("?"), file));
	}

	private static boolean isReplaced(ResourceLocation file, ResourceProvider resources, IoSupplier<InputStream> minecrafts) {
		var now = resources.getResource(file);
		if (now.isEmpty() || minecrafts == null) {
			return false;
		}
		try {
			return !text(now.get()::open).equals(text(minecrafts));
		} catch (IOException unreadable) {
			// Minecraft will complain about it
			return true;
		}
	}

	private static String text(IoSupplier<InputStream> file) throws IOException {
		try (var stream = file.get()) {
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8).replace("\r", "").strip();
		}
	}
}
