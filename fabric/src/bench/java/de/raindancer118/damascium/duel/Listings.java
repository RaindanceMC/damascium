package de.raindancer118.damascium.duel;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.lwjgl.opengl.ARBGetProgramBinary;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.system.MemoryUtil;

/** With -Dduel.listings=true: what NVIDIA's compiler made of all shaders, as text. */
final class Listings {
	private static final Pattern PROGRAM = Pattern.compile("!!NV[\\t\\n\\x20-\\x7e]+");

	private Listings() {}

	static void save(Path folder) {
		try {
			write(folder);
		} catch (IOException broken) {
			throw new UncheckedIOException(broken);
		}
	}

	private static void write(Path folder) throws IOException {
		Files.createDirectories(folder);
		for (int id = 1; id < 20_000; id++) {
			if (!GL20C.glIsProgram(id)) {
				continue;
			}
			int length = GL20C.glGetProgrami(id, ARBGetProgramBinary.GL_PROGRAM_BINARY_LENGTH);
			if (length <= 0) {
				continue;
			}
			var binary = MemoryUtil.memAlloc(length);
			ARBGetProgramBinary.glGetProgramBinary(id, new int[1], new int[1], binary);
			var bytes = new byte[length];
			binary.get(0, bytes);
			MemoryUtil.memFree(binary);
			var text = new StringBuilder();
			PROGRAM.matcher(new String(bytes, StandardCharsets.ISO_8859_1)).results()
					.forEach(found -> text.append(found.group()).append("\n=====\n"));
			Files.writeString(folder.resolve(id + ".txt"), text);
		}
	}
}
