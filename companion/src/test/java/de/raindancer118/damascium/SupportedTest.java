package de.raindancer118.damascium;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SupportedTest {
	private static final Map<String, String> TESTED = Map.of("distanthorizons", "3.4.1", "iris", "1.8.14-beta.1+mc1.21.1",
			"sodium", "0.8.13+mc1.21.1", "create", "6.0.10");

	private static Set<String> with(String mod, String version) {
		var mods = new HashMap<>(TESTED);
		if (version == null) {
			mods.remove(mod);
		} else {
			mods.put(mod, version);
		}
		return Supported.packages(mods);
	}

	@Test
	void takesTheVersionsItWasBuiltFor() {
		assertEquals(Set.of("client", "dh", "iris", "sodium", "create"), Supported.packages(TESTED));
		assertEquals(Set.of("client", "dh", "iris", "sodium", "create"), with("sodium", "0.8.15+mc1.21.1"));
	}

	@Test
	void leavesAbsentAndUnknownModsAlone() {
		assertEquals(Set.of("client"), Supported.packages(Map.of()));
		assertEquals(Set.of("client", "dh", "iris", "sodium"), with("create", null));
		assertEquals(Set.of("client", "dh", "iris", "sodium"), with("create", "6.1.0"));
	}

	@Test
	void needsBothSidesToLightLods() {
		assertEquals(Set.of("client", "sodium", "create"), with("distanthorizons", "3.5.0"));
		assertEquals(Set.of("client", "dh", "sodium", "create"), with("iris", null));
	}

	@Test
	void doesNotTouchLodsUnderAnIrisItCannotRead() {
		assertEquals(Set.of("client", "sodium", "create"), with("iris", "1.8.12+mc1.21.1"));
	}
}
