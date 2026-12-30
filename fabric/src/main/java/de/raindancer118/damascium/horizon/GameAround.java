package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.engine.DrawTarget;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.shading.TerrainPasses;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;

/** What {@link Horizon} has to know about the game around it, which every version of Minecraft tells in its own way. */
final class GameAround {
	/** Distant Horizons draws the same land. */
	static final boolean ARE_SHADOWED = Platform.isLoaded("distanthorizons");

	private GameAround() {}

	/** @return whether the picture that is drawn right now is that of the player */
	static boolean areInMainPicture() {
		return DrawTarget.isMain();
	}

	static int pictureHeight() {
		return Minecraft.getInstance().getMainRenderTarget().height;
	}

	static boolean havePack() {
		return TerrainPasses.current() != null;
	}

	/** Whether that draws far terrain itself. */
	static boolean areForPack() {
		return havePack() && TerrainPasses.current().drawsHorizon();
	}

	/** Whether the graphics card has memory for anything far away. A buffer goes on in that of the computer here. */
	static boolean haveRoom() {
		return true;
	}

	/** @return how bright this side of a block is in full light */
	static float brightness(ClientLevel level, Direction side) {
		return level.getShade(side, !Engine.shadesItself());
	}

	/** @return a name for the world of a server, the same each time. Null as long as nobody knows it */
	static String world(ClientLevel level) {
		return Long.toHexString(level.getBiomeManager().biomeZoomSeed);
	}

	/**
	 * Sable keeps the blocks of ships in chunks millions of blocks away and tells the level about them like about any other.
	 *
	 * @return whether Minecraft itself keeps this chunk, so that it is a part of the landscape around the player
	 */
	static boolean isLandscape(ClientLevel level, int x, int z) {
		return level.getChunkSource().storage.inRange(x, z);
	}

	/** Light comes some ticks after its chunk. */
	static boolean areLit(ClientLevel level, ChunkPos pos) {
		return level.getLightEngine().lightOnInSection(SectionPos.of(pos, level.getMinSection()));
	}

	/** The player goes to another world. */
	static void change() {
		if (ARE_SHADOWED) {
			Takeover.stop();
		}
	}

	/** The game ends. */
	static void finish(long mostMillis) {
		if (ARE_SHADOWED) {
			Takeover.finish(mostMillis);
		}
	}
}
