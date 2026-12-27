package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.Preset;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.effects.Effects;
import de.raindancer118.damascium.horizon.Horizon;
import de.raindancer118.damascium.looks.BlockLooks;
import de.raindancer118.damascium.shading.Shading;
import de.raindancer118.damascium.ui.PresetOptions;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.CrashReport;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.core.BlockPos;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/**
 * Stays open and does what a file asks for, to work on a shader pack without starting the game each time: tools/duel.sh studio damascium
 * -Dduel.show=true -Dduel.studio=/some/folder. The packs in there are links in its game folder, see tools/studio.sh.
 *
 * <p>The folder gets a file "do" with one of the steps below per line, which is gone once they are done.
 */
public final class Studio {
	// place 0 0 25 -45 10: above that column, looking there
	// reload: reads the pack again
	// select name: another pack, or none
	// option NAME VALUE: one of the pack
	// setting name value: one of ours
	// preset TOASTER: like a click on it
	// scale 3: how large the GUI is, 0 for as large as it fits
	// command time set noon
	// gui on: with the hand, or off
	// cape on: for all players, or off
	// key 296: pressed once, by the number GLFW has for it
	// renew: the pictures everything is drawn into
	// size 1280 720: of the window
	// wait 2
	// shot name
	// film name 12 0.05 say hello: so many pictures, so long after each other, of what a command does
	// time name: how long pictures take
	// terrarium: a small world for the living world in the air, see Terrarium
	// look ~1 ~5 ~3 90 10: a place in there
	// garden setblock ~ ~ ~ x: a command from the middle of it
	// living: how much of the living world is there
	// settings 4: opens them at that page, 104 for the advanced ones
	// click 700 98: in them, in their units
	// hover 700 98: the same without a click
	// wheel -3: scrolls down in whatever is open
	// close: whatever is open
	// spin 200: degrees per second from now on, 0 to stop
	// hold right 1.5: forward, back, left, right, jump, sneak or use, for so many seconds
	// push forward on: the same until it is off again, while other steps go on
	// camera: where it is and where it looks
	// report: what a crash report would say about us
	// quit

	static final String FOLDER = System.getProperty("duel.studio");
	/** Settings after which the far landscape starts over, as in the screen for them. */
	private static final Set<String> REOPENED = Set.of("horizon", "sketches", "explores", "renderer");
	private static final double PAUSE = 0.2;

	/** Whether all players do. */
	public static boolean wearsCape;

	private Studio() {}

	static void plan(Minecraft game) {
		Show.step(1, () -> {
			Garden.calmDown();
			game.options.pauseOnLostFocus = false;
			game.options.framerateLimit().set(260);
			game.options.enableVsync().set(false);
			game.options.renderDistance().set(Integer.getInteger("duel.rd", 8));
			game.options.broadcastOptions();
			game.options.hideGui = true;
			System.out.println("STUDIO ready");
		});
		listen(game);
	}

	/** Asks for the next steps once those before are done. */
	private static void listen(Minecraft game) {
		Steps.add(() -> {
			var file = Path.of(FOLDER, "do");
			boolean goesOn = true;
			if (Files.exists(file)) {
				try {
					var lines = Files.readAllLines(file);
					for (var line : lines) {
						if (!line.isBlank()) {
							goesOn &= plan(game, line.strip());
						}
					}
				} catch (IOException broken) {
					throw new UncheckedIOException(broken);
				}
				Steps.add(() -> file.toFile().delete());
			}
			Steps.pause(PAUSE);
			if (goesOn) {
				listen(game);
			} else {
				Show.planEnd(game);
			}
		});
	}

