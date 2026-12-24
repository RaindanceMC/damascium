package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.preview.Preview;
import de.raindancer118.damascium.preview.Stage;
import de.raindancer118.damascium.shading.Shading;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;

/**
 * Pictures of the window next to the settings and how long it takes to show each: tools/duel.sh preview damascium -Dduel.show=true
 * -Dduel.preview=true, with -Dduel.brief=true only where it is switched
 */
final class Previews {
	private static long since;
	private static int frames;

	private Previews() {}

	private static void look(String name, Runnable change) {
		Show.step(0, () -> {
			since = System.nanoTime();
			frames = 0;
			change.run();
			Preview.changed();
		});
		Show.await(() -> {
			frames++;
			return Preview.isFinished();
		});
		Show.step(0.1, () -> System.out.printf(Locale.ROOT, "PREVIEW %s: %.0f ms, %d frames, %d MB%n", name,
				(System.nanoTime() - since) / 1e6, frames, Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory() >> 20));
		Show.step(0, () -> Show.shoot("preview-" + name));
	}

	/** The last row of the last page says what the window shows. Ends with the landscape. */
	private static void choose(boolean isInWorld) {
		Show.step(1, () -> Show.clickPage(7));
		for (var side : isInWorld ? List.of("landscape", "real", "landscape") : List.of("real", "landscape")) {
			look((isInWorld ? "world-" : "") + "choose-" + side,
					() -> Show.click(706 * Show.unit(), (76 + 22 + 44 * 9 + 28) * Show.unit()));
		}
	}

	static void plan(Minecraft game, boolean isInWorld) {
		var options = game.options;
		var own = Settings.get();
		var place = isInWorld ? "world-" : "";
		Show.step(1, () -> {
			own.previewInMenu = own.previewInWorld = !isInWorld;
			game.setScreen(new VideoSettingsScreen(isInWorld ? new PauseScreen(true) : game.screen, game, options));
		});
		choose(isInWorld);
		// Without a row under the mouse, which would decide about day and night
		Show.step(0, () -> Show.clickPage(0));
		if (Boolean.getBoolean("duel.brief")) {
			Show.step(1, () -> game.screen.onClose());
			return;
		}
		look(place + "start", () -> {});
		for (int distance : isInWorld ? new int[] {8} : new int[] {8, 16, 32, 64, 128}) {
			look(place + distance, () -> options.renderDistance().set(distance));
		}
		if (!isInWorld) {
			look("12", () -> options.renderDistance().set(12));
		}
		look(place + "clouds-off", () -> options.cloudStatus().set(CloudStatus.OFF));
		look(place + "clouds-fancy", () -> options.cloudStatus().set(CloudStatus.FANCY));
		if (isInWorld) {
			Show.step(1, () -> game.screen.onClose());
			Show.step(1, () -> game.setScreen(null));
			Show.step(0, () -> Show.shoot("preview-world-after"));
			return;
		}
		look("particles-few", () -> options.particles().set(ParticleStatus.MINIMAL));
		look("particles-all", () -> options.particles().set(ParticleStatus.ALL));
		look("fast", () -> options.graphicsMode().set(GraphicsStatus.FAST));
		look("fabulous", () -> options.graphicsMode().set(GraphicsStatus.FABULOUS));
		look("fancy", () -> options.graphicsMode().set(GraphicsStatus.FANCY));
		look("night", () -> Preview.stage(Stage.NIGHT));
		look("rain", () -> Preview.stage(Stage.RAIN));
		look("day", () -> Preview.stage(Stage.DAY));
		look("bare", () -> own.itemFrames = own.paintings = own.armorStands = own.beaconBeams = own.fog = own.sun = false);
		look("whole", () -> own.itemFrames = own.paintings = own.armorStands = own.beaconBeams = own.fog = own.sun = true);
		if (!Shading.selected().isEmpty()) {
			var pack = Shading.selected();
			look("pack-off", () -> Shading.select(""));
			look("pack-on", () -> Shading.select(pack));
		}
		look("minecraft", () -> {
			own.renderer = false;
			Preview.rebuild();
		});
		look("damascium", () -> {
			own.renderer = true;
			Preview.rebuild();
		});
		Show.step(1, () -> {
			options.renderDistance().set(12);
			game.screen.onClose();
		});
		Show.step(0, () -> Show.shoot("preview-closed"));
	}
}
