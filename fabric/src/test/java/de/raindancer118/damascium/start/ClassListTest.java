package de.raindancer118.damascium.start;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class ClassListTest {
	private static int ran;

	static final class Noisy {
		static {
			ran++;
		}

		static void use() {
		}
	}

	@Test
	void fetchedClassesDoNotRunYet() throws Exception {
		var list = new ClassList(List.of("no.such.Thing", Noisy.class.getName()), getClass().getClassLoader());
		for (var helper : list.fetch(2)) {
			helper.join();
		}
		assertEquals(0, ran);
		Noisy.use();
		assertEquals(1, ran);
	}
}
