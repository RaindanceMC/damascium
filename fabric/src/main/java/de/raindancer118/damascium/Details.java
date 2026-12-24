package de.raindancer118.damascium;

import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.GrassColor;

/** What the player leaves out of the picture, for everything that is more than a look at one setting. */
public final class Details {
	/** Of the plains. */
	public static final int SKY = 0x78A7FF;
	private static final int WATER = 0x3F76E4;
	/** Beyond everything there is, and its square is still a number. */
	public static final float NO_FOG = 1e6F;

	private static String readFrom = "";
	private static Set<String> hidden = Set.of();

	private Details() {}

	private static Set<String> hiddenParticles() {
		var names = Settings.get().hiddenParticles;
		if (!names.equals(readFrom)) {
			hidden = Arrays.stream(names.split(",")).map(String::strip).filter(name -> !name.isEmpty())
					.collect(Collectors.toUnmodifiableSet());
			readFrom = names;
		}
		return hidden;
	}

	public static boolean hasHiddenParticles() {
		return !Settings.get().hiddenParticles.isEmpty();
	}

	/** @param kind like minecraft:flame */
	public static boolean isHidden(String kind) {
		return hiddenParticles().contains(kind);
	}

	public static void hide(String kind, boolean isHidden) {
		var names = new TreeSet<>(hiddenParticles());
		if (isHidden) {
			names.add(kind);
		} else {
			names.remove(kind);
		}
		Settings.get().hiddenParticles = String.join(",", names);
	}

	/** @return the color without a biome, or -1 if only the mod it comes from knows */
	public static int plainTint(ColorResolver resolver) {
		if (resolver == BiomeColors.GRASS_COLOR_RESOLVER) {
			return GrassColor.getDefaultColor();
		}
		return resolver == BiomeColors.FOLIAGE_COLOR_RESOLVER ? FoliageColor.getDefaultColor()
				: resolver == BiomeColors.WATER_COLOR_RESOLVER ? WATER : -1;
	}

	/**
	 * @param distance how far terrain is drawn, in blocks.
	 * @return where Minecraft lets the fog at the end of the view begin
	 */
	public static float usualFogStart(float distance) {
		return distance - Math.clamp(distance / 10, 4, 64);
	}

	/** Which setting decides whether a texture moves. */
	public enum Motion {
		WATER, LAVA, FIRE, PORTAL, SCULK, BLOCK, OTHER;

		/** @param sprite path of its name, like block/water_still */
		public static Motion of(String sprite) {
			if (!sprite.startsWith("block/")) {
				return OTHER;
			}
			var name = sprite.substring("block/".length());
			if (name.startsWith("water_")) {
				return WATER;
			}
			if (name.startsWith("lava_")) {
				return LAVA;
			}
			if (name.matches("(soul_)?fire_\\d+") || name.endsWith("campfire_fire") || name.endsWith("campfire_log_lit")) {
				return FIRE;
			}
			return name.equals("nether_portal") ? PORTAL : name.contains("sculk") ? SCULK : BLOCK;
		}

		public boolean isOn(Settings settings) {
			return settings.animations && switch (this) {
				case WATER -> settings.movingWater;
				case LAVA -> settings.movingLava;
				case FIRE -> settings.movingFire;
				case PORTAL -> settings.movingPortals;
				case SCULK -> settings.movingSculk;
				case BLOCK -> settings.movingBlocks;
				case OTHER -> true;
			};
		}
	}
}
