package de.raindancer118.damascium.horizon;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Tells the worlds behind the address of one server apart, like a lobby and the survival world of a network. Since 26.4 servers keep the
 * hash of their seed to themselves, so there it takes everything else that belongs to a world and stays.
 */
final class WorldName {
	private WorldName() {}

	/** @param level whose server has told where new players appear */
	static String of(ClientLevel level) {
		var dimensions = level.connection.levels().stream().map(world -> world.identifier().toString()).collect(Collectors.toSet());
		var spawn = level.getRespawnData().globalPos();
		return of(dimensions, spawn.dimension().identifier().toString(), spawn.pos().asLong(), level.getSeaLevel(), level.getMinY(),
				level.getHeight());
	}

	/** @param dimensions all that the server has */
	static String of(Set<String> dimensions, String spawnDimension, long spawn, int sea, int bottom, int height) {
		return Integer.toHexString(Objects.hash(dimensions, spawnDimension, spawn, sea, bottom, height));
	}
}
