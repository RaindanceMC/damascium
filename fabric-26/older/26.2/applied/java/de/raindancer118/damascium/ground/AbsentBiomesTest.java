package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A layer is only answered at once if no biome around may change it, see docs/proof/ground.md, theorem 7. */
class AbsentBiomesTest {
	private static final int BOTTOM = -64;
	private static final int TOP = 320;

	@BeforeAll
	static void prepare() {
		Globe.prepare();
	}

	private static BelowSurface beneath(Globe planet, SurfaceRules.RuleSource rules, Set<Holder<Biome>> possible) {
		return new BelowSurface(rules, new WorldGenerationContext(planet.generator, planet.height), Blocks.STONE.defaultBlockState(),
				BOTTOM,
				TOP, new AbsentBiomes(possible));
	}

	@Test
	void onlyThoseThatAreNotThereAreLeftOut() {
		var planet = Globe.overworld(3);
		var plains = planet.biome(Biomes.PLAINS);
		var desert = planet.biome(Biomes.DESERT);
		var gold = Blocks.GOLD_BLOCK.defaultBlockState();
		var rules = SurfaceRules.sequence(
				SurfaceRules.ifTrue(SurfaceRules.isBiome(planet.biomes(), Biomes.DESERT),
						SurfaceRules.state(Blocks.SANDSTONE.defaultBlockState())),
				SurfaceRules.state(gold));
		var without = beneath(planet, rules, Set.of(plains));
		assertEquals(TOP, without.end);
		assertSame(gold, without.replacement(0));
		assertEquals(BOTTOM, beneath(planet, rules, Set.of(plains, desert)).end);
		assertEquals(BOTTOM, beneath(planet, rules, null).end);
		// The other way round it may not be taken for true
		var turned = SurfaceRules.ifTrue(SurfaceRules.not(SurfaceRules.isBiome(planet.biomes(), Biomes.DESERT)), SurfaceRules.state(gold));
		assertSame(gold, beneath(planet, turned, Set.of(plains)).replacement(0));
		assertEquals(BOTTOM, beneath(planet, turned, Set.of(desert)).end);
		assertNull(beneath(planet, SurfaceRules.ifTrue(SurfaceRules.isBiome(planet.biomes(), Biomes.DESERT), SurfaceRules.state(gold)),
				Set.of(plains)).replacement(0));
	}
}
