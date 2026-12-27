package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** What the bench asks the game for, which is in another place before 26.3. */
final class Here {
	private Here() {}

	/** @return whether the game shows how far it has loaded */
	static boolean isLoading(Minecraft game) {
		return game.getOverlay() != null;
	}

	static Screen screen(Minecraft game) {
		return game.screen;
	}

	static void show(Minecraft game, Screen screen) {
		game.setScreen(screen);
	}

	static void showHud(Minecraft game, boolean isShown) {
		game.options.hideGui = !isShown;
	}

	static RenderTarget picture(Minecraft game) {
		return game.getMainRenderTarget();
	}

	static ToastManager notes(Minecraft game) {
		return game.getToastManager();
	}

	static Camera camera(Minecraft game) {
		return game.gameRenderer.getMainCamera();
	}

	/** Has all of the terrain built again. */
	static void rebuild(Minecraft game) {
		game.levelRenderer.allChanged();
	}

	static void changed(Minecraft game, BlockPos at) {
		game.levelRenderer.setBlocksDirty(at.getX(), at.getY(), at.getZ(), at.getX(), at.getY(), at.getZ());
	}

	/** What flies off while somebody digs. */
	static void dig(Minecraft game, BlockPos at, Direction side) {
		game.level.addBreakingBlockEffect(at, side);
	}
}