	/** @return whether anything comes after it */
	private static boolean plan(Minecraft game, String line) {
		var words = line.split(" ", 2);
		var rest = words.length > 1 ? words[1] : "";
		var parts = rest.split(" ");
		switch (words[0]) {
			case "place" -> place(game, parts);
			case "reload" -> anew(Shading::reload);
			case "select" -> anew(() -> Shading.select(rest.equals("none") ? "" : rest));
			case "option" -> anew(() -> {
				change(parts[0], parts[1]);
				Shading.apply();
			});
			case "watch" -> anew(() -> Shading.watch(rest.isEmpty() ? Set.of() : Set.of(parts)));
			case "slide" -> slide(parts[0], parts[1]);
			case "setting" -> Show.step(PAUSE, () -> {
				Switches.set(parts[0], FarLooks.valueOf(parts[1]));
				BlockLooks.update();
				if (REOPENED.contains(parts[0])) {
					Horizon.restart();
				}
				if (parts[0].equals("renderer")) {
					game.levelRenderer.allChanged();
				}
			});
			case "preset" -> Show.step(PAUSE, () -> PresetOptions.apply(Preset.valueOf(rest), Settings.get()));
			case "scale" -> Show.step(PAUSE, () -> {
				game.options.guiScale().set(Integer.parseInt(rest));
				game.resizeDisplay();
			});
			case "key" -> Show.step(PAUSE, () -> press(game, Integer.parseInt(parts[0])));
			case "command" -> Show.step(PAUSE, () -> Duel.command(rest));
			case "renew" -> Show.step(1, () -> {
				var window = game.getWindow();
				game.getMainRenderTarget().resize(window.getWidth(), window.getHeight(), false);
				game.gameRenderer.resize(window.getWidth(), window.getHeight());
			});
			case "size" ->
				Show.step(1, () -> game.getWindow().setWindowed(Integer.parseInt(parts[0]), Integer.parseInt(parts[1])));
			case "cape" -> Show.step(PAUSE, () -> wearsCape = rest.equals("on"));
			case "gui" -> Show.step(PAUSE, () -> game.options.hideGui = !rest.equals("on"));
			case "wait" -> Show.step(Double.parseDouble(rest), () -> {});
			case "shot" -> Show.step(0, () -> Output.screenshot(rest));
			case "time" -> Prices.time(rest);
			case "terrarium" -> Terrarium.build();
			case "look" -> Show.step(0.5, () -> Terrarium.look(rest));
			case "garden" -> Show.step(PAUSE, () -> Garden.command(rest));
			case "living" -> Show.step(0, () -> System.out.println("STUDIO living " + Effects.describe()));
			case "settings" -> openSettings(game, Integer.parseInt(parts[0]));
			case "click" ->
				Show.step(PAUSE, () -> Show.click(Double.parseDouble(parts[0]) * Show.unit(), Double.parseDouble(parts[1]) * Show.unit()));
			case "hover" -> Show.step(PAUSE, () -> Show.hover(Double.parseDouble(parts[0]), Double.parseDouble(parts[1])));
			case "wheel" -> Show.step(PAUSE, () -> game.screen.mouseScrolled(1, 1, 0, Double.parseDouble(parts[0])));
			case "close" -> Show.step(PAUSE, () -> {
				// Tells the server that the chest is shut again
				game.player.closeContainer();
				game.setScreen(null);
			});
			case "spin" -> Show.step(0, () -> Motion.spin(Double.parseDouble(parts[0])));
			case "hold" -> {
				var key = key(game.options, parts[0]);
				Show.step(Double.parseDouble(parts[1]), () -> key.setDown(true));
				Show.step(0, () -> key.setDown(false));
			}
			case "push" -> {
				var key = key(game.options, parts[0]);
				Show.step(0, () -> key.setDown(parts[1].equals("on")));
			}
			case "crack" -> Show.step(0, () -> {
				var pos = new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
				game.level.destroyBlockProgress(pos.hashCode(), pos, Integer.parseInt(parts[3]));
			});
			case "film" -> {
				var film = rest.split(" ", 4);
				if (film.length > 3) {
					Show.step(0, () -> Duel.command(film[3]));
				}
				for (int i = 0; i < Integer.parseInt(parts[1]); i++) {
					var name = "%s-%02d".formatted(parts[0], i);
					Show.step(Double.parseDouble(parts[2]), () -> Output.screenshot(name));
				}
			}
			case "camera" -> Show.step(0, () -> {
				var camera = game.gameRenderer.getMainCamera();
				var turned = camera.rotation().getEulerAnglesYXZ(new Vector3f());
				System.out.println(String.format(Locale.ROOT,
						"STUDIO camera %.3f lower, pitch %.3f, roll %.3f degrees, eyes at %s, hits %s",
						game.player.getEyePosition(camera.getPartialTickTime()).y - camera.getPosition().y, -Math.toDegrees(turned.x),
						-Math.toDegrees(turned.z), game.player.getEyePosition(), game.hitResult.getLocation()));
			});
			case "report" -> Show.step(0, () -> Output.report(game.fillReport(new CrashReport("", new Throwable())).getSystemReport()));
			case "quit" -> {
				return false;
			}
			default -> System.out.println("STUDIO does not know " + line);
		}
		return true;
	}

