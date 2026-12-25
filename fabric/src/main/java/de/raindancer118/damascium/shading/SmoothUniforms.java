package de.raindancer118.damascium.shading;

import de.raindancer118.damascium.shaders.Directives;
import java.util.function.DoubleSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/**
 * Values that follow others slowly. They have to be asked for in every picture.
 *
 * <p>Next to those that belong to every pack these are uniforms of well known packs, which Iris had before packs could define their own.
 * The times are in tenths of a second, as {@link SmoothedValue} counts them.
 */
final class SmoothUniforms {
	private static final Minecraft GAME = Minecraft.getInstance();
	private static final float A_YEAR = 365 * 24 * 60 * 60;
	/** In blocks, above this it counts as snow. */
	private static final int SNOW_LINE = 96;

	private final WorldUniforms world;
	private final BiomeUniforms biome;
	private final Directives directives;

	SmoothUniforms(WorldUniforms world, BiomeUniforms biome, Directives directives) {
		this.world = world;
		this.biome = biome;
		this.directives = directives;
	}

	void addTo(UniformTable table) {
		var wetness = world.smoothed.add();
		table.number("wetness",
				() -> wetness.follow(world.rain(), directives.wetnessHalfLife, directives.drynessHalfLife, world.frameTime));
		var block = world.smoothed.add();
		var sky = world.smoothed.add();
		table.ints("eyeBrightnessSmooth", 2, to -> {
			PlayerUniforms.eyeBrightness(to);
			to[0] = (int) block.follow(to[0], directives.eyeBrightnessHalfLife, directives.eyeBrightnessHalfLife, world.frameTime);
			to[1] = (int) sky.follow(to[1], directives.eyeBrightnessHalfLife, directives.eyeBrightnessHalfLife, world.frameTime);
		});
		// Uniforms of well known packs that Iris had before packs could define their own
		smooth(table, "rainStrengthS", 15, 15, world::rain);
		smooth(table, "rainFactor", 15, 15, world::rain);
		smooth(table, "rainStrengthShiningStars", 10, 11, world::rain);
		smooth(table, "rainStrengthS2", 70, 1, world::rain);
		smooth(table, "isDry", 20, 10, () -> biome.precipitation() == 0 ? 1 : 0);
		smooth(table, "isRainy", 20, 10, () -> biome.precipitation() == BiomeUniforms.RAIN ? 1 : 0);
		smooth(table, "isSnowy", 20, 10, () -> biome.precipitation() == BiomeUniforms.SNOW ? 1 : 0);
		smooth(table, "frameTimeSmooth", 5, 5, () -> world.frameTime);
		smooth(table, "eyeBrightnessM", 5, 5, PlayerUniforms::skyAtEyes);
		smooth(table, "inSwamp", 5, 5, () -> biome.isSwamp() ? 1 : 0);
		smooth(table, "isPrecipitationRain", 6, 6,
				() -> biome.precipitation() == BiomeUniforms.RAIN && world.position()[1] < SNOW_LINE ? 1 : 0);
		smooth(table, "touchmybody", 0, 0.1F, () -> PlayerUniforms.ask(player -> player.hurtTime > 0 || player.deathTime > 0) ? 0.4F : 0);
		smooth(table, "sneakSmooth", 2, 0.9F, () -> PlayerUniforms.ask(Entity::isCrouching) ? 1 : 0);
		smooth(table, "burningSmooth", 1, 2, () -> PlayerUniforms.ask(Entity::isOnFire) ? 1 : 0);
		var cave = world.smoothed.add();
		table.number("isEyeInCave", () -> {
			float depth = cave.follow(GAME.getCameraEntity().getEyeY() < 5 ? 1 - PlayerUniforms.skyAtEyes() : 0, 6, 12, world.frameTime);
			return PlayerUniforms.fluid() == 0 ? depth : 0;
		});
		var hasMoved = world.smoothed.add();
		smooth(table, "starter", 20, 20, () -> {
			double way = Math.abs(moved(0)) + Math.abs(moved(1)) + Math.abs(moved(2));
			return hasMoved.follow(way > 0 && way < 1 ? 1 : 0, 0, A_YEAR, world.frameTime);
		});
		table.number("velocity", this::velocity);
		var speed = world.smoothed.add();
		table.number("effectStrength",
				() -> 1 - Math
						.exp(-speed.follow(world.frameTime == 0 ? 0 : velocity() / world.frameTime, 1, 1.5F, world.frameTime) * 0.003906F));
		table.number("BiomeTemp", biome::temperature);
		table.number("timeAngle", SmoothUniforms::timeOfDay);
		table.number("timeBrightness", () -> Math.max(Math.sin(timeOfDay() * Math.PI * 2), 0));
		table.number("moonBrightness", () -> Math.max(Math.sin(timeOfDay() * Math.PI * -2), 0));
		table.number("shadowFade", () -> fade(0.23, 100));
		table.number("shdFade", () -> fade(0.225, 40));
		table.number("blindFactor", () -> {
			float root = Math.clamp(PlayerUniforms.blindness() * 2 - 1, 0F, 1F);
			return root * root;
		});
		table.number("day", SmoothUniforms::day);
		table.number("night", SmoothUniforms::night);
		table.number("dawnDusk", () -> 1 - day() - night());
	}

	private void smooth(UniformTable table, String name, float up, float down, DoubleSupplier value) {
		var smooth = world.smoothed.add();
		table.number(name, () -> smooth.follow((float) value.getAsDouble(), up, down, world.frameTime));
	}

	/** How far the camera has moved along an axis since the last picture. */
	private double moved(int axis) {
		return world.position()[axis] - world.previousPosition()[axis];
	}

	private static float timeOfDay() {
		return WorldUniforms.dayTime(true) / (float) WorldUniforms.TICKS_PER_DAY;
	}

	private float velocity() {
		double x = moved(0);
		double y = moved(1);
		double z = moved(2);
		return (float) Math.sqrt(x * x + y * y + z * z);
	}

	/** 1 while the sun or the moon is up, 0 when it stands at the horizon. */
	private double fade(double from, double speed) {
		return Math.clamp(1 - (Math.abs(Math.abs(world.sunAngle() - 0.5) - 0.25) - from) * speed, 0, 1);
	}

	private static float hoursToNoon() {
		return Math.abs((WorldUniforms.dayTime(true) / 1000F + 6) % 24 - 12);
	}

	private static float day() {
		return Math.clamp(5.4F - hoursToNoon(), 0, 1);
	}

	private static float night() {
		return Math.clamp(hoursToNoon() - 6, 0, 1);
	}
}
