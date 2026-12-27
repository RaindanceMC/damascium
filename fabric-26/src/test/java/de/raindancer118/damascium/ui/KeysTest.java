package de.raindancer118.damascium.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.client.KeyMapping;
import org.junit.jupiter.api.Test;

class KeysTest {
	/** Those that the README promises. */
	@Test
	void hasOnesForShaderPacks() {
		var names = Stream.of(Keys.addTo(new KeyMapping[0])).map(key -> key.getName().replace("key.damascium.", ""));
		assertEquals(Set.of("reloadShaders", "toggleShaders", "openShaders", "zoom", "photo", "toggleExtras", "nightEyes", "redstoneSigns"),
				names.collect(Collectors.toSet()));
	}
}
