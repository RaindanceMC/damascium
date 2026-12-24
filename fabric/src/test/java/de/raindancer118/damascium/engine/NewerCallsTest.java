package de.raindancer118.damascium.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Minecraft asks for OpenGL 3.2 and gets just that from many drivers. LWJGL then only finds a newer function if an extension has one with
 * the very same name, and calling one it did not find ends the game without a word to the player.
 */
class NewerCallsTest {
	/** These look first. */
	private static final Set<String> CAREFUL = Set.of("Rain glVertexAttribDivisor");

	/** What every context for Minecraft has, or an extension may bring. */
	private static Set<String> reachable() throws IOException, URISyntaxException, ClassNotFoundException {
		var names = new TreeSet<String>();
		try (var jar = new JarFile(Path.of(GL.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toFile())) {
			for (var entry : (Iterable<JarEntry>) jar.stream()
					.filter(file -> file.getName().matches("org/lwjgl/opengl/(ARB\\w+|GL(1\\d|2\\d|3[0-2])C)\\.class"))::iterator) {
				try (var stream = jar.getInputStream(entry)) {
					new ClassReader(stream).accept(new ClassVisitor(Opcodes.ASM9) {
						@Override
						public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
								String[] exceptions) {
							names.add(plain(name));
							return null;
						}
					}, ClassReader.SKIP_CODE);
				}
			}
		}
		return names;
	}

	private static String plain(String method) {
		return method.startsWith("ngl") ? method.substring(1) : method;
	}

	/** These have more than one form: glGetInteger64 stands for glGetInteger64v, and what ends with i or f for its v. */
	private static boolean isIn(Set<String> names, String method) {
		return names.contains(method) || names.contains(method + "v");
	}

	private static List<Path> classes() throws IOException, URISyntaxException {
		var folder = Path.of(Rain.class.getProtectionDomain().getCodeSource().getLocation().toURI());
		try (var files = Files.walk(folder)) {
			return files.filter(file -> file.toString().endsWith(".class"))
					.filter(file -> Files.exists(
							Path.of("src/main/java").resolve(folder.relativize(file).toString().replaceAll("(\\$.*)?\\.class$", ".java"))))
					.toList();
		}
	}

	@Test
	void whatIsNewerThanMinecraftsOpenGlIsInAnExtension() throws Exception {
		var reachable = reachable();
		assertTrue(reachable.size() > 600, reachable.size() + " functions");
		var classes = classes();
		assertTrue(classes.size() > 300, classes.size() + " classes");
		var missing = new TreeSet<String>();
		for (var file : classes) {
			var reader = new ClassReader(Files.readAllBytes(file));
			var name = reader.getClassName().replaceAll(".*/", "");
			reader.accept(new ClassVisitor(Opcodes.ASM9) {
				@Override
				public MethodVisitor visitMethod(int access, String inside, String descriptor, String signature, String[] exceptions) {
					return new MethodVisitor(Opcodes.ASM9) {
						@Override
						public void visitMethodInsn(int opcode, String owner, String method, String type, boolean isInterface) {
							look(owner, method);
						}

						@Override
						public void visitInvokeDynamicInsn(String method, String type, Handle bootstrap,
								Object... values) {
							Arrays.stream(values).filter(Handle.class::isInstance)
									.map(Handle.class::cast)
									.forEach(handle -> look(handle.getOwner(), handle.getName()));
						}

						private void look(String owner, String method) {
							if (owner.matches("org/lwjgl/opengl/GL(33|4\\d)C?") && !isIn(reachable, plain(method))) {
								missing.add(name + " " + plain(method));
							}
						}
					};
				}
			}, 0);
		}
		assertEquals(new TreeSet<>(CAREFUL), missing);
	}

	/** NVIDIA offers all of OpenGL 4.6 to Minecraft, but says 3.2. Whoever only asks for the version would never do anything there. */
	@Test
	void whoeverAsksForANewerVersionAsksForTheExtensionsToo() throws Exception {
		var versionOnly = new TreeSet<String>();
		for (var file : classes()) {
			var asked = new TreeSet<String>();
			var reader = new ClassReader(Files.readAllBytes(file));
			reader.accept(new ClassVisitor(Opcodes.ASM9) {
				@Override
				public MethodVisitor visitMethod(int access, String inside, String descriptor, String signature, String[] exceptions) {
					return new MethodVisitor(Opcodes.ASM9) {
						@Override
						public void visitFieldInsn(int opcode, String owner, String field, String type) {
							if (owner.equals("org/lwjgl/opengl/GLCapabilities")) {
								asked.add(field);
							}
						}
					};
				}
			}, 0);
			if (asked.stream().anyMatch(field -> field.matches("OpenGL(33|4\\d)"))
					&& asked.stream().noneMatch(field -> field.startsWith("GL_ARB_"))) {
				versionOnly.add(reader.getClassName().replaceAll(".*/", ""));
			}
		}
		assertEquals(Set.of("Rain"), versionOnly, "Rain is only there if GpuFeatures.INSTANCES has asked for the extension");
	}
}
