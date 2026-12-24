// Which constants of a shader the loader listens to comes from Iris (PackDirectives, LGPL-3.0, https://github.com/IrisShaders/Iris).
package de.raindancer118.damascium.shaders;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Settings that a pack writes into its fragment shaders, like "const int shadowMapResolution = 2048;" */
public final class Directives {
	static final int COLORS = 16;
	static final int SHADOW_COLORS = 8;

	/** One "const type name = value;" */
	record Constant(String type, String name, String value) {
		boolean flag() {
			return switch (value) {
				case "true" -> true;
				case "false" -> false;
				default -> throw new IllegalArgumentException();
			};
		}

		/** The numbers in something like "vec4(0.0, 0.0, 0.0, 1.0)" */
		float[] vector(int length) {
			int open = value.indexOf('(');
			if (!value.startsWith(type) || open < 0 || !value.endsWith(")")) {
				throw new IllegalArgumentException();
			}
			String[] parts = value.substring(open + 1, value.length() - 1).split(",");
			if (parts.length != length) {
				throw new IllegalArgumentException();
			}
			var numbers = new float[length];
			for (int i = 0; i < length; i++) {
				numbers[i] = Float.parseFloat(parts[i].trim());
			}
			return numbers;
		}
	}

	/** A texture that programs draw into */
	public static final class Buffer {
		public TextureFormat format = TextureFormat.RGBA;
		public boolean clear = true;
		/** Null means the color of the fog for buffer 0, white for 1 and for the shadow, black without alpha for the rest */
		public float[] clearColor;
		/** Only used for the shadow. Color buffers get their mipmaps per program, see {@link Program#mipmaps}. */
		public boolean mipmap;
		public boolean nearest;
		/** Read with a comparison in sampler2DShadow */
		public boolean compare;

		/** @return whether programs read both in the same way */
		public boolean isReadLike(Buffer other) {
			return mipmap == other.mipmap && nearest == other.nearest && compare == other.compare;
		}
	}

	public final Buffer[] colors = buffers(COLORS);
	public final Buffer[] shadowColors = buffers(SHADOW_COLORS);
	/** shadowtex0 and shadowtex1 */
	public final Buffer[] shadowDepths = buffers(2);
	public int noiseResolution = 256;
	public float sunPathRotation;
	public float ambientOcclusionLevel = 1;
	/** Tenths of a second until the values are half way there */
	public float wetnessHalfLife = 600;
	public float drynessHalfLife = 200;
	public float eyeBrightnessHalfLife = 10;
	public float centerDepthHalfLife = 1;
	public int shadowResolution = 1024;
	public float shadowDistance = 160;
	/** The angle of a perspective shadow, 0 for a parallel one */
	public float shadowFov;
	public float shadowNear = -100.05F;
	public float shadowFar = 156;
	public float shadowDistanceRenderMul = -1;
	/** Whether the pack chose shadowDistanceRenderMul itself */
	public boolean shadowDistanceIsExplicit;
	public float entityShadowDistanceMul = 1;
	public float shadowIntervalSize = 2;
	public float voxelDistance;

	private static Buffer[] buffers(int count) {
		var buffers = new Buffer[count];
		for (int i = 0; i < count; i++) {
			buffers[i] = new Buffer();
		}
		return buffers;
	}

	/** The constants of a source, those hidden in comments as well. They have to begin their line and end on it. */
	static List<Constant> constants(List<Token> tokens) {
		var found = new ArrayList<Constant>();
		for (int i = 0; i < tokens.size(); i++) {
			var token = tokens.get(i);
			if (token.kind() == Token.HINT && token.text().startsWith("const")) {
				add(found, List.of(Lexer.tokens(token.text())), 0);
			} else if ((i == 0 || token.gap() == Token.LINE) && token.is("const")) {
				add(found, tokens, i);
			}
		}
		return found;
	}

	private static void add(List<Constant> found, List<Token> tokens, int start) {
		if (start + 5 >= tokens.size() || !tokens.get(start + 1).isName() || !tokens.get(start + 2).isName()
				|| !tokens.get(start + 3).is("=")) {
			return;
		}
		String type = tokens.get(start + 1).text();
		if (!List.of("int", "float", "bool", "vec2", "ivec3", "vec4").contains(type)) {
			return;
		}
		for (int end = start + 4; end < tokens.size() && tokens.get(end).gap() != Token.LINE; end++) {
			if (tokens.get(end).is(";")) {
				var value = new StringBuilder();
				Token.print(value, tokens, start + 4, end);
				found.add(new Constant(type, tokens.get(start + 2).text(), value.toString().trim()));
				return;
			}
		}
	}

	/** Which color buffers the outputs 0, 1, 2... of a fragment shader go to. The last comment of its kind counts. */
	static int[] drawBuffers(List<Token> tokens, Warnings warnings, String program) {
		for (int i = tokens.size() - 1; i >= 0; i--) {
			var token = tokens.get(i);
			if (token.kind() != Token.HINT || token.text().startsWith("const") || token.text().endsWith("!")) {
				continue;
			}
			String text = token.text();
			String value = text.substring(text.indexOf(':') + 1).replace(" ", "");
			String[] numbers = value.split(text.startsWith("DRAWBUFFERS") ? "" : ",");
			try {
				var buffers = new int[value.isEmpty() ? 0 : numbers.length];
				for (int k = 0; k < buffers.length; k++) {
					buffers[k] = Integer.parseInt(numbers[k]);
					if (buffers[k] < 0 || buffers[k] >= COLORS) {
						throw new NumberFormatException();
					}
				}
				return buffers;
			} catch (NumberFormatException broken) {
				warnings.add("Cannot read " + text + " in " + program);
				return new int[] {0};
			}
		}
		return new int[] {0};
	}

