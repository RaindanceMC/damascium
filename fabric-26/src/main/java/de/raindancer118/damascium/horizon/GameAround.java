package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.FarPainter;
import de.raindancer118.damascium.engine.FarTerrain;
import de.raindancer118.damascium.engine.PackSource;
import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.preview.Preview;
import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** What {@link Horizon} has to know about the game around it, which every version of Minecraft tells in its own way. */
public final class GameAround {
	/** Distant Horizons draws the same land. */
	static final boolean ARE_SHADOWED = Platform.isLoaded("distanthorizons");

	/** The last world that a server has told the place for new players of. */
	private static WeakReference<ClientLevel> named = new WeakReference<>(null);
	/** Whether there was no memory for the land around this world. */
	private static boolean isOutOfRoom;

	private GameAround() {}

	/** The server has just told where new players appear. */
	public static void hasSpawn(ClientLevel level) {
		boolean isNew = !named.refersTo(level);
		named = new WeakReference<>(level);
		if (isNew && Horizon.current() == null && Horizon.isOn()) {
			Horizon.restart();
		}
	}

	/** All terrain is built again. Something else may draw it from now on, like after the player took off a resource pack. */
	public static void looksChanged() {
		if (Horizon.current() != null) {
			Horizon.current().looksChanged();
		} else if (!isOutOfRoom && Horizon.isOn()) {
			Horizon.restart();
		}
	}

	/** @return whether the terrain in the picture is ours, so that something can go on behind it */
	static boolean areInMainPicture() {
		return Engine.current() != null && !Preview.isDrawing();
	}

	static int pictureHeight() {
		return Minecraft.getInstance().gameRenderer.mainRenderTarget().height;
	}

	static boolean havePack() {
		return PackSource.isOn();
	}

	/** Whether that draws far terrain itself. */
	static boolean areForPack() {
		return PackSource.drawsHorizon();
	}

	/** Whether the graphics card has memory for anything far away. */
	static boolean haveRoom() {
		isOutOfRoom = !FarTerrain.open();
		return !isOutOfRoom;
	}

	/** @return how bright this side of a block is in full light */
	static float brightness(ClientLevel level, Direction side) {
		return level.cardinalLighting().byFace(side);
	}

	/** @return a name for the world of a server, the same each time. Null until its server has told where new players appear */
	static String world(ClientLevel level) {
		return named.refersTo(level) ? WorldName.of(level) : null;
	}

	/** @return whether this chunk is a part of the landscape around the player. No mod for this version tells the level about others */
	static boolean isLandscape(ClientLevel level, int x, int z) {
		return true;
	}

	/** Light comes some ticks after its chunk. */
	static boolean areLit(ClientLevel level, ChunkPos pos) {
		return level.getLightEngine().lightOnInColumn(SectionPos.getZeroNode(pos.x(), pos.z()));
	}

	/** The player goes to another world. */
	static void change() {
		isOutOfRoom = false;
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

	/**
	 * Before the terrain nearby is drawn.
	 *
	 * @return what draws beyond the render distance, or null if nothing does or a shader pack will. If the graphics card has no memory left
	 * for it, there is nothing until the next world
	 */
	public static FarPainter beyond(Engine engine, Matrix4fc view, Matrix4f projection, Vec3 camera) {
		var horizon = Horizon.current();
		if (horizon == null || Preview.isDrawing()) {
			return null;
		}
		try {
			horizon.update(engine, camera);
			if (areForPack()) {
				return null;
			}
			var turned = new Matrix4f(view);
			horizon.drawBorder(turned, projection, camera);
			horizon.draw(turned, projection, camera);
			return FarPainter.takeReady();
		} catch (RuntimeException failure) {
			FarTerrain.get().startOver(failure);
			Horizon.enter(null);
			isOutOfRoom = true;
			return null;
		}
	}
}
