package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL43C.*;

import de.raindancer118.damascium.shaders.Numbers;
import de.raindancer118.damascium.shaders.PackException;
import de.raindancer118.damascium.shaders.Shader;
import de.raindancer118.damascium.shaders.Stage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.KHRParallelShaderCompile;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Makes programs out of GLSL. All of them are handed to the driver before the first one is waited for, so that it can use its threads, and
 * what comes out is kept on disk for the next start.
 */
final class Linker {
	/** @param attributes the names of the vertex attributes by their number, null for one that is not wanted */
	record Job(String name, Shader shader, List<String> attributes) {}

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** By {@link Stage}. */
	private static final int[] STAGES = {GL_VERTEX_SHADER, GL_TESS_CONTROL_SHADER, GL_TESS_EVALUATION_SHADER, GL_GEOMETRY_SHADER,
		GL_FRAGMENT_SHADER, GL_COMPUTE_SHADER};
	/** How the drivers begin a message about a line of the source. */
	private static final Pattern LINE = Pattern.compile("^\\d+[(:](\\d+)", Pattern.MULTILINE);
	/** What NVIDIA says about the numbers that {@link Numbers} is for. */
	private static final String AMBIGUOUS = "ambiguous overloaded function";
	private static final long UNUSED_MILLIS = 30L * 24 * 60 * 60 * 1000;
	private static final int LONGEST_LOG = 2000;
	/** A file has the format of the driver in front of the program. */
	private static final int HEADER_BYTES = Integer.BYTES;

	private final Path folder;
	/** Another driver needs other programs. */
	private final String driver;
	/** Of the programs that the driver takes back, none if it cannot give them away. */
	private final int[] formats;
	private final boolean tellsProgress;
	/** Programs that will probably be wanted, by their file. */
	private final Deque<String> guesses = new ArrayDeque<>();
	/** What was loaded of them, until somebody asks for it. */
	private final Map<String, Integer> guessed = new HashMap<>();
	/** How many came from the disk, and how many had to be compiled. */
	int kept;
	int compiled;

	/** Only on the thread that draws, but {@link #file}, {@link #isKept} and {@link #keep} may be called by any. */
	Linker(Path folder) {
		this.folder = folder;
		driver = glGetString(GL_VENDOR) + "\n" + glGetString(GL_RENDERER) + "\n" + glGetString(GL_VERSION) + "\n";
		formats = new int[glGetInteger(GL_NUM_PROGRAM_BINARY_FORMATS)];
		if (keeps()) {
			glGetIntegerv(GL_PROGRAM_BINARY_FORMATS, formats);
		}
		tellsProgress = GL.getCapabilities().GL_KHR_parallel_shader_compile;
		if (tellsProgress) {
			KHRParallelShaderCompile.glMaxShaderCompilerThreadsKHR(-1);
		}
	}

	/** A program that the driver has been told about. */
	final class Begun {
		private final Job job;
		private final Path file;
		/** What the driver gets to see. */
		private Map<Stage, String> sources;
		/** Null for one that came from the disk. */
		private int[] shaders;
		int program;

		private Begun(Job job) {
			this.job = job;
			sources = job.shader.sources;
			var name = file(job);
			file = folder.resolve(name);
			var early = guessed.remove(name);
			program = early == null ? load(file) : early;
			if (program == 0) {
				compile();
			}
		}

		private void compile() {
			shaders = Linker.compile(sources);
			program = attach(job, shaders);
		}

		/** Tries it once more with numbers that every driver understands. */
		private void compileAgain() {
			delete();
			sources = Numbers.withEndings(sources);
			compile();
		}

		/** Whether {@link #finish} gets along without waiting for the driver, which not every driver can tell. */
		boolean isReady() {
			return tellsProgress && glGetProgrami(program, KHRParallelShaderCompile.GL_COMPLETION_STATUS_KHR) == GL_TRUE;
		}

		/**
		 * Waits for the program and keeps it on disk.
		 *
		 * @return false if the driver did not take it like this and compiles it now in another way
		 */
		boolean finish() {
			if (shaders != null) {
				String error = error();
				if (error != null && error.contains(AMBIGUOUS) && sources == job.shader.sources) {
					compileAgain();
					return false;
				}
				if (error != null) {
					delete();
					throw new PackException("The driver does not take " + job.name + "\n" + error);
				}
				save(program, file);
				deleteShaders();
				compiled++;
				return true;
			}
			if (glGetProgrami(program, GL_LINK_STATUS) == GL_TRUE) {
				kept++;
				return true;
			}
			glDeleteProgram(program);
			compile();
			return false;
		}

		/** @return what the driver has against it, or null */
		private String error() {
			if (glGetProgrami(program, GL_LINK_STATUS) == GL_TRUE) {
				for (int shader : shaders) {
					glDetachShader(program, shader);
				}
				return null;
			}
			var why = new StringBuilder();
			var stages = List.copyOf(sources.keySet());
			for (int i = 0; i < shaders.length; i++) {
				if (glGetShaderi(shaders[i], GL_COMPILE_STATUS) != GL_TRUE) {
					String log = glGetShaderInfoLog(shaders[i], LONGEST_LOG).trim();
					why.append(stages.get(i).name().toLowerCase(Locale.ROOT)).append(" shader:\n").append(log)
							.append(line(log, sources.get(stages.get(i))));
				}
			}
			return why.isEmpty() ? glGetProgramInfoLog(program, LONGEST_LOG).trim() : why.toString();
		}

		void delete() {
			deleteShaders();
			glDeleteProgram(program);
			program = 0;
		}

