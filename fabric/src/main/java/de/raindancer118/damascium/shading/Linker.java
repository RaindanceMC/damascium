package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL43C.*;

import de.raindancer118.damascium.shaders.PackException;
import de.raindancer118.damascium.shaders.Shader;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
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
 * Makes programs out of GLSL. All of them are handed to the driver before the first one is waited for, so that it can use its
 * threads, and what comes out is kept on disk for the next start.
 */
final class Linker {
	/** @param attributes the names of the vertex attributes by their number, null for one that is not wanted */
	record Job(String name, Shader shader, List<String> attributes) {
	}

	interface Collector {
		void add(List<Job> jobs);

		/** Has to come back once this is done, but may do something else until then. */
		void await(CompletableFuture<?> translation);
	}

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final int[] STAGES = {GL_VERTEX_SHADER, GL_TESS_CONTROL_SHADER, GL_TESS_EVALUATION_SHADER, GL_GEOMETRY_SHADER, GL_FRAGMENT_SHADER,
		GL_COMPUTE_SHADER};
	private static final Pattern LINE = Pattern.compile("^\\d+[(:](\\d+)", Pattern.MULTILINE);
	private static final long UNUSED = 30L * 24 * 60 * 60 * 1000;
	private static final int LONGEST_LOG = 2000;
	private final Path folder;
	private final String driver;
	private final boolean keeps;
	private final boolean tellsProgress;
	/** Set for a linker that makes no programs and only finds out which ones are wanted */
	final Collector collector;
	/** How many came from the disk, and how many had to be compiled */
	int kept;
	int compiled;

	Linker(Path folder) {
		this(folder, null);
	}

	Linker(Path folder, Collector collector) {
		this.folder = folder;
		this.collector = collector;
		driver = glGetString(GL_VENDOR) + "\n" + glGetString(GL_RENDERER) + "\n" + glGetString(GL_VERSION) + "\n";
		keeps = glGetInteger(GL_NUM_PROGRAM_BINARY_FORMATS) > 0;
		tellsProgress = GL.getCapabilities().GL_KHR_parallel_shader_compile;
		if (tellsProgress) {
			KHRParallelShaderCompile.glMaxShaderCompilerThreadsKHR(-1);
		}
	}

	/** Programs that the driver has been told about */
	final class Batch {
		private final List<Job> jobs;
		private final Path[] files;
		/** Null for what came from the disk */
		private final List<int[]> shaders = new ArrayList<>();
		final int[] programs;

		private Batch(List<Job> jobs) {
			this.jobs = jobs;
			programs = new int[jobs.size()];
			files = new Path[jobs.size()];
			for (int i = 0; i < programs.length; i++) {
				files[i] = folder.resolve(file(jobs.get(i)));
				programs[i] = load(files[i]);
				shaders.add(programs[i] == 0 ? compile(jobs.get(i)) : null);
			}
			for (int i = 0; i < programs.length; i++) {
				if (shaders.get(i) != null) {
					programs[i] = attach(jobs.get(i), shaders.get(i));
				}
			}
		}

		/** Whether {@link #finish} gets along without waiting for the driver */
		boolean isReady(int i) {
			return shaders.get(i) == null || tellsProgress && glGetProgrami(programs[i], KHRParallelShaderCompile.GL_COMPLETION_STATUS_KHR) == GL_TRUE;
		}

		/** Waits for a program and keeps it on disk. */
		void finish(int i) {
			if (shaders.get(i) == null) {
				kept++;
			} else {
				check(jobs.get(i), programs[i], shaders.get(i));
				save(programs[i], files[i]);
				compiled++;
			}
		}

		void deleteShaders() {
			shaders.stream().filter(Objects::nonNull).flatMapToInt(Arrays::stream).forEach(GL43C::glDeleteShader);
		}

		void deletePrograms() {
			Arrays.stream(programs).forEach(GL43C::glDeleteProgram);
		}
	}

	/** Hands everything to the driver without waiting for it. */
	Batch begin(List<Job> jobs) {
		return new Batch(jobs);
	}

	/** @return the numbers of the programs in the order of the jobs */
	int[] link(List<Job> jobs) {
		var batch = begin(jobs);
		try {
			for (int i = 0; i < jobs.size(); i++) {
				batch.finish(i);
			}
			return batch.programs;
		} catch (PackException broken) {
			batch.deletePrograms();
			throw broken;
		} finally {
			batch.deleteShaders();
		}
	}

