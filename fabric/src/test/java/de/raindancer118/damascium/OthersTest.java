package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;
import other.Toy;

/**
 * With the real Mixin and MixinExtras: whatever another mod builds into a method, ForeignMixins knows about it, and suspects no other one.
 */
class OthersTest {
	@Test
	void knowsWhatOthersChange() throws ReflectiveOperationException {
		var toy = new Toy();
		int found = 0;
		for (var method : Toy.class.getDeclaredMethods()) {
			if (Modifier.isPublic(method.getModifiers()) && !method.isSynthetic()) {
				boolean isChanged = !method.invoke(toy, 0).equals(3);
				assertEquals(isChanged, ForeignMixins.isChanged(Toy.class, method.getName()), method.getName());
				found += isChanged ? 1 : 0;
			}
		}
		assertEquals(17, found);
	}

	/** Of the three that wrap the same call only the outermost is called where it was. */
	@Test
	void knowsWhoseHandlersAreNextToTheirs() {
		assertTrue(ForeignMixins.isChanged(Toy.class, "ownEarly"));
		assertTrue(ForeignMixins.isChanged(Toy.class, "ownLate"));
		assertFalse(ForeignMixins.isChanged(Toy.class, "ownAlone"));
	}
}
