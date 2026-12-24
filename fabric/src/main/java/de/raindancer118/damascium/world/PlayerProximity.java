package de.raindancer118.damascium.world;

import de.raindancer118.damascium.ForeignMixins;
import java.io.Serializable;
import java.util.Arrays;
import java.util.stream.Stream;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.level.Level;

/**
 * Finds out from the positions of the players whether a chunk is close enough to one of them to live. Minecraft looks into two maps first,
 * although nearly all chunks are too far away from everybody. Theorem 21 of docs/proof/world.md.
 */
public final class PlayerProximity {
	/** Minecraft's distance of 128 blocks. */
	private static final double MAX_DISTANCE_SQR = 128 * 128;
	private static final ServerPlayer[] NO_PLAYERS = {};

	/** Implemented by {@code PlayerMap}, which has all players of a world, and by {@code ChunkMap}. */
	public interface Players {
		PlayerProximity damascium$proximity();
	}

	/** Only there to get the name of a method, which differs between the loaders. */
	private interface IsCloseEnough extends Serializable {
		boolean test(ChunkMap chunks, ServerPlayer player, ChunkPos chunk);
	}

	/** Whether no other mod changes how far a chunk may be away. */
	private static final class VanillaDistance {
		static final boolean IS_UNCHANGED = Stream
				.of("damascium$firstTheDistance", ForeignMixins.name((IsCloseEnough) ChunkMap::playerIsCloseEnoughForSpawning))
				.noneMatch(method -> ForeignMixins.isChanged(ChunkMap.class, method));
	}

	/** Whether no other mod changes which player is the nearest one or how far away it is. */
	private static final class VanillaSearch {
		static final boolean IS_UNCHANGED = !ForeignMixins.isIn(EntityGetter.class)
				&& Stream.of(ServerLevel.class, Level.class)
						.noneMatch(type -> ForeignMixins.isIn(type, method -> method.getReturnType() == Player.class))
				&& !ForeignMixins.isIn(Entity.class, method -> method.getReturnType() == double.class
						|| Arrays.toString(method.getGenericParameterTypes()).contains("Double"));
	}

	/** For the positions where mobs may appear. */
	public final NearestPlayers<Player> nearest = new NearestPlayers<>();
	private ServerPlayer[] players = NO_PLAYERS;

	public void add(ServerPlayer player) {
		if (Arrays.stream(players).noneMatch(player::equals)) {
			players = Arrays.copyOf(players, players.length + 1);
			players[players.length - 1] = player;
		}
	}

	public void remove(ServerPlayer player) {
		nearest.invalidate();
		players = Arrays.stream(players).filter(other -> !player.equals(other)).toArray(ServerPlayer[]::new);
	}

	/** @return false only if Minecraft would not find anybody either */
	public boolean isPlayerNear(ChunkPos chunk) {
		return !VanillaDistance.IS_UNCHANGED || isPlayerNear(chunk.x, chunk.z);
	}

	boolean isPlayerNear(int chunkX, int chunkZ) {
		for (var player : players) {
			var position = player.position();
			if (isClose(chunkX, chunkZ, position.x, position.z) && !player.isSpectator()) {
				return true;
			}
		}
		return false;
	}

	boolean isDistanceUnchanged() {
		return VanillaDistance.IS_UNCHANGED;
	}

	/** @return x and z of every chunk with a player in it who is not a spectator, each chunk once */
	int[] playerChunks() {
		var chunks = new int[2 * players.length];
		int count = 0;
		for (var player : players) {
			var position = player.position();
			int x = chunkCoord(position.x);
			int z = chunkCoord(position.z);
			boolean isNew = !player.isSpectator();
			for (int i = 0; i < count && isNew; i += 2) {
				isNew = chunks[i] != x || chunks[i + 1] != z;
			}
			if (isNew) {
				chunks[count++] = x;
				chunks[count++] = z;
			}
		}
		return Arrays.copyOf(chunks, count);
	}

	static int chunkCoord(double block) {
		return Mth.floor(block) >> 4;
	}

	/** @return true if {@link #nearest} finds the same players as Minecraft */
	public static boolean isSearchUnchanged() {
		return VanillaSearch.IS_UNCHANGED;
	}

	/** Has the operations of {@code ChunkMap.euclideanDistanceSquared} in the same order. */
	static boolean isClose(int chunkX, int chunkZ, double x, double z) {
		double toX = (chunkX << 4) + 8 - x;
		double toZ = (chunkZ << 4) + 8 - z;
		return toX * toX + toZ * toZ < MAX_DISTANCE_SQR;
	}
}