	/** Whether programs outlive the game, otherwise there is no point in making them early */
	boolean keeps() {
		return keeps;
	}

	/** Whether {@link Batch#isReady} knows the answer before {@link Batch#finish} */
	boolean tellsProgress() {
		return tellsProgress;
	}

	/** What a program is called on disk */
	String file(Job job) {
		return key(job) + ".bin";
	}

	private static int[] compile(Job job) {
		return job.shader.sources.entrySet().stream().mapToInt(entry -> {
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
		if (keeps) {
			glProgramParameteri(program, GL_PROGRAM_BINARY_RETRIEVABLE_HINT, GL_TRUE);
		}
		glLinkProgram(program);
		return program;
	}

	private static void check(Job job, int program, int[] shaders) {
		if (glGetProgrami(program, GL_LINK_STATUS) == GL_TRUE) {
			for (int shader : shaders) {
				glDetachShader(program, shader);
			}
			return;
		}
		var why = new StringBuilder();
		var stages = List.copyOf(job.shader.sources.keySet());
		for (int i = 0; i < shaders.length; i++) {
			if (glGetShaderi(shaders[i], GL_COMPILE_STATUS) != GL_TRUE) {
				String log = glGetShaderInfoLog(shaders[i], LONGEST_LOG).trim();
				why.append(stages.get(i).name().toLowerCase(Locale.ROOT)).append(" shader:\n").append(log).append(line(log, job.shader.sources.get(stages.get(i))));
			}
		}
		throw new PackException("The driver does not take " + job.name + "\n" + (why.isEmpty() ? glGetProgramInfoLog(program, LONGEST_LOG).trim() : why));
	}

	/** The line that the first error is about */
	private static String line(String log, String source) {
		var match = LINE.matcher(log);
		var lines = source.split("\n");
		int line = match.find() ? Integer.parseInt(match.group(1)) - 1 : -1;
		return line >= 0 && line < lines.length ? "\n  " + lines[line].trim() : "";
	}

	private String key(Job job) {
		try {
			var hash = MessageDigest.getInstance("SHA-256").digest((driver + job.attributes + job.shader.hash()).getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hash);
		} catch (NoSuchAlgorithmException impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	private int load(Path file) {
		if (!keeps || !Files.exists(file)) {
			return 0;
		}
		ByteBuffer binary = null;
		try {
			byte[] bytes = Files.readAllBytes(file);
			if (bytes.length < 5) {
				return 0;
			}
			binary = MemoryUtil.memAlloc(bytes.length).put(bytes).flip();
			int program = glCreateProgram();
			int format = binary.getInt();
			glProgramBinary(program, format, binary);
			if (glGetProgrami(program, GL_LINK_STATUS) == GL_TRUE) {
				return program;
			}
			glDeleteProgram(program);
		} catch (IOException broken) {
			LOG.debug("Cannot read {}", file, broken);
		} finally {
			MemoryUtil.memFree(binary);
		}
		return 0;
	}

	private void save(int program, Path file) {
		int size = keeps ? glGetProgrami(program, GL_PROGRAM_BINARY_LENGTH) : 0;
		if (size <= 0) {
			return;
		}
		var binary = MemoryUtil.memAlloc(size + 4);
		try (var stack = MemoryStack.stackPush()) {
			var length = stack.mallocInt(1);
			var format = stack.mallocInt(1);
			glGetProgramBinary(program, length, format, binary.position(4));
			binary.putInt(0, format.get(0)).position(0).limit(length.get(0) + 4);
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

	void tidy(List<Job> jobs) {
		keep(jobs.stream().map(this::file).toList());
	}

	/** Marks what is still needed and throws away what nobody asked for in a month. */
	void keep(Collection<String> needed) {
		CompletableFuture.runAsync(() -> {
			long now = System.currentTimeMillis();
			try (var files = Files.newDirectoryStream(folder, "*.bin")) {
				for (var file : files) {
					if (needed.contains(file.getFileName().toString())) {
						Files.setLastModifiedTime(file, FileTime.fromMillis(now));
					} else if (now - Files.getLastModifiedTime(file).toMillis() > UNUSED) {
						Files.delete(file);
					}
				}
			} catch (IOException none) {
				LOG.debug("Cannot tidy up {}", folder, none);
			}
		});
	}
}
