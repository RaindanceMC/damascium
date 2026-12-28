package de.raindancer118.damascium.start;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class ClassListTest {
	private static int ran;

	static final class Noisy {
		static {
			ran++;
		}

		static void use() {}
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

	/** Where helpers are not safe, the game loads one class after the other and has time for a frame in between. */
	@Test
	void theGameGetsOneClassAtATime() throws Exception {
		var asked = new ArrayList<String>();
		var loader = new ClassLoader(getClass().getClassLoader()) {
			@Override
			public Class<?> loadClass(String name) throws ClassNotFoundException {
				asked.add(name);
				return super.loadClass(name);
			}
		};
		var names = List.of("no.such.Thing", "java.util.zip.CRC32C", "java.util.zip.Adler32");
		var perTask = new ArrayList<List<String>>();
		new ClassList(names, loader).loadRemaining(task -> {
			asked.clear();
			task.run();
			perTask.add(List.copyOf(asked));
		});
		assertEquals(names.stream().map(List::of).toList(), perTask);
	}

	@Test
	void noClassIsOnTwoLists() {
		var all = new HashSet<String>();
		for (var list : lists("first", "start", "join", "play")) {
			var names = ClassList.read(list);
			assertTrue(names.size() > 100, list);
			names.forEach(name -> assertTrue(all.add(name), name));
		}
	}

	/** Versions share a list, and the build leaves out what each of them does not have. */
	@Test
	void theListsAreAboutThisVersion() {
		assumeTrue(isThere("net.minecraft.client.Minecraft") && !ClassList.read("play").getFirst().contains(".class_"),
				"The names of the list are those of the finished jar");
		for (var list : lists("start", "join", "play")) {
			var names = ClassList.read(list);
			assertTrue(names.getFirst().startsWith("net.minecraft."), "The first one tells whether the game has these names");
			var missing = names.stream().filter(name -> name.startsWith("net.minecraft.") && !isThere(name)).toList();
			assertEquals(List.of(), missing, list);
		}
	}

	/** NeoForge only has the last one. */
	private static List<String> lists(String... names) {
		var there = Stream.of(names).filter(name -> ClassList.class.getResource("/damascium/" + name + ".classes") != null).toList();
		assertTrue(there.contains("play"));
		return there;
	}

	private static boolean isThere(String name) {
		return ClassListTest.class.getClassLoader().getResource(name.replace('.', '/') + ".class") != null;
	}
}
