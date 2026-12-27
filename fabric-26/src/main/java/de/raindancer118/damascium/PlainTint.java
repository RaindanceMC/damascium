package de.raindancer118.damascium;

import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.DryFoliageColor;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.GrassColor;

/** The colors of plants and water without a biome. */
public final class PlainTint {
	private static final int WATER = 0x3F76E4;

	private PlainTint() {}

	/** @return -1 if only the mod it comes from knows */
	public static int of(ColorResolver resolver) {
		if (resolver == BiomeColors.GRASS_COLOR_RESOLVER) {
			return GrassColor.getDefaultColor();
		}
		if (resolver == BiomeColors.FOLIAGE_COLOR_RESOLVER) {
			return FoliageColor.FOLIAGE_DEFAULT;
		}
		return resolver == BiomeColors.DRY_FOLIAGE_COLOR_RESOLVER ? DryFoliageColor.FOLIAGE_DRY_DEFAULT
				: resolver == BiomeColors.WATER_COLOR_RESOLVER ? WATER : -1;
	}
}
