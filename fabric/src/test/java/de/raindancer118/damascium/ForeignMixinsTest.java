package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.spongepowered.asm.mixin.transformer.ext.Extensions;

class ForeignMixinsTest {
	private static class Changed {
		private void handler$light(int level) {}

		public void own() {}
	}

	@Test
	void findsWhatAnotherModBrought() throws IOException {
		assertFalse(ForeignMixins.isIn(Changed.class));
		var changed = Merged.of(Changed.class);
		assertTrue(ForeignMixins.isIn(changed));
		assertTrue(ForeignMixins.isIn(changed, method -> method.getParameterCount() == 1));
		assertFalse(ForeignMixins.isIn(changed, method -> method.getParameterCount() == 0));
	}

	@Test
	void doesNotMindTheFamiliarOnes() throws IOException {
		assertFalse(ForeignMixins.isIn(Merged.of(Changed.class, "de.raindancer118.damascium.mixin.LevelRendererMixin", node -> {})));
		assertFalse(
				ForeignMixins.isIn(Merged.of(Changed.class, "net.fabricmc.fabric.mixin.client.rendering.WorldRendererMixin", node -> {})));
	}

	/** Remembers what a class asks for that it did not have yet. */
	private static final class Asked extends ClassLoader {
		private final List<String> names = new ArrayList<>();

		Asked() {
			super(ForeignMixinsTest.class.getClassLoader());
		}

		@Override
		protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
			names.add(name);
			if (!name.startsWith(ForeignMixins.class.getName())) {
				return super.loadClass(name, resolve);
			}
			var known = findLoadedClass(name);
			if (known != null) {
				return known;
			}
			try (var in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
				var code = in.readAllBytes();
				return defineClass(name, code, 0, code.length);
			} catch (IOException missing) {
				throw new ClassNotFoundException(name, missing);
			}
		}
	}

	/** Whoever loads a class of the game or a mod while Mixin works may wait forever for a thread that waits for Mixin. */
	@Test
	void looksWithoutLoadingAnything() throws ReflectiveOperationException, IOException {
		var loader = new Asked();
		var foreign = loader.loadClass(ForeignMixins.class.getName());
		var extensions = new Extensions(null);
		foreign.getMethod("prepare", Extensions.class).invoke(null, extensions);
		var types = List.of(Merged.node(Target.class, "other.TargetMixin"), Merged.node(Pieces.class, "other.PiecesMixin"));
		loader.names.clear();
		for (var type : types) {
			foreign.getMethod("await", ClassNode.class).invoke(null, type);
			extensions.getExtensions().getFirst().export(null, type.name, false, type);
		}
		assertEquals(List.of(), loader.names.stream()
				.filter(name -> Stream.of("java.", "org.objectweb.asm.", "org.spongepowered.asm.").noneMatch(name::startsWith)).toList());
	}

	private static class Target {
		private int size;

		boolean isSolid() {
			return modify$aaa000$other$solid(false);
		}

		private boolean modify$aaa000$other$solid(boolean before) {
			return true;
		}

		int size() {
			return size;
		}

		void grow() {
			more();
		}

		private void more() {}
	}

	/** The way a class looks once MixinExtras is done with it. A record has more in it that is asked for by name. */
	private record Pieces(int size) {
		private int wrapOperation$aaa000$other$ask(IntSupplier original) {
			return original.getAsInt();
		}

		private int mixinextras$bridge$ask() {
			return wrapOperation$aaa000$other$ask(() -> 1);
		}

		int bridged() {
			return mixinextras$bridge$ask();
		}

		IntSupplier handedOver() {
			return this::mixinextras$bridge$ask;
		}

		IntSupplier inside() {
			return () -> 1 + bridged() + wrapOperation$aaa000$other$ask(() -> 2);
		}

		int caller() {
			return bridged();
		}
	}

	private static List<String> changed(ClassNode type, String... methods) {
		var changes = ForeignMixins.changes(type);
		return Stream.of(methods).filter(method -> changes.stream().anyMatch(change -> change.isIn(method))).toList();
	}

	@Test
	void knowsWhichMethodsOthersWorkOn() throws IOException {
		var type = Merged.node(Target.class, "other.StateMixin");
		// Theirs may be called like a method that nobody touched
		assertEquals(List.of("isSolid"), changed(type, "isSolid", "solid", "size", "grow", "more"));
		assertEquals("other.StateMixin", ForeignMixins.changes(type).getFirst().mixin());
		assertEquals(List.of(), ForeignMixins.changes(Merged.node(Target.class, "net.fabricmc.fabric.mixin.StateMixin")));
	}

	/** Whoever calls a changed method is not changed itself, unless what it calls is a piece of it. */
	@Test
	void findsWhatIsOnlyInAPieceOfAMethod() throws IOException {
		assertEquals(List.of("bridged", "handedOver", "inside"),
				changed(Merged.node(Pieces.class, "other.StateMixin"), "bridged", "handedOver", "inside", "caller", "size", "toString"));
	}

	/** Compatibility with a mod that is not there. Nobody could look at the methods then. */
	@Test
	void suspectsWhatItCannotRead() throws IOException {
		var incomplete = Merged.of(Changed.class, "other.StateMixin",
				node -> node.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "missing", "(Lnot/There;)V", null, null).visitEnd());
		assertTrue(ForeignMixins.isIn(incomplete, method -> false));
	}

	/** Minecraft's own names are others in the game than here, and a name that nobody has never counts as changed. */
	@Test
	void asksForNamesThatExistInTheGame() throws IOException, URISyntaxException {
		var ours = new HashSet<String>();
		var asked = new HashSet<String>();
		int calls = 0;
		try (var files = Files.walk(Path.of(ForeignMixins.class.getProtectionDomain().getCodeSource().getLocation().toURI()))) {
			for (var file : files.filter(path -> path.toString().endsWith(".class")).toList()) {
				var type = new ClassNode();
				new ClassReader(Files.readAllBytes(file)).accept(type, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
				for (var method : type.methods) {
					ours.add(method.name);
					for (var instruction : method.instructions) {
						if (instruction instanceof MethodInsnNode call && call.name.equals("isChanged")
								&& call.owner.equals(ForeignMixins.class.getName().replace('.', '/'))) {
							calls++;
							if (call.getPrevious() instanceof LdcInsnNode name) {
								asked.add((String) name.cst);
							}
						}
					}
				}
			}
		}
		assertTrue(calls > 0);
		// Netty's
		asked.remove("encode");
		asked.removeIf(name -> name.startsWith("damascium$") && ours.contains(name));
		assertEquals(new HashSet<>(), asked);
	}
}
