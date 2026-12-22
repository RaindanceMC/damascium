package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.platform.GlStateManager;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.system.MemoryStack;

/** A linked shader program. Uniforms are looked up by name once. */
final class Program {
	private static final Pattern INCLUDE = Pattern.compile("#include \"(.+)\"");
	/** They stay for good, so another world or view distance does not wait for the driver to compile them again. */
	private static final Map<String, Program> OWN = new HashMap<>();

	private final int id;
	private final boolean own;
	private final Map<String, Uniform> uniforms = new HashMap<>();

	private Program(int id, boolean own) {
		this.id = id;
		this.own = own;
	}

	/** Remembers what it holds, most values stay the same for many frames. */
	private static final class Uniform {
		final int location;
		private final int[] held = new int[16];
		private int size;

		Uniform(int location) {
			this.location = location;
		}

		boolean changes(int x, int y, int z, int w) {
			if (size == 4 && held[0] == x && held[1] == y && held[2] == z && held[3] == w) {
				return false;
			}
			size = 4;
			held[0] = x;
			held[1] = y;
			held[2] = z;
			held[3] = w;
			return true;
		}

		boolean changes(FloatBuffer matrix) {
			boolean different = size != 16;
			size = 16;
			for (int i = 0; i < 16; i++) {
				int value = Float.floatToRawIntBits(matrix.get(i));
				different |= held[i] != value;
				held[i] = value;
			}
			return different;
		}
	}

	/** Somebody else's, only to set uniforms. Others may set them, too. */
	static Program of(int id) {
		return new Program(id, false);
	}

	static Program compute(String name, String... defines) {
		return OWN.computeIfAbsent("compute " + name + Arrays.toString(defines), key -> link(name, compile(430, GL43C.GL_COMPUTE_SHADER, name + ".csh", defines)));
	}

	static Program draw(String name, String... defines) {
		return OWN.computeIfAbsent("draw " + name + Arrays.toString(defines),
			key -> link(name, compile(430, GL20C.GL_VERTEX_SHADER, name + ".vsh", defines), compile(430, GL20C.GL_FRAGMENT_SHADER, name + ".fsh", defines)));
	}

	/** Fills a rectangle. Runs on every graphics card Minecraft runs on. */
	static Program interfacePart(String name) {
		return link(name, compile(330, GL20C.GL_VERTEX_SHADER, "box.vsh"), compile(330, GL20C.GL_FRAGMENT_SHADER, name + ".fsh"));
	}

	static String read(String file) {
		try (var stream = Program.class.getResourceAsStream("/assets/damascium/shaders/" + file)) {
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException failure) {
			throw new IllegalStateException("Cannot read " + file, failure);
		}
	}

	private static int compile(int version, int type, String file, String... defines) {
		var text = new StringBuilder("#version " + version + " core\n");
		for (var define : defines) {
			text.append("#define ").append(define).append('\n');
		}
		text.append(INCLUDE.matcher(read(file)).replaceAll(match -> Matcher.quoteReplacement(read(match.group(1)))));
		try {
			return compile(type, text);
		} catch (IllegalStateException failure) {
			throw new IllegalStateException(file + " " + failure.getMessage());
		}
	}

	static int compile(int type, CharSequence text) {
		int shader = GL20C.glCreateShader(type);
		GL20C.glShaderSource(shader, text);
		GL20C.glCompileShader(shader);
		if (GL20C.glGetShaderi(shader, GL20C.GL_COMPILE_STATUS) == 0) {
			throw new IllegalStateException("does not compile: " + GL20C.glGetShaderInfoLog(shader));
		}
		return shader;
	}

	static Program link(String name, int... shaders) {
		int id = GL20C.glCreateProgram();
		for (int shader : shaders) {
			GL20C.glAttachShader(id, shader);
		}
		GL20C.glLinkProgram(id);
		if (GL20C.glGetProgrami(id, GL20C.GL_LINK_STATUS) == 0) {
			throw new IllegalStateException(name + " does not link: " + GL20C.glGetProgramInfoLog(id));
		}
		for (int shader : shaders) {
			GL20C.glDeleteShader(shader);
		}
		return new Program(id, true);
	}

	int id() {
		return id;
	}

	void use() {
		GlStateManager._glUseProgram(id);
	}

	private Uniform uniform(String name) {
		return uniforms.computeIfAbsent(name, key -> new Uniform(GL20C.glGetUniformLocation(id, key)));
	}

	private static int bits(float value) {
		return Float.floatToRawIntBits(value);
	}

	void set(String name, int value) {
		var uniform = uniform(name);
		if (uniform.changes(value, 0, 0, 0) || !own) {
			GL20C.glUniform1i(uniform.location, value);
		}
	}

	void set(String name, int x, int y) {
		var uniform = uniform(name);
		if (uniform.changes(x, y, 0, 0) || !own) {
			GL20C.glUniform2i(uniform.location, x, y);
		}
	}

	void set(String name, int x, int y, int z) {
		var uniform = uniform(name);
		if (uniform.changes(x, y, z, 0) || !own) {
			GL20C.glUniform3i(uniform.location, x, y, z);
		}
	}

	void set(String name, int x, int y, int z, int w) {
		var uniform = uniform(name);
		if (uniform.changes(x, y, z, w) || !own) {
			GL20C.glUniform4i(uniform.location, x, y, z, w);
		}
	}

	void set(String name, float value) {
		var uniform = uniform(name);
		if (uniform.changes(bits(value), 0, 0, 0) || !own) {
			GL20C.glUniform1f(uniform.location, value);
		}
	}

	void set(String name, float x, float y) {
		var uniform = uniform(name);
		if (uniform.changes(bits(x), bits(y), 0, 0) || !own) {
			GL20C.glUniform2f(uniform.location, x, y);
		}
	}

	void set(String name, float x, float y, float z) {
		var uniform = uniform(name);
		if (uniform.changes(bits(x), bits(y), bits(z), 0) || !own) {
			GL20C.glUniform3f(uniform.location, x, y, z);
		}
	}

	void set(String name, float[] four) {
		var uniform = uniform(name);
		if (uniform.changes(bits(four[0]), bits(four[1]), bits(four[2]), bits(four[3])) || !own) {
			GL20C.glUniform4f(uniform.location, four[0], four[1], four[2], four[3]);
		}
	}

	/** Planes of the view, different in every frame that asks for them. */
	void set(String name, Vector4f[] values) {
		try (var stack = MemoryStack.stackPush()) {
			var buffer = stack.mallocFloat(4 * values.length);
			for (int i = 0; i < values.length; i++) {
				values[i].get(4 * i, buffer);
			}
			GL20C.glUniform4fv(uniform(name).location, buffer);
		}
	}

	void set(String name, Matrix4f matrix) {
		var uniform = uniform(name);
		try (var stack = MemoryStack.stackPush()) {
			var buffer = matrix.get(stack.mallocFloat(16));
			if (uniform.changes(buffer) || !own) {
				GL20C.glUniformMatrix4fv(uniform.location, false, buffer);
			}
		}
	}
}
