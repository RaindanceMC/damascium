// What the keys of shaders.properties mean comes from Iris (ShaderProperties, LGPL-3.0, https://github.com/IrisShaders/Iris).
package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** shaders.properties: how the pack wants to be drawn. Programs are named like their files, without folder and ending. */
public final class PackProperties {
	/** @param x and y where it begins, both and the scale as a part of the screen */
	public record Viewport(float scale, float x, float y) {
		public static final Viewport FULL = new Viewport(1, 0, 0);
	}

	/** The size of a color buffer: relative values are parts of the screen, others pixels. */
	public record Size(float width, boolean relativeWidth, float height, boolean relativeHeight) {
		public int width(int screen) {
			return Math.max(1, (int) (relativeWidth ? screen * width : width));
		}

		public int height(int screen) {
			return Math.max(1, (int) (relativeHeight ? screen * height : height));
		}
	}

	/** Where glDispatchComputeIndirect finds the size of the work. */
	public record Indirect(int buffer, long offset) {}

	/** A shader storage buffer. If it is relative, the bytes count per pixel of the scaled screen. File may be null. */
	public record Storage(long bytes, boolean relative, float scaleX, float scaleY, String file) {}

	/**
	 * A texture that shaders write into.
	 *
	 * @param sampler under which name it is read, or null
	 * @param dimensions 1, 2 or 3
	 * @param relative width and height are parts of the screen
	 */
	public record Image(String name, String sampler, int dimensions, TextureFormat format, PixelData pixels, boolean clear,
			boolean relative, float width, float height, float depth) {}

	/** A line like "uniform.float.name = expression". Variables are only there for other expressions. */
	public record Custom(String type, String name, String expression, boolean uniform) {}

	/** The first eight color buffers under the names of the first shader mods. */
	public static final List<String> OLD_COLORS = List.of("gcolor", "gdepth", "gnormal", "composite", "gaux1", "gaux2", "gaux3", "gaux4");
	private static final String PROFILE = "profile.";
	private static final String SCREEN = "screen.";
	private static final String BUFFER = "buffer.";
	private static final String COLOR = "colortex";
	private static final String ENLARGED = "damascium.enlarged";
	private static final String SHIFT = "damascium.shift";
	private static final String SHADOW_PICTURES = "damascium.shadowPictures";
	private static final String PLAIN_WATER = "damascium.plainWater";
	private static final String FAR_PLANTS = "damascium.farPlants";
	private static final String SMOOTH_NORMALS = "damascium.smoothNormals";
	private static final int MOST_IMAGES = 16;
	private static final int LAST_STORAGE = 8;

	public final Map<String, Viewport> viewports = new HashMap<>();
	public final Map<String, AlphaTest> alphaTests = new HashMap<>();
	public final Map<String, Blend> blends = new HashMap<>();
	/** By program, then by color buffer. */
	public final Map<String, Map<Integer, Blend>> bufferBlends = new HashMap<>();
	/** By program, then by color buffer: whether it is swapped after the program, no matter what the program writes. */
	public final Map<String, Map<Integer, Boolean>> flips = new HashMap<>();
	public final Map<String, Indirect> indirects = new HashMap<>();
	public final Map<Integer, Size> sizes = new TreeMap<>();
	/**
	 * The color buffers for the picture that the pack has enlarged itself, none if it leaves that to us. Their size goes by the window, and
	 * so does what the program "final" draws into. All others go by the pixels that the player asked for.
	 */
	public final BitSet enlarged = new BitSet();
	/** The two uniforms of the pack by which it moves the whole picture, or none if it does not say. See TerrainPasses.shift */
	public final List<String> shift;
	/** For how many pictures in a row the pack is content with the same map of the shadows. */
	public final int shadowPictures;
	/** Whether dh_water gets the color of the biome alone, without the texture of water in it. */
	public final boolean hasPlainWater;
	/** The dhMaterialId by which it tells plants in the distance from everything else, 0 if they are leaves to it. */
	public final int farPlants;
	/** Whether gbuffers_entities blends the normals of the corners across a face. */
	public final boolean hasSmoothNormals;
	public final Map<Integer, Storage> storages = new TreeMap<>();
	/** By stage, then by the name of the sampler whose place they take. */
	public final Map<TextureStage, Map<String, List<TextureSource>>> textures = new HashMap<>();
	/** Samplers of the pack's own, there for every program. */
	public final Map<String, TextureSource> customTextures = new LinkedHashMap<>();
	/** Or null for the one that has to be calculated. */
	public TextureSource noise;
	public final List<Image> images = new ArrayList<>();
	public final List<Custom> customs = new ArrayList<>();
	public final List<String> requiredFeatures;
	public final List<String> optionalFeatures;
	/** Conditions on options, by program with its folder like "world0/composite". */
	final Map<String, String> enabled = new HashMap<>();
	final List<String> sliders;
	final Map<String, List<String>> profiles = new LinkedHashMap<>();
	/** The main screen has an empty name. */
	final Map<String, List<String>> screens = new LinkedHashMap<>();
	final Map<String, Integer> columns = new HashMap<>();
	private final Map<String, String> values;
	private final Warnings warnings;

