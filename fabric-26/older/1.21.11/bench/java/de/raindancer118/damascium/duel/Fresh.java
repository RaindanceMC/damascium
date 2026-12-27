package de.raindancer118.damascium.duel;

import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.gamerules.GameRules;

/** The world of the bench before anybody has been in it. */
final class Fresh {
	private Fresh() {}

	static LevelSettings settings(String name) {
		return new LevelSettings(name, GameType.SPECTATOR, false, Difficulty.PEACEFUL, true,
				new GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures()), WorldDataConfiguration.DEFAULT);
	}
}
