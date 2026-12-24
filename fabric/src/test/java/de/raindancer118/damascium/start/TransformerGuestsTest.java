package de.raindancer118.damascium.start;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.mixin.Choice;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.NoSuchFileException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

class TransformerGuestsTest {
	static class Idle implements IMixinConfigPlugin {
		@Override
		public void onLoad(String mixinPackage) {
			System.nanoTime();
		}

		@Override
		public String getRefMapperConfig() {
			return null;
		}

		@Override
		public boolean shouldApplyMixin(String target, String mixin) {
			return List.of(target).contains(mixin);
		}

		@Override
		public void acceptTargets(Set<String> own, Set<String> others) {
		}

		@Override
		public List<String> getMixins() {
			return null;
		}

		@Override
		public void preApply(String name, ClassNode target, String mixin, IMixinInfo info) {
		}

		@Override
		public void postApply(String name, ClassNode target, String mixin, IMixinInfo info) {
		}
	}

	static final class BusyBefore extends Idle {
		@Override
		public void preApply(String name, ClassNode target, String mixin, IMixinInfo info) {
			System.nanoTime();
		}

		@Override
		public void postApply(String name, ClassNode target, String mixin, IMixinInfo info) {
		}
	}

	static final class BusyAfter extends Idle {
		@Override
		public void preApply(String name, ClassNode target, String mixin, IMixinInfo info) {
		}

		@Override
		public void postApply(String name, ClassNode target, String mixin, IMixinInfo info) {
			System.nanoTime();
		}
	}

	static final class Inherits extends Idle {
	}

	private static byte[] code(Class<?> type) throws IOException {
		try (var in = type.getResourceAsStream(type.getName().substring(type.getPackageName().length() + 1) + ".class")) {
			return in.readAllBytes();
		}
	}

	/** A mod with one config and this class as a/Plugin. */
	private static boolean mayLoadClasses(String config, byte[] plugin) {
		return TransformerGuests.mayLoadClasses(List.of("some.mixins.json"), path -> switch (path) {
			case "some.mixins.json" -> config.getBytes(StandardCharsets.UTF_8);
			case "a/Plugin.class" -> plugin;
			default -> throw new NoSuchFileException(path);
		});
	}

	private static boolean mayLoadClasses(Class<?> plugin) throws IOException {
		return mayLoadClasses("{\"plugin\": \"a.Plugin\"}", code(plugin));
	}

	@Test
	void withoutPluginNobodyRunsAnything() {
		assertFalse(TransformerGuests.mayLoadClasses(List.of(), path -> new byte[0]));
		assertFalse(mayLoadClasses("{\"package\": \"a.mixin\", \"client\": [\"SomeMixin\"], \"injectors\": {\"defaultRequire\": 1}}", null));
	}

	@Test
	void pluginsCountOnlyIfTheyDoSomethingWhileApplying() throws IOException {
		assertFalse(mayLoadClasses(Idle.class));
		assertTrue(mayLoadClasses(BusyBefore.class));
		assertTrue(mayLoadClasses(BusyAfter.class));
	}

	@Test
	void inheritedMethodsCount() throws IOException {
		assertTrue(mayLoadClasses(Inherits.class));
	}

	@Test
	void damasciumItselfIsNoGuest() {
		var config = "{\"plugin\": \"" + Choice.class.getName() + "\"}";
		assertFalse(mayLoadClasses(config, null));
	}

	@Test
	void otherWaysIntoMixinCount() {
		for (var config : List.of("{\"refmapWrapper\": \"a.Names\"}", "{\"parent\": \"other.mixins.json\"}", "{\"injectors\": {\"injectionPoints\": [\"a.Point\"]}}",
			"{\"injectors\": {\"dynamicSelectors\": [\"a.Selector\"]}}")) {
			assertTrue(mayLoadClasses(config, null), config);
		}
	}

	@Test
	void whatCannotBeReadCounts() throws IOException {
		var good = code(Idle.class);
		assertTrue(mayLoadClasses("{\"plugin\": \"a.Plugin\"}", new byte[]{1, 2, 3}));
		assertTrue(mayLoadClasses("{\"plugin\": \"a.Plugin\"}", Arrays.copyOf(good, good.length / 2)));
		assertTrue(mayLoadClasses("{\"plugin\": \"a.Missing\"}", good));
		assertTrue(mayLoadClasses("{\"plugin\": 5, ", good));
		assertTrue(mayLoadClasses("[]", good));
		assertTrue(mayLoadClasses("", good));
		assertTrue(TransformerGuests.mayLoadClasses(List.of("missing.mixins.json"), path -> {
			throw new NoSuchFileException(path);
		}));
	}
}