	/**
	 * @param text after the preprocessor
	 * @param original before it: the menu is read from there, or the names of options would turn into their values
	 */
	PackProperties(String text, String original, Warnings warnings) {
		this.warnings = warnings;
		values = Pairs.read(text);
		var menu = Pairs.read(original);
		requiredFeatures = words(menu.get("iris.features.required"));
		optionalFeatures = words(menu.get("iris.features.optional"));
		sliders = words(menu.get("sliders"));
		menu.forEach(this::menu);
		for (var name : words(values.get(ENLARGED))) {
			enlarged.set(buffer(name));
		}
		shift = words(values.get(SHIFT));
		shadowPictures = number(SHADOW_PICTURES, 1);
		hasPlainWater = flag(PLAIN_WATER, false);
		farPlants = number(FAR_PLANTS, 0);
		hasSmoothNormals = flag(SMOOTH_NORMALS, false);
		values.forEach((key, value) -> {
			try {
				entry(key, value.trim());
			} catch (IllegalArgumentException | IndexOutOfBoundsException broken) {
				warnings.add("Cannot read " + key + " = " + value + " in shaders.properties");
			}
		});
	}

	/** Or null. For everything that has no field here, like "clouds" or "shadow.culling". */
	public String text(String key) {
		return values.get(key);
	}

	public boolean has(String key) {
		return values.containsKey(key);
	}

	/** Switches like "sun", "oldLighting" or "shadowEntities". */
	public boolean flag(String key, boolean otherwise) {
		String value = values.get(key);
		if (value == null) {
			return otherwise;
		}
		return switch (value.trim()) {
			case "true", "1" -> true;
			case "false", "0" -> false;
			default -> {
				warnings.add(key + " is neither true nor false in shaders.properties: " + value);
				yield otherwise;
			}
		};
	}

	/** Which clouds the game draws: "off", "fast", "fancy" or null for what the player set. */
	public String clouds() {
		return oneOf("clouds", "off", "fast", "fancy");
	}

	/**
	 * @return "false" to cull by distance only, "true" to keep what can throw a shadow into the picture, "reversed" to also keep everything
	 * that is around the player
	 */
	public String shadowCulling() {
		return oneOf("shadow.culling", "false", "true", "reversed");
	}

	/** When particles are drawn: "before", "mixed" or "after" the deferred programs, null if the pack does not say. */
	public String particles() {
		String ordering = oneOf("particles.ordering", "before", "mixed", "after");
		if (ordering != null) {
			return ordering;
		}
		if (has("separateEntityDraws")) {
			return "mixed";
		}
		return flag("particles.before.deferred", false) ? "before" : null;
	}

	/** Whether the game draws rain and snow themselves. */
	public boolean weather() {
		return !has("weather") || words(text("weather")).getFirst().equals("true");
	}

	/** Whether it draws the drops on the ground. */
	public boolean weatherParticles() {
		var words = words(text("weather"));
		return words.size() < 2 || words.get(1).equals("true");
	}

	private int number(String key, int otherwise) {
		String value = values.get(key);
		try {
			return value == null ? otherwise : Integer.parseInt(value.trim());
		} catch (NumberFormatException broken) {
			warnings.add(key + " is no number in shaders.properties: " + value);
			return otherwise;
		}
	}

