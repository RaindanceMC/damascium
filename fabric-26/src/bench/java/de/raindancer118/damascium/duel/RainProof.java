package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.engine.Rain;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * Compares pictures of rain and snow drawn by Damascium with those that Minecraft draws of the same moment, with
 * {@code -Dduel.rainproof=true}. See O9 of docs/proof/older.md.
 */
final class RainProof {
	static final boolean WANTED = Boolean.getBoolean("duel.rainproof");
	/** Yaw and pitch. */
	private static final float[][] LOOKS = {{135, 8}, {20, -40}, {250, 60}, {300, 0}, {80, -89}};
	/** The corners of a curtain can be rounded to another pixel than those of its parts, so one in so many pixels with rain may differ. */
	private static final int PER_OTHER = 100;
	/** Fewer pixels with rain than this are a picture of nothing. */
	private static final int FEWEST = 1000;

	private NativeImage ours;
	private NativeImage theirs;

	private RainProof() {}

	static void plan(Minecraft game, String key) {
		Duel.step(1, () -> {
			// The light holds still as well then
			Duel.everything = false;
			Duel.command("gamerule max_block_modifications 10000000");
			Duel.command("weather rain");
			Duel.command("execute as @a at @s run fillbiome ~-24 ~-24 ~-24 ~24 ~24 ~24 minecraft:plains");
		});
		planWeather(game, key, "rain");
		Duel.step(3, () -> Duel.command("execute as @a at @s run fillbiome ~ ~-24 ~-24 ~24 ~24 ~24 minecraft:snowy_plains"));
		planWeather(game, key, "both");
		Duel.step(3, () -> Duel.command("execute as @a at @s run fillbiome ~-24 ~-24 ~-24 ~24 ~24 ~24 minecraft:snowy_plains"));
		planWeather(game, key, "snow");
		Duel.step(1, () -> {
			Duel.everything = null;
			Duel.command("weather clear");
		});
	}

	private static void planWeather(Minecraft game, String key, String weather) {
		// It takes five seconds until all of it is there
		Duel.step(8, () -> {});
		Duel.step(0, () -> Duel.freeze(game));
		for (boolean isImproved : List.of(false, true)) {
			Duel.step(4, () -> game.options.improvedTransparency().set(isImproved));
			for (var look : LOOKS) {
				var name = "%s-%s-%d%s".formatted(key.replace('/', '-'), weather, (int) look[0], isImproved ? "-improved" : "");
				new RainProof().planView(game, name, look);
			}
		}
		Duel.step(1, () -> {
			game.options.improvedTransparency().set(false);
			Duel.unfreeze(game);
		});
	}

	private void planView(Minecraft game, String name, float[] look) {
		Duel.step(1, () -> {
			Duel.look(game, look[0]);
			game.player.setXRot(look[1]);
			game.player.xRotO = look[1];
			Rain.on = true;
		});
		Duel.step(0, () -> {
			if (!Rain.isReady()) {
				System.out.println("DUEL " + name + " FAILED, Minecraft has drawn the weather");
			}
			Duel.shoot(image -> ours = image);
		});
		Duel.step(0, () -> Rain.on = false);
		Duel.step(0, () -> Duel.shoot(image -> theirs = image));
		Duel.step(0, () -> Duel.isRainless = true);
		Duel.step(0, () -> Duel.shoot(image -> compare(name, image)));
		Duel.step(0, () -> {
			Duel.isRainless = false;
			Rain.on = true;
		});
	}

	private void compare(String name, NativeImage dry) {
		int[] ourPixels = ours.getPixels();
		int[] theirPixels = theirs.getPixels();
		int[] dryPixels = dry.getPixels();
		int wet = 0;
		int other = 0;
		int far = 0;
		for (int i = 0; i < theirPixels.length; i++) {
			wet += apart(theirPixels[i], dryPixels[i]) > 0 ? 1 : 0;
			int apart = apart(ourPixels[i], theirPixels[i]);
			other += apart > 0 ? 1 : 0;
			far += apart > 1 ? 1 : 0;
		}
		System.out.println("DUEL %s: %,d pixels with rain or snow, %,d not the same, %,d by more than one step of 255%s".formatted(name,
				wet,
				other, far, wet < FEWEST ? ", FAILED, there is none" : (long) far * PER_OTHER > wet ? ", FAILED, that is too many" : ""));
		Duel.save(ours, name + "-ours");
		Duel.save(theirs, name + "-theirs");
		dry.close();
	}

	/** @return how far two colors are apart in the channel where they differ most */
	private static int apart(int one, int two) {
		int most = 0;
		for (int shift = 0; shift < 32; shift += 8) {
			most = Math.max(most, Math.abs((one >>> shift & 255) - (two >>> shift & 255)));
		}
		return most;
	}
}
