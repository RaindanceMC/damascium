package de.raindancer118.damascium.engine;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.slf4j.LoggerFactory;

/**
 * Whether a resource pack has its own shaders for something that Damascium draws. Ours know nothing about them, so then Minecraft has to do
 * it.
 */
public final class ReplacedShaders {
	static final List<ResourceLocation> TERRAIN = files(Stream.concat(
			Stream.of("solid", "cutout_mipped", "cutout", "translucent", "tripwire")
					.flatMap(layer -> Stream.of(".json", ".vsh", ".fsh").map(end -> "core/rendertype_" + layer + end)),
			Stream.of("include/light.glsl", "include/fog.glsl")));
	static final List<ResourceLocation> RAIN = files(
			Stream.of("core/particle.json", "core/particle.vsh", "core/particle.fsh", "include/fog.glsl"));

	private static final ResourceLocation LIGHT = ResourceLocation.withDefaultNamespace("shaders/include/light.glsl");
	/** All that the terrain takes from there. The rest is about entities, and Moonlight brings its own of that to everybody. */
	private static final Pattern LIGHTMAP = Pattern.compile("vec4 minecraft_sample_lightmap\\([^)]*\\)\\s*\\{[^{}]*}");
	private static final Pattern RENAMES = Pattern.compile("#define\\s+(texture|clamp|vec2|minecraft_sample_lightmap)\\b");

	private static boolean terrain;
	private static boolean rain;

	private ReplacedShaders() {}

	private static List<ResourceLocation> files(Stream<String> names) {
		return names.map(name -> ResourceLocation.withDefaultNamespace("shaders/" + name)).toList();
	}

	/** Changes when resources are loaded. */
	public static boolean terrain() {
		return terrain;
	}

	static boolean rain() {
		return rain;
	}

	/**
	 * @param resources the ones in use from now on.
	 * @param minecrafts null for what Minecraft does not have
	 */
	public static void look(ResourceProvider resources, Function<ResourceLocation, IoSupplier<InputStream>> minecrafts) {
		terrain = isAnyReplaced(TERRAIN, "the terrain", resources, minecrafts);
		rain = isAnyReplaced(RAIN, "rain and snow", resources, minecrafts);
	}

	private static boolean isAnyReplaced(List<ResourceLocation> files, String what, ResourceProvider resources,
			Function<ResourceLocation, IoSupplier<InputStream>> minecrafts) {
		var first = files.stream().filter(file -> isReplaced(file, resources, minecrafts.apply(file))).findFirst();
		first.ifPresent(file -> LoggerFactory.getLogger("Damascium").warn("The resource pack {} has its own {}, so Minecraft draws {}",
				resources.getResource(file).map(resource -> resource.sourcePackId()).orElse("?"), file, what));
		return first.isPresent();
	}

	private static boolean isReplaced(ResourceLocation file, ResourceProvider resources, IoSupplier<InputStream> minecrafts) {
		var now = resources.getResource(file);
		if (now.isEmpty() || minecrafts == null) {
			return false;
		}
		try {
			var own = text(now.get()::open);
			var usual = text(minecrafts);
			return !own.equals(usual) && !(file.equals(LIGHT) && isSameLightmap(own, usual));
		} catch (IOException unreadable) {
			// Minecraft will complain about it
			return true;
		}
	}

	private static boolean isSameLightmap(String own, String usual) {
		var ours = LIGHTMAP.matcher(own);
		var theirs = LIGHTMAP.matcher(usual);
		return !RENAMES.matcher(own).find() && ours.find() && theirs.find()
				&& ours.group().replaceAll("\\s", "").equals(theirs.group().replaceAll("\\s", ""));
	}

	private static String text(IoSupplier<InputStream> file) throws IOException {
		try (var stream = file.get()) {
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8).replace("\r", "").strip();
		}
	}
}