	private String oneOf(String key, String... allowed) {
		String value = values.get(key);
		if (value == null) {
			return null;
		}
		String lower = value.trim().toLowerCase(Locale.ROOT);
		for (String one : allowed) {
			if (one.equals(lower)) {
				return one;
			}
		}
		warnings.add("Unknown value for " + key + " in shaders.properties: " + value);
		return null;
	}

	private static List<String> words(String value) {
		return value == null || value.isBlank() ? List.of() : List.of(value.trim().split("\\s+"));
	}

	/** One line about the settings screens. */
	private void menu(String key, String value) {
		if (key.startsWith(PROFILE)) {
			profiles.put(key.substring(PROFILE.length()), words(value));
		} else if (key.equals("screen")) {
			screens.put("", words(value));
		} else if (key.startsWith(SCREEN) && key.endsWith("columns")) {
			String screen = key.equals("screen.columns") ? "" : key.substring(SCREEN.length(), key.length() - ".columns".length());
			try {
				columns.put(screen, Integer.parseInt(value.trim()));
			} catch (NumberFormatException broken) {
				warnings.add(key + " is no number in shaders.properties: " + value);
			}
		} else if (key.startsWith(SCREEN)) {
			screens.put(key.substring(SCREEN.length()), words(value));
		}
	}

	/** One line about how the pack is drawn. What stands in front of the first dot says what it is about. */
	private void entry(String key, String value) {
		int dot = key.indexOf('.');
		if (dot < 0) {
			return;
		}
		String name = key.substring(dot + 1);
		String[] words = value.split("\\s+");
		switch (key.substring(0, dot)) {
			case "scale" -> viewports.put(name, viewport(words));
			case "size" -> size(name, words);
			case "alphaTest" -> alphaTests.put(name, known(AlphaTest.of(value)));
			case "blend" -> blend(name, value);
			case "indirect" -> indirects.put(name, new Indirect(Integer.parseInt(words[0]), Long.parseLong(words[1])));
			case "program" -> enabled.put(name.substring(0, name.lastIndexOf('.')), value);
			case "bufferObject" -> storage(Integer.parseInt(name), words);
			case "texture" -> texture(name, value);
			case "customTexture" -> customTextures.put(name, source(value));
			case "image" -> image(name, words);
			case "flip" -> {
				int buffer = name.lastIndexOf('.');
				flips.computeIfAbsent(name.substring(0, buffer), program -> new TreeMap<>())
						.put(buffer(name.substring(buffer + 1)), flag(key, true));
			}
			case "uniform", "variable" -> {
				String[] typeAndName = name.split("\\.");
				customs.add(new Custom(typeAndName[0], typeAndName[1], value, key.startsWith("uniform")));
			}
			default -> {
			}
		}
	}

	private static Viewport viewport(String[] words) {
		float scale = Float.parseFloat(words[0]);
		return words.length > 1 ? new Viewport(scale, Float.parseFloat(words[1]), Float.parseFloat(words[2])) : new Viewport(scale, 0, 0);
	}

	/** "buffer.colortex1". */
	private void size(String name, String[] words) {
		if (name.startsWith(BUFFER)) {
			sizes.put(buffer(name.substring(BUFFER.length())), new Size(Float.parseFloat(words[0]), words[0].contains("."),
					Float.parseFloat(words[1]), words[1].contains(".")));
		}
	}

	/** "gbuffers_water", or "gbuffers_water.colortex2" for one buffer. */
	private void blend(String name, String value) {
		int buffer = name.indexOf('.');
		if (buffer < 0) {
			blends.put(name, known(Blend.of(value)));
		} else {
			bufferBlends.computeIfAbsent(name.substring(0, buffer), program -> new TreeMap<>())
					.put(buffer(name.substring(buffer + 1)), known(Blend.of(value)));
		}
	}

	/** "noise" or something like "composite.colortex4". */
	private void texture(String name, String value) {
		if (name.equals("noise")) {
			noise = source(value);
			return;
		}
		int sampler = name.indexOf('.');
		var stage = known(TextureStage.of(name.substring(0, sampler)));
		textures.computeIfAbsent(stage, any -> new HashMap<>())
				.computeIfAbsent(withNumber(name.substring(sampler + 1).split("\\.")[0]), any -> new ArrayList<>()).add(source(value));
	}

