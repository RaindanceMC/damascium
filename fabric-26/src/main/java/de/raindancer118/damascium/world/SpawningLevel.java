package de.raindancer118.damascium.world;

import de.raindancer118.damascium.ForeignMixins;
import java.util.Arrays;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.level.Level;

/** Implemented by {@code ServerLevel}. Knows who is next to the places where mobs may appear. Theorem 24 of docs/proof/world.md. */
public interface SpawningLevel {
	/** Whether no other mod changes which player is the nearest one or how far away it is. */
	boolean IS_SEARCH_UNCHANGED = !ForeignMixins.isIn(EntityGetter.class)
			&& Stream.of(ServerLevel.class, Level.class)
					.noneMatch(type -> ForeignMixins.isIn(type, method -> method.getReturnType() == Player.class))
			&& !ForeignMixins.isIn(Entity.class, method -> method.getReturnType() == double.class
					|| Arrays.toString(method.getGenericParameterTypes()).contains("Double"));

	NearestPlayers<Player> damascium$nearestPlayers();
}
