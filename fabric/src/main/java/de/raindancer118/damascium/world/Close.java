package de.raindancer118.damascium.world;

import de.raindancer118.damascium.Foreign;
import java.io.Serializable;
import java.util.Arrays;
import java.util.stream.Stream;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.level.Level;

/** Whether a player is close enough to a chunk for it to live. See docs/proof/world.md, theorem 21. */
public final class Close {
	/** Minecraft's distance, squared. */
	private static final double FAR = 128 * 128;
	private static final ServerPlayer[] NOBODY = {};

	/** The map of all players in a world. */
	public interface Players {
		Close damascium$close();
	}

	private interface Asking extends Serializable {
		boolean ask(ChunkMap chunks, ServerPlayer player, ChunkPos chunk);
	}

	private static final class Theirs {
		static final boolean MINECRAFTS = Stream.of("damascium$firstTheDistance", Foreign.name((Asking) ChunkMap::playerIsCloseEnoughForSpawning))
			.noneMatch(method -> Foreign.isChanged(ChunkMap.class, method));
	}

	private static final class Finding {
		static final boolean MINECRAFTS = !Foreign.isIn(EntityGetter.class) && Stream.of(ServerLevel.class, Level.class).noneMatch(type -> Foreign.isIn(type, method -> method.getReturnType() == Player.class))
			&& !Foreign.isIn(Entity.class, method -> method.getReturnType() == double.class || Arrays.toString(method.getGenericParameterTypes()).contains("Double"));
	}

	public final Nearest<Player> nearest = new Nearest<>();
	private ServerPlayer[] all = NOBODY;

	/** Like in any other map, whoever is there already stays. */
	public void come(ServerPlayer player) {
		if (Arrays.stream(all).noneMatch(player::equals)) {
			all = Arrays.copyOf(all, all.length + 1);
			all[all.length - 1] = player;
		}
	}

	public void go(ServerPlayer player) {
		nearest.forget();
		all = Arrays.stream(all).filter(other -> !player.equals(other)).toArray(ServerPlayer[]::new);
	}

	/** @return false only if Minecraft would not find anybody either */
	public boolean isAnybody(ChunkPos chunk) {
		if (!Theirs.MINECRAFTS) {
			return true;
		}
		for (var player : all) {
			var place = player.position();
			if (isClose(chunk.x, chunk.z, place.x, place.z) && !player.isSpectator()) {
				return true;
			}
		}
		return false;
	}

	/** Whether nobody else has a say in which player is the nearest one. */
	public static boolean isMinecraftsNearest() {
		return Finding.MINECRAFTS;
	}

	static boolean isClose(int chunkX, int chunkZ, double x, double z) {
		double toX = (chunkX << 4) + 8 - x;
		double toZ = (chunkZ << 4) + 8 - z;
		return toX * toX + toZ * toZ < FAR;
	}
}
