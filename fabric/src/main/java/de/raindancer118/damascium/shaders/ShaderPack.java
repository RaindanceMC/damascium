// What is read from where and which macros count there comes from Iris (ShaderPack, LGPL-3.0, https://github.com/IrisShaders/Iris).
package de.raindancer118.damascium.shaders;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * An opened shader pack. Changed options need a new one.
 *
 * <p>Only {@link #dimension} and {@link Program#translate} take long. They may run on any thread, and spread their work over the
 * ForkJoinPool that they are called in.
 */
public final class ShaderPack implements AutoCloseable {
	/** Has to grow whenever the translated shaders look different than before, because {@link #hash} goes into keys of caches. */
	private static final int VERSION = 2;
	/** The files of a {@link Pass} and the compute shaders of the shadow and the final program. */
	private static final Pattern PROGRAM = Pattern
			.compile("(begin|shadowcomp|prepare|deferred|composite)([1-9]\\d?)?(\\.(vsh|tcs|tes|gsh|fsh)|(_[a-z])?\\.csh)"
					+ "|setup([1-9]\\d?)?\\.csh|(shadow|final)(_[a-z])?\\.csh");
	private static final String DIMENSION = "dimension.";
	/** A pack sees this macro while there is terrain beyond the render distance, no matter who draws it. */
	public static final String DISTANT = "DISTANT_HORIZONS";
	/** COLOR_SPACE_ macros by their value. */
	private static final List<String> COLOR_SPACES = List.of("SRGB", "DCI_P3", "DISPLAY_P3", "REC2020", "ADOBE_RGB");
	/** The files of every {@link ProgramId}. */
	private static final Set<String> WORLD_PROGRAMS = new HashSet<>();

	static {
		for (var id : ProgramId.values()) {
			for (var stage : Stage.values()) {
				if (stage != Stage.COMPUTE) {
					WORLD_PROGRAMS.add(id.file + stage.ending);
				}
			}
		}
	}

	/** How a texture of the pack is read between and beyond its pixels. */
	public record Filter(boolean blur, boolean clamp, boolean mipmap) {}

	private final PackSource source;
	private final Warnings warnings = new Warnings();
	/** What a pack sees in dimension.properties, before anything is known about it. */
	private final Macros standard;
	/** What its shaders see. */
	private final Macros shaderMacros;
	private final Set<Feature> features = EnumSet.noneOf(Feature.class);
	/** By path, as they are in the pack. */
	private final Map<String, SourceFile> files = new LinkedHashMap<>();
	/** By path, with the chosen options in them. */
	private final Map<String, Unit> units = new ConcurrentHashMap<>();
	/** Folders by dimension, "*" is for the ones that are not in here. */
	private final Map<String, String> folders = new HashMap<>();
	/** The files in each of the folders that are programs. Others may lie there as well. */
	private final Map<String, List<String>> programs = new HashMap<>();
	/** Programs that do not run with these options, named like "world0/composite". */
	private final Set<String> disabled = new HashSet<>();
	private final Options options;
	private final LiveOptions live = new LiveOptions();
	private final PackProperties properties;
	private final Profiles profiles;
	private final Menu menu;
	private final Ids ids;
	private volatile boolean closed;

	private ShaderPack(PackSource source, Map<String, String> saved, Macros standard, Set<Feature> usable, Set<String> live,
			boolean hidesDistant) throws IOException {
		this.source = source;
		this.standard = standard;
		findDimensions();
		findPrograms();
		if (hidesDistant && !knowsDistant()) {
			standard.remove(DISTANT);
		}
		options = new Options(files.values(), saved, warnings);
		properties = readProperties(usable);

		shaderMacros = standard.copy();
		if (properties.flag("supportsColorCorrection", false)) {
			COLOR_SPACES.forEach(space -> shaderMacros.define("COLOR_SPACE_" + space, String.valueOf(COLOR_SPACES.indexOf(space))));
		}
		readFeatures(usable);

		profiles = new Profiles(properties.profiles, options, warnings);
		findDisabledPrograms();
		menu = new Menu(properties, options, warnings);

		var idMacros = shaderMacros.filled();
		options.defineIn(idMacros);
		ids = new Ids(preprocessed("/block.properties", idMacros), preprocessed("/item.properties", idMacros),
				preprocessed("/entity.properties", idMacros), warnings);
		makeLive(live);
	}

	/**
	 * @param path a zip or a folder
	 * @param saved values of options that the player changed, see {@link #settings}
	 * @param standard the macros of {@link StandardMacros} and whatever else is known about the game
	 * @param usable what the driver and the renderer can do
	 * @param live options that {@link #change} should be able to change, where that works
	 * @param hidesDistant whether a pack that does not {@link #knowsDistant} should not see {@link #DISTANT} either
	 */
	public static ShaderPack open(Path path, Map<String, String> saved, Macros standard, Set<Feature> usable, Set<String> live,
			boolean hidesDistant) throws IOException {
		var source = PackSource.open(path);
		try {
			return new ShaderPack(source, saved, standard, usable, live, hidesDistant);
		} catch (IOException | RuntimeException failed) {
			source.close();
			throw failed;
		}
	}

	public static ShaderPack open(Path path, Map<String, String> saved, Macros standard, Set<Feature> usable) throws IOException {
		return open(path, saved, standard, usable, Set.of(), false);
	}

	/** Reads the changed options that Iris and OptiFine keep in a .txt next to the pack. */
	public static Map<String, String> settings(Path file) throws IOException {
		return Files.exists(file) ? Pairs.read(Files.readString(file, StandardCharsets.UTF_8)) : Map.of();
	}

	public Options options() {
		return options;
	}

	/** What {@link #change} has power over. */
	public LiveOptions live() {
		return live;
	}

	/**
	 * Changes options while the pack is in use.
	 * @return false if it has to be opened again for that, then nothing has changed
	 */
	public boolean change(Map<String, String> changes) {
		boolean areAllLive = changes.entrySet().stream()
				.allMatch(change -> live.uniform(change.getKey()) != null || change.getValue().equals(options.value(change.getKey())));
		return areAllLive && live.change(changes);
	}

	public PackProperties properties() {
		return properties;
	}

	public Profiles profiles() {
		return profiles;
	}

	public Menu menu() {
		return menu;
	}

	public Ids ids() {
		return ids;
	}

	/** What the pack asked for and gets. */
	public Set<Feature> features() {
		return Set.copyOf(features);
	}

	/** What is wrong with the pack, but does not keep it from running. */
	public List<String> warnings() {
		return warnings.all();
	}

	/** Names of options and their values, e.g. for "en_us". Empty if there is no such language. */
	public Map<String, String> language(String code) throws IOException {
		for (var name : source.list("/lang")) {
			if (name.toLowerCase(Locale.ROOT).equals(code + ".lang")) {
				return Pairs.read(new String(source.read("/lang/" + name), StandardCharsets.UTF_8));
			}
		}
		return Map.of();
	}

	/** The bytes of a texture or a storage buffer. */
	public byte[] file(String path) throws IOException {
		return source.read(PackPath.normalize(path));
	}

	/**
	 * From the .mcmeta next to the texture. Without one a picture is sharp and repeated, raw data the opposite. Smaller versions of it are
	 * something that only Damascium knows, elsewhere {@code mipmap} is ignored.
	 */
	public Filter filter(TextureSource texture) throws IOException {
		boolean raw = texture.raw() != null;
		String path = texture.path() + ".mcmeta";
		if (texture.fromGame() || !source.isFile(path)) {
			return new Filter(raw, raw, false);
		}
		var tokens = List.of(Lexer.tokens(new String(source.read(path), StandardCharsets.UTF_8)));
		return new Filter(setting(tokens, "blur", raw), setting(tokens, "clamp", raw), setting(tokens, "mipmap", false));
	}

	private static boolean setting(List<Token> tokens, String name, boolean otherwise) {
		for (int i = 0; i + 3 < tokens.size(); i++) {
			// "name": true
			if (tokens.get(i).is(name) && tokens.get(i + 2).is(":")) {
				return tokens.get(i + 3).is("true");
			}
		}
		return otherwise;
	}

	/**
	 * Where the programs of a dimension like "minecraft:the_nether" come from. The same folder means the same programs. Asked in every
	 * frame.
	 */
	public String folder(String dimension) {
		String folder = folders.get(dimension);
		if (folder != null && !programs.get(folder).isEmpty()) {
			return folder;
		}
		return folders.getOrDefault("*", "/");
	}

	/** Whether the pack has programs for terrain beyond the render distance, in any dimension. */
	public boolean knowsDistant() {
		return programs.values().stream().flatMap(List::stream).anyMatch(name -> name.startsWith(ProgramId.DH_TERRAIN.file + "."));
	}

	/** Reads all programs of a dimension. */
	public Dimension dimension(String id) {
		if (closed) {
			throw new IllegalStateException("The pack is closed");
		}
		String folder = folder(id);
		var sources = sources(folder);
		while (live.settle()) {
			units.clear();
			sources = sources(folder);
		}
		return new Dimension(folder, sources, properties, warnings);
	}

	private Map<String, Preprocessor.Result> sources(String folder) {
		return programs.get(folder).parallelStream().filter(name -> !isDisabled(folder, name)).collect(
				Collectors.toConcurrentMap(Function.identity(),
						name -> Preprocessor.glsl(unit(PackPath.resolve(folder, name)), this::unit, shaderMacros, live, warnings)));
	}

	private void makeLive(Set<String> names) throws IOException {
		for (var name : names) {
			if (options.get(name) != null) {
				live.add(options.get(name), options.value(name));
			}
		}
		for (var file : List.of("/shaders.properties", "/block.properties", "/item.properties", "/entity.properties")) {
			live.fixNamesIn(text(file));
		}
		// With other values it may be another profile
		profiles.all().stream().filter(profile -> !profile.disabled().isEmpty()).flatMap(profile -> profile.values().keySet().stream())
				.forEach(live::fix);
	}

	/** Changes with the pack, its options, the macros, the features and the translation. */
	public String hash() throws IOException {
		var hash = Shader.sha256();
		source.digest(hash);
		for (var part : List.of(VERSION, new TreeMap<>(options.changed()), features, shaderMacros.list())) {
			hash.update((part + "\n").getBytes(StandardCharsets.UTF_8));
		}
		return HexFormat.of().formatHex(hash.digest());
	}

	/**
	 * Lets go of the files. Everything but {@link #dimension}, {@link #file}, {@link #filter}, {@link #language} and {@link #hash} still
	 * works.
	 */
	@Override
	public void close() {
		closed = true;
		files.clear();
		units.clear();
		source.close();
	}

	/** Or null if there is no such file. */
	private String text(String path, Charset charset) throws IOException {
		return source.isFile(path) ? new String(source.read(path), charset) : null;
	}

	/** For .properties files, whose encoding is older than UTF-8. */
	private String text(String path) throws IOException {
		return text(path, StandardCharsets.ISO_8859_1);
	}

	private String preprocessed(String path, String text, Macros macros) {
		return Preprocessor.properties(Unit.properties(SourceFile.of(path, text), warnings), macros, warnings);
	}

	private String preprocessed(String path, Macros macros) throws IOException {
		String text = text(path);
		return text == null ? null : preprocessed(path, text, macros);
	}

	/** Which folder belongs to which dimension, from dimension.properties or from the names of the folders. */
	private void findDimensions() throws IOException {
		String text = preprocessed("/dimension.properties", standard);
		if (text != null) {
			Pairs.read(text).forEach((key, value) -> {
				if (key.startsWith(DIMENSION)) {
					for (var name : value.trim().split("\\s+")) {
						folders.put(name.equals("*") ? name : Ids.withNamespace(name),
								PackPath.normalize(key.substring(DIMENSION.length())));
					}
				}
			});
		}
		if (folders.isEmpty()) {
			var names = source.list("/");
			if (names.contains("world0")) {
				folders.put("minecraft:overworld", "/world0");
				folders.put("*", "/world0");
			}
			if (names.contains("world-1")) {
				folders.put("minecraft:the_nether", "/world-1");
			}
			if (names.contains("world1")) {
				folders.put("minecraft:the_end", "/world1");
			}
		}
		folders.putIfAbsent("*", "/");
	}

	/** Lists the programs of every dimension and reads their files. */
	private void findPrograms() throws IOException {
		for (var folder : new HashSet<>(folders.values())) {
			var names = source.list(folder).stream().filter(name -> WORLD_PROGRAMS.contains(name) || PROGRAM.matcher(name).matches())
					.toList();
			programs.put(folder, names);
			for (var name : names) {
				readWithIncludes(PackPath.resolve(folder, name));
			}
		}
	}

	private PackProperties readProperties(Set<Feature> usable) throws IOException {
		var macros = standard.filled();
		usable.forEach(feature -> macros.define("IRIS_FEATURE_" + feature, "1"));
		options.defineIn(macros);
		String text = text("/shaders.properties");
		return new PackProperties(text == null ? "" : preprocessed("/shaders.properties", text, macros), text == null ? "" : text,
				warnings);
	}

	private void findDisabledPrograms() {
		var profile = profiles.current(options);
		if (profile != null) {
			disabled.addAll(profile.disabled());
		}
		properties.enabled.forEach((program, condition) -> {
			if (!holds(condition)) {
				disabled.add(program);
			}
		});
	}

	private boolean isDisabled(String folder, String file) {
		boolean tessellation = file.endsWith(Stage.CONTROL.ending) || file.endsWith(Stage.EVALUATION.ending);
		return tessellation && !features.contains(Feature.TESSELLATION_SHADERS)
				|| disabled.contains(PackPath.resolve(folder, file.substring(0, file.lastIndexOf('.'))).substring(1));
	}

	/** Options may stand in every file that a program can include, even if it is switched off right now. */
	private void readWithIncludes(String path) throws IOException {
		if (files.containsKey(path)) {
			return;
		}
		String text = text(path, StandardCharsets.UTF_8);
		if (text == null) {
			return;
		}
		var file = SourceFile.of(path, text);
		files.put(path, file);
		for (var line : file.lines()) {
			int start = line.indexOf('#');
			if (start >= 0 && line.startsWith("#include", start) && line.substring(0, start).isBlank()) {
				readWithIncludes(PackPath.resolve(PackPath.parent(path), Unit.target(line)));
			}
		}
	}

	/** A file with the chosen options in it. Files that no program includes directly are only read here. */
	private Unit unit(String path) {
		return units.computeIfAbsent(path, any -> {
			var file = files.get(path);
			try {
				if (file == null) {
					String text = text(path, StandardCharsets.UTF_8);
					if (text == null) {
						throw new PackException("There is no file " + path);
					}
					file = SourceFile.of(path, text);
				}
				return Unit.glsl(options.apply(file, live), warnings);
			} catch (IOException broken) {
				throw new PackException("Cannot read " + path, broken);
			}
		});
	}

	/** Takes the features that the pack asks for, or gives up if something is missing that it requires. */
	private void readFeatures(Set<Feature> possible) {
		var usable = EnumSet.noneOf(Feature.class);
		usable.addAll(possible);
		var missing = new ArrayList<String>();
		for (var name : properties.requiredFeatures) {
			var feature = Feature.of(name);
			if (usable.contains(feature)) {
				features.add(feature);
			} else {
				missing.add(name);
			}
		}
		if (!missing.isEmpty()) {
			throw new PackException("The pack needs what this computer or Damascium cannot do: " + String.join(", ", missing));
		}
		for (var name : properties.optionalFeatures) {
			var feature = Feature.of(name);
			if (usable.contains(feature)) {
				features.add(feature);
				shaderMacros.define("IRIS_FEATURE_" + name, "");
			}
		}
		if (!properties.storages.isEmpty() && !features.contains(Feature.SSBO)) {
			throw new PackException("The pack uses a bufferObject without SSBO in its iris.features");
		}
		if (!properties.images.isEmpty() && !features.contains(Feature.CUSTOM_IMAGES)) {
			throw new PackException("The pack uses an image without CUSTOM_IMAGES in its iris.features");
		}
	}

	/** A condition like "BLOOM && !(FAST || LOW)". What is no switch counts as true. */
	private boolean holds(String condition) {
		var tokens = new ArrayList<Token>();
		for (var token : Lexer.tokens(condition)) {
			if (token.isName() || token.kind() == Token.NUMBER) {
				boolean off = token.is("false") || token.is("0") || "false".equals(options.value(token.text()));
				tokens.add(new Token(Token.NUMBER, off ? "0" : "1", Token.SPACE));
			} else {
				tokens.add(token);
			}
		}
		var problems = new Warnings();
		boolean result = Condition.test(tokens, problems, "shaders.properties");
		problems.all().forEach(warnings::add);
		return result || !problems.all().isEmpty();
	}
}
