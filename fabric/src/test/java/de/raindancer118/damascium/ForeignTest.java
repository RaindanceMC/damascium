package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.batch.Cubes;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

class ForeignTest {
	private static class Changed {
		private void handler$light(int level) {
		}

		public void own() {
		}
	}

	@Test
	void findsWhatAnotherModBrought() throws IOException {
		assertFalse(Foreign.isIn(Changed.class));
		var changed = Merged.of(Changed.class);
		assertTrue(Foreign.isIn(changed));
		assertTrue(Foreign.isIn(changed, method -> method.getParameterCount() == 1));
		assertFalse(Foreign.isIn(changed, method -> method.getParameterCount() == 0));
	}

	@Test
	void doesNotMindTheFamiliarOnes() throws IOException {
		assertFalse(Foreign.isIn(Merged.of(Changed.class, "de.raindancer118.damascium.mixin.LevelRendererMixin", node -> { })));
		assertFalse(Foreign.isIn(Merged.of(Changed.class, "net.fabricmc.fabric.mixin.client.rendering.WorldRendererMixin", node -> { })));
	}

	/** Remembers what a class asks for that it did not have yet. */
	private static final class Asked extends ClassLoader {
		private final List<String> names = new ArrayList<>();

		Asked() {
			super(ForeignTest.class.getClassLoader());
		}

		@Override
		protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
			names.add(name);
			if (!name.startsWith(Foreign.class.getName())) {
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
		var foreign = loader.loadClass(Foreign.class.getName());
		foreign.getMethod("prepare").invoke(null);
		loader.names.clear();
		foreign.getMethod("look", ClassNode.class).invoke(null, Merged.node(Target.class, "other.TargetMixin"));
		foreign.getMethod("look", ClassNode.class).invoke(null, Merged.node(Changed.class, "other.ChangedMixin"));
		assertEquals(List.of(), loader.names.stream().filter(name -> Stream.of("java.", "org.objectweb.asm.", "org.spongepowered.asm.").noneMatch(name::startsWith)).toList());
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

		private void more() {
		}
	}

	private static class Late {
		private int size;

		private boolean wrapOperation$aaa000$other$ask(Object asked) {
			return true;
		}

		boolean isEmpty() {
			return true;
		}

		int count() {
			return isEmpty() ? 0 : 1;
		}

		int size() {
			return size;
		}

		int none() {
			return Math.abs(-3);
		}
	}

	private static List<String> changed(ClassNode type, String... methods) {
		var changes = Foreign.changes(type);
		return Stream.of(methods).filter(method -> changes.stream().anyMatch(change -> change.isIn(method))).toList();
	}

	@Test
	void knowsWhichMethodsOthersWorkOn() throws IOException {
		var type = Merged.node(Target.class, "other.StateMixin");
		assertEquals(List.of("isSolid", "solid"), changed(type, "isSolid", "solid", "size", "grow", "more"));
		assertEquals("other.StateMixin", Foreign.changes(type).getFirst().mixin());
		assertEquals(List.of(), Foreign.changes(Merged.node(Target.class, "net.fabricmc.fabric.mixin.StateMixin")));
	}

	/** Nobody calls the handler yet, but what it returns says where it may end up. A field may be wrapped as well. */
	@Test
	void expectsWhatIsBuiltInLater() throws IOException {
		assertEquals(List.of("isEmpty", "count", "size"), changed(Merged.node(Late.class, "other.StateMixin"), "isEmpty", "count", "size", "none"));
	}

	/** Otherwise every shortcut would be off without anybody noticing. */
	@Test
	void hasSeenTheClassesItIsAskedAbout() {
		assertTrue(Foreign.isChanged(String.class, "length"));
		assertTrue(Cubes.ARE_MINECRAFTS);
		assertFalse(Foreign.isChanged(ModelPart.class, "damascium$draw"));
		assertFalse(Foreign.isChanged(ModelPart.Cube.class, "damascium$write"));
		assertFalse(Foreign.isChanged(Entity.class, "damascium$collect"));
	}

	/** Compatibility with a mod that is not there. Nobody could look at the methods then. */
	@Test
	void suspectsWhatItCannotRead() throws IOException {
		var incomplete = Merged.of(Changed.class, "other.StateMixin", node -> node.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "missing", "(Lnot/There;)V", null, null).visitEnd());
		assertTrue(Foreign.isIn(incomplete, method -> false));
	}
}
