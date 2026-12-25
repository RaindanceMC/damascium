// Which macros there are comes from Iris (StandardMacros, IrisDefines, LGPL-3.0, https://github.com/IrisShaders/Iris).
package de.raindancer118.damascium.shaders;

import java.util.Collection;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The macros that every pack expects, and IS_DAMASCIUM for those that use what only we have. BIOME_ names, MC_MIPMAP_LEVEL and
 * DISTANT_HORIZONS are left to the caller.
 */
public final class StandardMacros {
	private static final Pattern VERSION = Pattern.compile("(\\d+)\\.(\\d+)(?:\\.(\\d+))?");
	/** Of biomes, by the number behind CAT_. */
	private static final String[] CATEGORIES = {"NONE", "TAIGA", "EXTREME_HILLS", "JUNGLE", "MESA", "PLAINS", "SAVANNA", "ICY", "THE_END",
		"BEACH", "FOREST", "OCEAN", "DESERT", "RIVER", "SWAMP", "MUSHROOM", "NETHER", "MOUNTAIN", "UNDERGROUND"};
	/** What Distant Horizons calls its materials, by the number behind DH_BLOCK_. */
	private static final String[] DISTANT_BLOCKS = {"UNKNOWN", "LEAVES", "STONE", "WOOD", "METAL", "DIRT", "LAVA", "DEEPSLATE", "SNOW",
		"SAND", "TERRACOTTA", "NETHER_STONE", "WATER", "GRASS", "AIR", "ILLUMINATED"};
	/** How the name that the driver gives begins, and what the macro calls it. */
	private static final String[] VENDORS = {"ati ATI", "intel INTEL", "nvidia NVIDIA", "amd AMD", "x.org XORG"};
	private static final String[] RENDERERS = {"amd RADEON", "ati RADEON", "radeon RADEON", "gallium GALLIUM", "intel INTEL",
		"geforce GEFORCE", "nvidia GEFORCE", "quadro QUADRO", "nvs QUADRO", "mesa MESA", "apple APPLE"};

	private StandardMacros() {}

	/**
	 * @param minecraft like "1.21.1"
	 * @param iris the version of Iris to be taken for, packs switch features with it
	 * @param system "WINDOWS", "LINUX", "MAC" or "UNKNOWN"
	 * @param gl what glGetString(GL_VERSION) says, the next three likewise
	 */
	public static Macros of(String minecraft, String iris, String system, String gl, String glsl, String vendor, String renderer,
			Collection<String> extensions) {
		var macros = new Macros();
		macros.define("MC_VERSION", gameVersion(minecraft));
		macros.define("IRIS_VERSION", gameVersion(iris));
		macros.define("MC_GL_VERSION", glVersion(gl));
		macros.define("MC_GLSL_VERSION", glVersion(glsl));
		macros.define("MC_OS_" + system, "");
		macros.define("MC_GL_VENDOR_" + brand(vendor, VENDORS), "");
		macros.define("MC_GL_RENDERER_" + brand(renderer, RENDERERS), "");
		macros.define("IS_IRIS", "");
		macros.define("IS_DAMASCIUM", "");
		macros.define("IRIS_HAS_TRANSLUCENCY_SORTING", "");
		macros.define("IRIS_TAG_SUPPORT", "2");
		macros.define("MC_NORMAL_MAP", "");
		macros.define("MC_SPECULAR_MAP", "");
		macros.define("MC_RENDER_QUALITY", "1.0");
		macros.define("MC_SHADOW_QUALITY", "1.0");
		macros.define("MC_HAND_DEPTH", "0.125");
		macros.define("PPT_NONE", "0");
		macros.define("PPT_RAIN", "1");
		macros.define("PPT_SNOW", "2");
		for (var extension : extensions) {
			macros.define("MC_" + extension, "");
		}
		for (var stage : RenderStage.values()) {
			macros.define("MC_RENDER_STAGE_" + stage, String.valueOf(stage.ordinal()));
		}
		for (int i = 0; i < CATEGORIES.length; i++) {
			macros.define("CAT_" + CATEGORIES[i], String.valueOf(i));
		}
		for (int i = 0; i < DISTANT_BLOCKS.length; i++) {
			macros.define("DH_BLOCK_" + DISTANT_BLOCKS[i], String.valueOf(i));
		}
		return macros;
	}

	/**
	 * What packs know about the surfaces of the resource packs.
	 *
	 * @param format like "lab-pbr/1.3", its version may be missing
	 */
	public static void addSurfaces(Macros macros, String format) {
		String name = "MC_TEXTURE_FORMAT_";
		for (var part : format.trim().toUpperCase(Locale.ROOT).split("/", 2)) {
			name += part.replaceAll("[^A-Z0-9]", "_");
			macros.define(name, "");
			name += "_";
		}
	}

	/** 12101 for "1.21.1". */
	static String gameVersion(String version) {
		var match = VERSION.matcher(version);
		if (!match.find()) {
			throw new IllegalArgumentException("No version: " + version);
		}
		return match.group(1) + twoDigits(match.group(2)) + (match.group(3) == null ? "00" : twoDigits(match.group(3)));
	}

	private static String twoDigits(String number) {
		return number.length() == 1 ? "0" + number : number;
	}

	/** 460 for "4.6.0 NVIDIA 595.80" as well as for "4.60 NVIDIA". */
	static String glVersion(String version) {
		var match = VERSION.matcher(version);
		if (!match.find()) {
			throw new IllegalArgumentException("No version: " + version);
		}
		String digits = match.group(1) + match.group(2) + (match.group(3) == null ? "" : match.group(3));
		return (digits + "0").substring(0, 3);
	}

	private static String brand(String text, String[] brands) {
		String lower = text.toLowerCase(Locale.ROOT);
		for (var brand : brands) {
			int space = brand.indexOf(' ');
			if (lower.startsWith(brand.substring(0, space))) {
				return brand.substring(space + 1);
			}
		}
		return "OTHER";
	}
}