	/** @param page counted from 0, and from 100 for the advanced ones */
	private static void openSettings(Minecraft game, int page) {
		Show.step(1, () -> game.setScreen(new VideoSettingsScreen(new PauseScreen(true), game, game.options)));
		if (page >= 100) {
			Show.step(PAUSE, Show::clickLevel);
		}
		Show.step(1, () -> Show.clickPage(page % 100));
	}

	private static KeyMapping key(Options options, String name) {
		return switch (name) {
			case "forward" -> options.keyUp;
			case "back" -> options.keyDown;
			case "left" -> options.keyLeft;
			case "right" -> options.keyRight;
			case "jump" -> options.keyJump;
			case "sneak" -> options.keyShift;
			case "use" -> options.keyUse;
			case "sprint" -> options.keySprint;
			default -> Arrays.stream(options.keyMappings).filter(key -> key.getName().equals("key.damascium." + name)).findAny()
					.orElseThrow(() -> new IllegalArgumentException(name));
		};
	}

	/** @param key its number for GLFW */
	private static void press(Minecraft game, int key) {
		long window = game.getWindow().getWindow();
		game.keyboardHandler.keyPress(window, key, 0, GLFW.GLFW_PRESS, 0);
		game.keyboardHandler.keyPress(window, key, 0, GLFW.GLFW_RELEASE, 0);
	}

	private static void place(Minecraft game, String[] at) {
		var there = "execute positioned " + at[0] + " 0 " + at[1];
		Show.step(1.5, () -> Duel.command(there + " run tp @a ~ 250 ~"));
		Show.step(1.5, () -> Duel.command(there + " positioned over motion_blocking run tp @a ~ ~" + at[2] + " ~ " + at[3] + " " + at[4]));
		Show.await(
				() -> game.levelRenderer.hasRenderedAllSections() && !game.levelRenderer.getSectionStatistics().contains("more to come"));
		Show.step(1, () -> {});
	}

	private static void anew(Runnable change) {
		Show.step(0.3, change);
		Show.await(() -> !Shading.isWorking());
		Show.step(1, () -> {
			var problem = Shading.problem();
			System.out.println(String.format(Locale.ROOT, "STUDIO pack %s%s", Shading.selected(), problem == null ? "" : ": " + problem));
		});
	}

	/** Like somebody who moves a slider. Tells how long the picture took to follow. */
	private static void slide(String name, String value) {
		long[] start = {0};
		Show.step(0, () -> {
			start[0] = System.nanoTime();
			change(name, value);
		});
		Show.await(() -> !Shading.isBehind());
		Show.step(0, () -> System.out.println(
				String.format(Locale.ROOT, "STUDIO %s is %s after %.0f ms", name, value, (System.nanoTime() - start[0]) / 1e6)));
	}

	private static void change(String name, String value) {
		try {
			Shading.change(Shading.selected(), Map.of(name, value));
		} catch (IOException broken) {
			throw new UncheckedIOException(broken);
		}
	}
}
