package de.raindancer118.damascium.ground;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceRules.ConditionSource;
import net.minecraft.world.level.levelgen.SurfaceRules.RuleSource;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.placement.CaveSurface;
import org.junit.jupiter.api.Test;

class BelowSurfaceTest {
	private static final int BOTTOM = -64;
	private static final int TOP = 320;
	private final Random random = new Random(118);

	private VerticalAnchor anchor() {
		int distance = random.nextInt(60);
		return switch (random.nextInt(3)) {
			case 0 -> VerticalAnchor.absolute(distance - 40);
			case 1 -> VerticalAnchor.aboveBottom(distance);
			default -> VerticalAnchor.belowTop(distance);
		};
	}

	private ConditionSource condition() {
		return switch (random.nextInt(20)) {
			case 0 -> SurfaceRules.hole();
			case 1 -> SurfaceRules.steep();
			case 2 -> SurfaceRules.isBiome(Biomes.PLAINS, Biomes.DESERT);
			case 3 -> SurfaceRules.stoneDepthCheck(random.nextInt(4), random.nextBoolean(), random.nextInt(2) * 6,
					random.nextBoolean() ? CaveSurface.FLOOR : CaveSurface.CEILING);
			case 4 -> SurfaceRules.waterBlockCheck(random.nextInt(4) - 2, random.nextInt(3) - 1);
			case 5 -> SurfaceRules.noiseCondition(Noises.SURFACE, -0.1);
			case 6 -> SurfaceRules.yStartCheck(anchor(), random.nextInt(3) - 1);
			case 7, 8, 9 -> SurfaceRules.yBlockCheck(anchor(), random.nextInt(4) == 0 ? 1 : 0);
			case 10, 11 -> SurfaceRules.not(condition());
			case 12, 13, 14 -> SurfaceRules.abovePreliminarySurface();
			default -> SurfaceRules.verticalGradient("test" + random.nextInt(3), anchor(), anchor());
		};
	}

	private RuleSource rule(int depth) {
		int kind = random.nextInt(depth == 0 ? 6 : 20);
		if (kind == 0) {
			return SurfaceRules.bandlands();
		}
		if (kind < 6) {
			return SurfaceRules.state(List.of(Blocks.DEEPSLATE, Blocks.BEDROCK, Blocks.STONE, Blocks.WATER, Blocks.GRASS_BLOCK)
					.get(random.nextInt(5)).defaultBlockState());
		}
		if (kind < 14) {
			return SurfaceRules.ifTrue(condition(), rule(depth - 1));
		}
		var parts = new RuleSource[1 + random.nextInt(4)];
		for (int i = 0; i < parts.length; i++) {
			// A rule without a condition hides all that follow
			parts[i] = i < parts.length - 1 ? SurfaceRules.ifTrue(condition(), rule(depth - 1)) : rule(depth - 1);
		}
		return SurfaceRules.sequence(parts);
	}

	@Test
	void saysWhatMinecraftsRulesSay() {
		var planet = Planet.overworld(118);
		var chunk = planet.empty(3, -7);
		planet.addBiomes(chunk);
		planet.addStone(chunk);
		var world = new WorldGenerationContext(planet.generator, planet.height);
		var stone = Blocks.STONE.defaultBlockState();
		List<Holder<Biome>> biomes = List.of(planet.biome(Biomes.PLAINS), planet.biome(Biomes.DESERT), planet.biome(Biomes.SNOWY_PLAINS));
		int certain = 0;
		int varying = 0;
		int staying = 0;
		for (int round = 0; round < 6000; round++) {
			var rules = rule(4);
			var beneath = new BelowSurface(rules, world, stone, BOTTOM, TOP, any -> false);
			var context = new SurfaceRules.Context(planet.random.surfaceSystem(), planet.random, chunk, chunk.noiseChunk,
					place -> biomes.get(random.nextInt(3)), planet.biomes(), world);
			var rule = rules.apply(context);
			for (int column = 0; column < 4 && beneath.end > BOTTOM; column++) {
				int x = chunk.getPos().getMinBlockX() + random.nextInt(16);
				int z = chunk.getPos().getMinBlockZ() + random.nextInt(16);
				context.updateXZ(x, z);
				int end = beneath.endsAtSurface ? Math.min(beneath.end, context.getMinSurfaceLevel()) : beneath.end;
				for (int i = 0; i < 12; i++) {
					int y = BOTTOM + random.nextInt(end - BOTTOM);
					BlockState first = ask(context, rule, x, y, z);
					if (beneath.varies(y)) {
						varying++;
						for (int again = 0; again < 3; again++) {
							assertSame(first, ask(context, rule, x, y, z));
						}
					} else if (beneath.replacement(y) != null) {
						certain++;
						assertSame(beneath.replacement(y), first);
						assertTrue(BelowSurface.isSolid(first));
					} else {
						staying++;
						assertEquals(stone, first == null ? stone : first);
					}
				}
			}
		}
		System.out.println("BENEATH certain " + certain + ", varying " + varying + ", staying " + staying);
		assertTrue(certain > 10_000 && varying > 10_000 && staying > 10_000);
	}

	private BlockState ask(SurfaceRules.Context context, SurfaceRules.SurfaceRule rule, int x, int y, int z) {
		int water = random.nextBoolean() ? Integer.MIN_VALUE : y + random.nextInt(20) - 4;
		context.updateY(random.nextInt(12), random.nextInt(12), water, x, y, z);
		return rule.tryApply(x, y, z);
	}

	/** Two thirds of a chunk of the overworld are answered without asking for a single block. */
	@Test
	void knowsTheOverworld() {
		var planet = Planet.overworld(118);
		var settings = planet.generator.generatorSettings().value();
		var beneath = new BelowSurface(settings.surfaceRule(), new WorldGenerationContext(planet.generator, planet.height),
				settings.defaultBlock(), BOTTOM, TOP, any -> false);
		assertEquals(TOP, beneath.end);
		assertTrue(beneath.endsAtSurface);
		for (int y = BOTTOM; y < TOP; y++) {
			assertSame(y == BOTTOM ? Blocks.BEDROCK.defaultBlockState()
					: y >= BOTTOM + 5 && y <= 0 ? Blocks.DEEPSLATE.defaultBlockState() : null, beneath.replacement(y));
			assertEquals(y > BOTTOM && y < BOTTOM + 5 || y > 0 && y < 8, beneath.varies(y));
		}
	}
}