	/**
	 * The texture that takes the place of a sampler in a stage, or null.
	 * @param type like "sampler3D"
	 */
	public TextureSource texture(TextureStage stage, String sampler, String type) {
		return textures.getOrDefault(stage, Map.of()).getOrDefault(withNumber(sampler), List.of()).stream()
				.filter(source -> source.fits(type)).reduce(null, (earlier, later) -> later);
	}

	/** Color buffers have two names, a pack may use one here and the other in its shaders. */
	private static String withNumber(String sampler) {
		int old = OLD_COLORS.indexOf(sampler);
		return old < 0 ? sampler : COLOR + old;
	}

	/** @throws IllegalArgumentException if there is nothing with the name that the pack wrote */
	private static <T> T known(T value) {
		if (value == null) {
			throw new IllegalArgumentException();
		}
		return value;
	}

	/** The number of a color buffer, also under the names of the first shader mods. */
	static int buffer(String name) {
		int old = OLD_COLORS.indexOf(name);
		if (old < 0 && !name.startsWith(COLOR)) {
			throw new IllegalArgumentException(name);
		}
		int number = old >= 0 ? old : Integer.parseInt(name.substring(COLOR.length()));
		if (number < 0 || number >= Directives.COLORS) {
			throw new IllegalArgumentException(name);
		}
		return number;
	}

	/** The bytes, then maybe the name of a file, or whether they count per pixel and for which part of the screen. */
	private void storage(int index, String[] words) {
		long bytes = Long.parseLong(words[0]);
		if (index < 0 || index > LAST_STORAGE) {
			throw new IllegalArgumentException();
		}
		if (bytes < 1) {
			return;
		}
		boolean screen = words.length > 2;
		storages.put(index, new Storage(bytes, screen && Boolean.parseBoolean(words[1]), screen ? Float.parseFloat(words[2]) : 0,
				screen ? Float.parseFloat(words[3]) : 0, words.length == 2 ? PackPath.normalize(words[1]) : null));
	}

	/** Sampler, pixel format, format, type, whether it is cleared, whether it is relative, then one to three sizes. */
	private void image(String name, String[] words) {
		if (images.size() == MOST_IMAGES) {
			warnings.add("Only " + MOST_IMAGES + " images are possible, " + name + " is one too many");
			return;
		}
		boolean relative = Boolean.parseBoolean(words[5]);
		int dimensions = relative ? 2 : words.length - 6;
		if (dimensions < 1 || dimensions > 3) {
			throw new IllegalArgumentException();
		}
		var size = new float[] {1, 1, 1};
		for (int i = 0; i < dimensions; i++) {
			size[i] = relative ? Float.parseFloat(words[6 + i]) : Integer.parseInt(words[6 + i]);
		}
		images.add(new Image(name, words[0].equals("none") ? null : words[0], dimensions, known(TextureFormat.of(words[2])),
				known(PixelData.of(words[1], words[3])), Boolean.parseBoolean(words[4]), relative, size[0], size[1], size[2]));
	}

	/** One word is a picture, more describe raw data: file, target, format, one to three sizes, pixel format and type. */
	private static TextureSource source(String value) {
		String[] words = value.trim().split("\\s+");
		String path = words[0].indexOf(':') >= 0 ? words[0] : PackPath.normalize(words[0]);
		if (words.length == 1) {
			return new TextureSource(path, null);
		}
		String target = words[1].toUpperCase(Locale.ROOT);
		int dimensions = words.length - 5;
		if (dimensions < 1 || dimensions > 3 || !List.of("TEXTURE_1D", "TEXTURE_2D", "TEXTURE_3D", "TEXTURE_RECTANGLE").contains(target)) {
			throw new IllegalArgumentException();
		}
		var size = new int[] {1, 1, 1};
		for (int i = 0; i < dimensions; i++) {
			size[i] = Integer.parseInt(words[3 + i]);
			if (size[i] < 1) {
				throw new IllegalArgumentException();
			}
		}
		return new TextureSource(path, new TextureSource.Raw(target, known(TextureFormat.of(words[2])), size[0], size[1], size[2],
				known(PixelData.of(words[3 + dimensions], words[4 + dimensions]))));
	}
}
