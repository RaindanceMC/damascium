package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class WorldNameTest {
	private static final Set<String> USUAL = Set.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end");
	private static final String LAND = "minecraft:overworld";
	private static final long MIDDLE = BlockPos.asLong(0, 64, 0);

	private static String usual() {
		return WorldName.of(USUAL, LAND, MIDDLE, 63, -64, 384);
	}

	@Test
	void aWorldKeepsItsNameInWhateverOrderItsDimensionsCome() {
		var turned = new LinkedHashSet<>(List.of("minecraft:the_end", "minecraft:the_nether", "minecraft:overworld"));
		assertEquals(usual(), WorldName.of(turned, LAND, MIDDLE, 63, -64, 384));
	}

	@Test
	void whateverIsDifferentGivesAnotherName() {
		assertNotEquals(usual(), WorldName.of(Set.of(LAND), LAND, MIDDLE, 63, -64, 384), "a lobby has no Nether");
		assertNotEquals(usual(), WorldName.of(USUAL, LAND, BlockPos.asLong(8, 64, 0), 63, -64, 384));
		assertNotEquals(usual(), WorldName.of(USUAL, LAND, MIDDLE, -63, -64, 384), "flat worlds have their sea at the bottom");
		assertNotEquals(usual(), WorldName.of(USUAL, LAND, MIDDLE, 63, 0, 256));
	}
}