		private void deleteShaders() {
			if (shaders != null) {
				Arrays.stream(shaders).forEach(GL43C::glDeleteShader);
				shaders = null;
			}
		}
	}

	/**
	 * While nobody knows yet what is needed, these may already come from the disk.
	 * @param files as {@link #file} calls them
	 */
	void guess(Collection<String> files) {
		guesses.addAll(files);
	}

	/**
	 * Loads what was guessed.
	 * @param until when to stop, some of {@link System#nanoTime}
	 */
	void loadGuesses(long until) {
		while (!guesses.isEmpty() && System.nanoTime() < until) {
			var file = guesses.poll();
			int program = load(folder.resolve(file));
			if (program != 0) {
				guessed.put(file, program);
			}
		}
	}

	/** Lets go of all guesses that were wrong. */
	void endGuesses() {
		guesses.clear();
		guessed.values().forEach(GL43C::glDeleteProgram);
		guessed.clear();
	}

	/** Hands it to the driver without waiting for it. */
	Begun begin(Job job) {
		return new Begun(job);
	}

	/** Whether programs outlive the game, otherwise there is no point in making them early. */
	boolean keeps() {
		return formats.length > 0;
	}

	/** Whether {@link Begun#isReady} knows the answer before {@link Begun#finish}. */
	boolean tellsProgress() {
		return tellsProgress;
	}

	/** What a program is called on disk. */
	String file(Job job) {
		return key(job) + ".bin";
	}

	private static int[] compile(Map<Stage, String> sources) {
		return sources.entrySet().stream().mapToInt(entry -> {
			int shader = glCreateShader(STAGES[entry.getKey().ordinal()]);
			glShaderSource(shader, entry.getValue());
			glCompileShader(shader);
			return shader;
		}).toArray();
	}

	private int attach(Job job, int[] shaders) {
		int program = glCreateProgram();
		for (int shader : shaders) {
			glAttachShader(program, shader);
		}
		for (int i = 0; i < job.attributes.size(); i++) {
			if (job.attributes.get(i) != null) {
				glBindAttribLocation(program, i, job.attributes.get(i));
			}
		}
		if (keeps()) {
			glProgramParameteri(program, GL_PROGRAM_BINARY_RETRIEVABLE_HINT, GL_TRUE);
		}
		glLinkProgram(program);
		return program;
	}

	/** The line that the first error is about. */
	private static String line(String log, String source) {
		var match = LINE.matcher(log);
		var lines = source.split("\n");
		int line = match.find() ? Integer.parseInt(match.group(1)) - 1 : -1;
		return line >= 0 && line < lines.length ? "\n  " + lines[line].trim() : "";
	}

	private String key(Job job) {
		try {
			var hash = MessageDigest.getInstance("SHA-256")
					.digest((driver + job.attributes + job.shader.hash()).getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hash);
		} catch (NoSuchAlgorithmException impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	/** @return the program of a file, 0 if there is none */
	private int load(Path file) {
		if (!keeps() || !Files.exists(file)) {
			return 0;
		}
		ByteBuffer binary = null;
		try {
			byte[] bytes = Files.readAllBytes(file);
			if (bytes.length <= HEADER_BYTES) {
				return 0;
			}
			binary = MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
			int format = binary.getInt();
			if (Arrays.stream(formats).noneMatch(known -> known == format)) {
				// A guess from when the game ran on another graphics card
				return 0;
			}
			int program = glCreateProgram();
			glProgramBinary(program, format, binary);
			return program;
		} catch (IOException broken) {
			LOG.debug("Cannot read {}", file, broken);
		} finally {
			MemoryUtil.memFree(binary);
		}
		return 0;
	}

	private void save(int program, Path file) {
		int size = keeps() ? glGetProgrami(program, GL_PROGRAM_BINARY_LENGTH) : 0;
		if (size <= 0) {
			return;
		}
		var binary = MemoryUtil.memAlloc(size + HEADER_BYTES);
		try (var stack = MemoryStack.stackPush()) {
			var length = stack.mallocInt(1);
			var format = stack.mallocInt(1);
			glGetProgramBinary(program, length, format, binary.position(HEADER_BYTES));
			binary.putInt(0, format.get(0)).position(0).limit(length.get(0) + HEADER_BYTES);
			var bytes = new byte[binary.remaining()];
			binary.get(bytes);
			CompletableFuture.runAsync(() -> write(bytes, file));
		} finally {
			MemoryUtil.memFree(binary);
		}
	}

	private void write(byte[] bytes, Path file) {
		try {
			Files.createDirectories(folder);
			// Nobody may ever read half of a file
			var part = Files.createTempFile(folder, "part", null);
			Files.write(part, bytes);
			Files.move(part, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException full) {
			LOG.warn("Cannot keep a shader in {}: {}", folder, full.toString());
		}
	}

	boolean isKept(String file) {
		return Files.exists(folder.resolve(file));
	}

	/** Marks what is still needed and throws away what nobody asked for in a month. */
	void keep(Collection<String> needed) {
		CompletableFuture.runAsync(() -> {
			long now = System.currentTimeMillis();
			try (var files = Files.newDirectoryStream(folder, "*.bin")) {
				for (var file : files) {
					if (needed.contains(file.getFileName().toString())) {
						Files.setLastModifiedTime(file, FileTime.fromMillis(now));
					} else if (now - Files.getLastModifiedTime(file).toMillis() > UNUSED_MILLIS) {
						Files.delete(file);
					}
				}
			} catch (IOException none) {
				LOG.debug("Cannot tidy up {}", folder, none);
			}
		});
	}
}
