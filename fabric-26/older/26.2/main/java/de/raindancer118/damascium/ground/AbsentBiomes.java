package de.raindancer118.damascium.ground;

import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.SurfaceRules;

/**
 * Says which conditions of the rules for the surface never hold in a chunk, because they want biomes that are not there. Without that the
 * sulfur caves, which may be at any height, would make every block of every chunk depend on its biome.
 *
 * @param possible all biomes in the chunk and those next to it, null if nobody knows
 */
record AbsentBiomes(Set<Holder<Biome>> possible) implements Predicate<SurfaceRules.ConditionSource> {
	@Override
	public boolean test(SurfaceRules.ConditionSource condition) {
		return possible != null && condition instanceof SurfaceRules.BiomeConditionSource biomes && biomes.canNeverMatch(possible);
	}
}
