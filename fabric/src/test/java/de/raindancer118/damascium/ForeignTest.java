package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;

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

	/** Compatibility with a mod that is not there. Nobody could look at the methods then. */
	@Test
	void suspectsWhatItCannotRead() throws IOException {
		var incomplete = Merged.of(Changed.class, "other.StateMixin", node -> node.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "missing", "(Lnot/There;)V", null, null).visitEnd());
		assertTrue(Foreign.isIn(incomplete, method -> false));
	}
}
