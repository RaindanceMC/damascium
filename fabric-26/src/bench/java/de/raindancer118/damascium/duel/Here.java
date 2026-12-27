package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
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
		return game.gui.overlay() != null;
	}

	static Screen screen(Minecraft game) {
		return game.gui.screen();
	}

	static void show(Minecraft game, Screen screen) {
		game.gui.setScreen(screen);
	}

	static void showHud(Minecraft game, boolean isShown) {
		if (game.gui.hud.isHidden() == isShown) {
			game.gui.hud.toggle();
		}
	}

	static RenderTarget picture(Minecraft game) {
		return game.gameRenderer.mainRenderTarget();
	}

	static ToastManager notes(Minecraft game) {
		return game.gui.toastManager();
	}

	static Camera camera(Minecraft game) {
		return game.gameRenderer.mainCamera();
	}

	/** Has all of the terrain built again. */
	static void rebuild(Minecraft game) {
		game.levelExtractor.allChanged();
	}

	static void changed(Minecraft game, BlockPos at) {
		game.levelExtractor.setBlocksDirty(at.getX(), at.getY(), at.getZ(), at.getX(), at.getY(), at.getZ());
	}

	/** What flies off while somebody digs. */
	static void dig(Minecraft game, BlockPos at, Direction side) {
		game.level.addBreakingBlockEffects(at, side, false);
	}

	/** @return all in a buffer that the processor may read */
	static int[] numbers(GpuBuffer buffer) {
		var numbers = new int[(int) (buffer.size() / Integer.BYTES)];
		try (var view = buffer.map(true, false)) {
			view.data().asIntBuffer().get(numbers);
		}
		return numbers;
	}
}
