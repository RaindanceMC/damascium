package de.raindancer118.damascium.shaders;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** A translated program, ready for the driver: its GLSL and everything that has to be known about it to draw with it. */
public final class Shader {
	/** The declaration of a uniform that is a single number. */
	private static final Pattern NUMBER = Pattern.compile("\\buniform\\s+(?:(?:lowp|mediump|highp)\\s+)?(float|int|bool)\\s+(\\w+)\\s*;");

	/**
	 * A uniform that the program uses.
	 *
	 * @param size 1 without an array, 0 if the size is an expression
	 * @param layout like "layout(rgba16f, binding = 2)", or an empty text
	 */
	public record Uniform(String type, String name, int size, String layout) {}

	/** By stage, core profile GLSL. */
	public final Map<Stage, String> sources = new EnumMap<>(Stage.class);
	/** Numbers, vectors and matrices. */
	public final List<Uniform> uniforms = new ArrayList<>();
	/** Textures that are read through a sampler. */
	public final List<Uniform> samplers = new ArrayList<>();
	/** Textures that the program may write to. */
	public final List<Uniform> images = new ArrayList<>();
	/** Uniform and shader storage blocks, the type is "uniform" or "buffer". */
	public final List<Uniform> blocks = new ArrayList<>();
	/** Which outputs the fragment shader writes, {@link Program#drawBuffers} says what they mean. */
	public final TreeSet<Integer> outputs = new TreeSet<>();
	/** The fragment shader of {@link #depthOnly}, null if there is none. */
	String depthFragment;

	/** Whether triangles are made after the vertex shader, wherever the pack wants them. */
	public boolean reshapes() {
		return sources.containsKey(Stage.GEOMETRY);
	}

	/**
	 * A key for compiled programs, only together with the driver. Programs that a changed option does not touch keep theirs, so they do not
	 * have to be compiled again.
	 */
	public String hash() {
		var hash = sha256();
		sources.forEach((stage, source) -> hash.update((stage + " " + source.length() + "\n" + source).getBytes(StandardCharsets.UTF_8)));
		return HexFormat.of().formatHex(hash.digest());
	}

	static MessageDigest sha256() {
		try {
			return MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	/**
	 * The same program without colors, for inputs with {@link Inputs#depthFirst}. It throws away the same pixels and writes the same depth.
	 *
	 * @return null if it could not, because the fragment shader stores something or reads what is drawn to in the meantime
	 */
	public Shader depthOnly() {
		if (depthFragment == null) {
			return null;
		}
		var depth = copy();
		depth.sources.put(Stage.FRAGMENT, depthFragment);
		return depth;
	}

	/**
	 * The same program with constants instead of some uniforms.
	 *
	 * @param numbers what these uniforms are, by their name
	 * @return null if it has none of them
	 */
	public Shader withConstants(Map<String, Float> numbers) {
		var constant = copy();
		constant.sources.replaceAll((stage, source) -> NUMBER.matcher(source).replaceAll(uniform -> {
			var number = numbers.get(uniform.group(2));
			return number == null || !Float.isFinite(number) ? uniform.group()
					: "const " + uniform.group(1) + " " + uniform.group(2) + " = " + literal(uniform.group(1), number) + ";";
		}));
		return constant.sources.equals(sources) ? null : constant;
	}

	/** Like OpenGL turns the number of a uniform into its type. */
	private static String literal(String type, float number) {
		return switch (type) {
			case "int" -> String.valueOf((int) number);
			case "bool" -> String.valueOf((int) number != 0);
			default -> String.valueOf(number);
		};
	}

	private Shader copy() {
		var copy = new Shader();
		copy.sources.putAll(sources);
		copy.uniforms.addAll(uniforms);
		copy.samplers.addAll(samplers);
		copy.images.addAll(images);
		copy.blocks.addAll(blocks);
		return copy;
	}

	void add(Uniform uniform) {
		var list = listFor(uniform.type);
		// The stages of a program share their uniforms
		if (list.stream().noneMatch(other -> other.name.equals(uniform.name))) {
			list.add(uniform);
		}
	}

	private List<Uniform> listFor(String type) {
		if (type.equals("uniform") || type.equals("buffer")) {
			return blocks;
		}
		if (type.contains("sampler")) {
			return samplers;
		}
		return type.contains("image") ? images : uniforms;
	}
}