	/** The buffers that need mipmaps before the program reads them */
	static int[] mipmaps(List<Constant> constants) {
		var enabled = new TreeMap<Integer, Boolean>();
		for (var constant : constants) {
			if (constant.type.equals("bool") && constant.name.endsWith("MipmapEnabled")) {
				try {
					enabled.put(PackProperties.buffer(constant.name.substring(0, constant.name.length() - 13)), constant.flag());
				} catch (IllegalArgumentException foreign) {
					// Belongs to the pack itself
				}
			}
		}
		return enabled.entrySet().stream().filter(Map.Entry::getValue).mapToInt(Map.Entry::getKey).toArray();
	}

	void accept(List<Constant> constants, Warnings warnings, String program) {
		for (var constant : constants) {
			try {
				switch (constant.type) {
					case "bool" -> flag(constant.name, constant.flag());
					case "int" -> number(constant);
					case "float" -> fraction(constant);
					case "vec4" -> color(constant);
					default -> {
					}
				}
			} catch (IllegalArgumentException broken) {
				warnings.add("Cannot use const " + constant.type + " " + constant.name + " = " + constant.value + " in " + program);
			}
		}
	}

	/** The buffer that a name like "colortex3Format" talks about, or null */
	private Buffer buffer(String name, String ending) {
		if (!name.endsWith(ending)) {
			return null;
		}
		String buffer = name.substring(0, name.length() - ending.length());
		if (buffer.length() == 12 && buffer.toLowerCase(Locale.ROOT).startsWith("shadowcolor")) {
			int number = buffer.charAt(11) - '0';
			return number >= 0 && number < SHADOW_COLORS ? shadowColors[number] : null;
		}
		try {
			return colors[PackProperties.buffer(buffer)];
		} catch (IllegalArgumentException foreign) {
			return null;
		}
	}

	private void flag(String name, boolean value) {
		switch (name) {
			case "shadowHardwareFiltering" -> {
				shadowDepths[0].compare = value;
				shadowDepths[1].compare = value;
			}
			case "shadowHardwareFiltering0" -> shadowDepths[0].compare = value;
			case "shadowHardwareFiltering1" -> shadowDepths[1].compare = value;
			case "generateShadowMipmap" -> {
				shadowDepths[0].mipmap = value;
				shadowDepths[1].mipmap = value;
			}
			case "shadowtexMipmap", "shadowtex0Mipmap" -> shadowDepths[0].mipmap = value;
			case "shadowtex1Mipmap" -> shadowDepths[1].mipmap = value;
			case "shadowtexNearest", "shadowtex0Nearest", "shadow0MinMagNearest" -> shadowDepths[0].nearest = value;
			case "shadowtex1Nearest", "shadow1MinMagNearest" -> shadowDepths[1].nearest = value;
			case "generateShadowColorMipmap" -> {
				for (var buffer : shadowColors) {
					buffer.mipmap = value;
				}
			}
			default -> {
				Buffer buffer;
				if ((buffer = buffer(name, "Clear")) != null) {
					buffer.clear = value;
				} else if (name.startsWith("shadow") && (buffer = buffer(name, "Mipmap")) != null) {
					buffer.mipmap = value;
				} else if (name.startsWith("shadow")
						&& ((buffer = buffer(name, "MinMagNearest")) != null || (buffer = buffer(name, "Nearest")) != null)) {
					buffer.nearest = value;
				}
			}
		}
	}

	private void number(Constant constant) {
		switch (constant.name) {
			case "noiseTextureResolution" -> noiseResolution = Integer.parseInt(constant.value);
			case "shadowMapResolution" -> shadowResolution = Integer.parseInt(constant.value);
			default -> {
				var buffer = buffer(constant.name, "Format");
				if (buffer != null) {
					var format = TextureFormat.of(constant.value);
					if (format == null) {
						throw new IllegalArgumentException();
					}
					buffer.format = format;
				}
			}
		}
	}

	private void fraction(Constant constant) {
		switch (constant.name) {
			case "sunPathRotation" -> sunPathRotation = Float.parseFloat(constant.value);
			case "ambientOcclusionLevel" -> ambientOcclusionLevel = Math.clamp(Float.parseFloat(constant.value), 0, 1);
			// Iris writes the dryness into the wetness. Packs are tuned with it, so the picture is only the same with this mistake.
			case "wetnessHalflife", "drynessHalflife" -> wetnessHalfLife = Float.parseFloat(constant.value);
			case "eyeBrightnessHalflife" -> eyeBrightnessHalfLife = Float.parseFloat(constant.value);
			case "centerDepthHalflife" -> centerDepthHalfLife = Float.parseFloat(constant.value);
			case "shadowMapFov" -> shadowFov = Float.parseFloat(constant.value);
			case "shadowDistance" -> shadowDistance = Float.parseFloat(constant.value);
			case "shadowNearPlane" -> shadowNear = Float.parseFloat(constant.value);
			case "shadowFarPlane" -> shadowFar = Float.parseFloat(constant.value);
			case "shadowIntervalSize" -> shadowIntervalSize = Float.parseFloat(constant.value);
			case "entityShadowDistanceMul" -> entityShadowDistanceMul = Float.parseFloat(constant.value);
			case "voxelDistance" -> voxelDistance = Float.parseFloat(constant.value);
			case "shadowDistanceRenderMul" -> {
				shadowDistanceRenderMul = Float.parseFloat(constant.value);
				shadowDistanceIsExplicit = true;
			}
			default -> {
			}
		}
	}

	private void color(Constant constant) {
		var buffer = buffer(constant.name, "ClearColor");
		if (buffer != null) {
			buffer.clearColor = constant.vector(4);
		}
	}
}
