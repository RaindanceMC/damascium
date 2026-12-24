package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.platform.Additions;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToIntFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

/** What a pack may ask about the biome that the camera is in. */
final class BiomeUniforms {
	// The values of the uniform "biome_precipitation"
	static final int RAIN = 1;
	static final int SNOW = 2;

	private static final Minecraft GAME = Minecraft.getInstance();
	/** In the order of the CAT_ macros, the first that fits. */
	private static final List<Map.Entry<TagKey<Biome>, Integer>> CATEGORIES = List.of(
			Map.entry(BiomeTags.WITHOUT_WANDERING_TRADER_SPAWNS, 0), Map.entry(BiomeTags.HAS_VILLAGE_SNOWY, 7),
			Map.entry(BiomeTags.IS_HILL, 2), Map.entry(BiomeTags.IS_TAIGA, 1), Map.entry(BiomeTags.IS_OCEAN, 11),
			Map.entry(BiomeTags.IS_JUNGLE, 3), Map.entry(BiomeTags.IS_FOREST, 10), Map.entry(BiomeTags.IS_BADLANDS, 4),
			Map.entry(BiomeTags.IS_NETHER, 16), Map.entry(BiomeTags.IS_END, 8), Map.entry(BiomeTags.IS_BEACH, 9),
			Map.entry(BiomeTags.HAS_DESERT_PYRAMID, 12), Map.entry(BiomeTags.IS_RIVER, 13), Map.entry(BiomeTags.HAS_CLOSER_WATER_FOG, 14),
			Map.entry(BiomeTags.PLAYS_UNDERWATER_MUSIC, 18), Map.entry(BiomeTags.WITHOUT_ZOMBIE_SIEGES, 15),
			Map.entry(BiomeTags.IS_MOUNTAIN, 17));
	private static final int PLAINS = 5;
	private static final Map<ResourceKey<?>, Integer> BIOMES = biomes();

	/** Null outside of a world. */
	private Holder<Biome> biome;

	/** Macros for the biomes, their numbers are the same as in the uniform "biome". */
	static Map<String, String> biomeMacros() {
		var macros = new LinkedHashMap<String, String>();
		BIOMES.forEach((biome, id) -> macros.put("BIOME_" + biome.location().getPath().toUpperCase(Locale.ROOT), String.valueOf(id)));
		return macros;
	}

	private static Map<ResourceKey<?>, Integer> biomes() {
		var biomes = new LinkedHashMap<ResourceKey<?>, Integer>();
		for (var field : Biomes.class.getFields()) {
			try {
				if (field.get(null) instanceof ResourceKey<?> key) {
					biomes.put(key, biomes.size());
				}
			} catch (IllegalAccessException impossible) {
				throw new IllegalStateException(impossible);
			}
		}
		return biomes;
	}

	/** To be called at the start of each picture. */
	void begin() {
		var camera = GAME.getCameraEntity();
		biome = GAME.level == null || camera == null ? null : GAME.level.getBiome(camera.blockPosition());
	}

	void addTo(UniformTable table) {
		table.integer("biome", () -> ask(biome -> BIOMES.getOrDefault(biome.unwrapKey().orElse(null), 0)));
		table.integer("biome_category", () -> ask(BiomeUniforms::category));
		table.integer("biome_precipitation", this::precipitation);
		table.number("rainfall", () -> biome == null ? 0 : Additions.climate(biome.value()).downfall());
		table.number("temperature", this::temperature);
	}

	/** @return 0 without a biome */
	private int ask(ToIntFunction<Holder<Biome>> question) {
		return biome == null ? 0 : question.applyAsInt(biome);
	}

	private static int category(Holder<Biome> biome) {
		return CATEGORIES.stream().filter(entry -> biome.is(entry.getKey())).findFirst().map(Map.Entry::getValue).orElse(PLAINS);
	}

	/** What falls from the sky here when it rains: 0 for nothing, {@link #RAIN} or {@link #SNOW}. */
	int precipitation() {
		return ask(biome -> switch (biome.value().getPrecipitationAt(GAME.getCameraEntity().blockPosition())) {
			case NONE -> 0;
			case RAIN -> RAIN;
			case SNOW -> SNOW;
		});
	}

	float temperature() {
		return biome == null ? 0 : biome.value().getBaseTemperature();
	}

	boolean isSwamp() {
		return biome != null && biome.is(BiomeTags.HAS_CLOSER_WATER_FOG);
	}
}
