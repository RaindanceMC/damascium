package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.effects.Effects;
import de.raindancer118.damascium.shading.Shading;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * Stays open and does what a file asks for, to work on a shader pack without starting the game each time: tools/duel.sh studio damascium
 * -Dduel.show=true -Dduel.studio=/some/folder. The packs in there are links in its game folder, see tools/studio.sh.
 *
 * <p>The folder gets a file "do" with one step per line, which is gone once they are done:
 *
 * <pre>
 * place 0 0 25 -45 10       above that column, looking there
 * reload                    reads the pack again
 * select name               another pack, or none
 * option NAME VALUE         one of the pack
 * setting name value        one of ours
 * command time set noon
 * gui on                    with the hand, or off
 * cape on                   for all players, or off
 * key 296                   pressed once, by the number GLFW has for it
 * renew                     the pictures everything is drawn into
 * wait 2
 * shot name
 * time name                 how long pictures take
 * terrarium                 a small world for the living world in the air, see {@link Terrarium}
 * look ~1 ~5 ~3 90 10       a place in there
 * garden setblock ~ ~ ~ x   a command from the middle of it
 * living                    how much of the living world is there
 * quit
 * </pre>
 */
public final class Studio {
	static final String FOLDER = System.getProperty("duel.studio");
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
			case "setting" -> Show.step(PAUSE, () -> Switches.set(parts[0], FarLooks.valueOf(parts[1])));
			case "key" -> Show.step(PAUSE, () -> press(game, Integer.parseInt(parts[0])));
			case "command" -> Show.step(PAUSE, () -> Duel.command(rest));
			case "renew" -> Show.step(1, () -> {
				var window = game.getWindow();
				game.getMainRenderTarget().resize(window.getWidth(), window.getHeight(), false);
				game.gameRenderer.resize(window.getWidth(), window.getHeight());
			});
			case "cape" -> Show.step(PAUSE, () -> wearsCape = rest.equals("on"));
			case "gui" -> Show.step(PAUSE, () -> game.options.hideGui = !rest.equals("on"));
			case "wait" -> Show.step(Double.parseDouble(rest), () -> {});
			case "shot" -> Show.step(0, () -> Output.screenshot(rest));
			case "time" -> Prices.time(rest);
			case "terrarium" -> Terrarium.build();
			case "look" -> Show.step(0.5, () -> Terrarium.look(rest));
			case "garden" -> Show.step(PAUSE, () -> Garden.command(rest));
			case "living" -> Show.step(0, () -> System.out.println("STUDIO living " + Effects.describe()));
			case "quit" -> {
				return false;
			}
			default -> System.out.println("STUDIO does not know " + line);
		}
		return true;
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
