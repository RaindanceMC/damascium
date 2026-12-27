package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.Settings;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.CrashReport;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * Stays open and does what a file asks for, to look at something without starting the game each time: -Dduel.studio=/some/folder. The
 * folder gets a file "do" with one of the steps below per line, which is gone once they are done.
 */
public final class Studio {
	// world: opens the one of the duel and waits until the player is there
	// title: leaves it
	// place 0 0 25 -45 10: above that column, looking there
	// command time set noon
	// setting name value: one of ours
	// language de_de
	// scale 3: of the interface
	// gui on: with the hand, or off
	// cape on: for all players, or off
	// view back: from behind, front or eyes
	// pause
	// settings
	// close: whatever is open
	// click 700 98: in pixels
	// hover 700 98
	// wheel -3: scrolls down in whatever is open
	// key 40: pressed once, by the number SDL has for it
	// hold right 1.5: forward, back, left, right, jump, sneak or use, for so many seconds
	// wait 2
	// shot name
	// film name 12 0.05 say hello: so many pictures, so long after each other, of what a command does
	// report: what a crash report would say about us
	// quit

	/** Null when nobody uses it. */
	public static final String FOLDER = System.getProperty("duel.studio");
	private static final double PAUSE = 0.2;

	/** Whether all players have a cape. */
	public static boolean wearsCape;

	private static final Deque<Runnable> STEPS = new ArrayDeque<>();
	private static long pauseEnd;
	private static boolean isReady;
	private static boolean isEntering;

	private Studio() {}

	static void afterFrame(Minecraft game) {
		long now = System.nanoTime();
		if (now < pauseEnd || !isReady && Here.isLoading(game)) {
			return;
		}
		if (isEntering && game.player == null) {
			if (Here.screen(game) != null) {
				Duel.clickThrough(Here.screen(game));
			}
			return;
		}
		isEntering = false;
		if (!isReady) {
			isReady = true;
			System.out.println("STUDIO ready");
		}
		if (!STEPS.isEmpty()) {
			STEPS.poll().run();
			return;
		}
		var file = Path.of(FOLDER, "do");
		pause(PAUSE);
		if (Files.exists(file)) {
			try {
				Files.readAllLines(file).stream().map(String::strip).filter(line -> !line.isEmpty()).forEach(line -> plan(game, line));
			} catch (IOException broken) {
				throw new UncheckedIOException(broken);
			}
			STEPS.add(() -> file.toFile().delete());
		}
	}

	private static void plan(Minecraft game, String line) {
		var words = line.split(" ", 2);
		var rest = words.length > 1 ? words[1] : "";
		var parts = rest.split(" ");
		switch (words[0]) {
			case "world" -> step(1, () -> {
				if (game.level == null) {
					isEntering = true;
					Duel.open(game);
				}
			});
			case "title" -> step(1, () -> {
				if (game.level == null) {
					return;
				}
				game.level.disconnect(Component.literal("Studio"));
				game.disconnect(new TitleScreen(), false);
			});
			case "place" -> {
				var there = "execute positioned " + parts[0] + " 0 " + parts[1];
				step(1.5, () -> Duel.command(there + " run tp @a ~ 250 ~"));
				step(4, () -> Duel.command(
						there + " positioned over motion_blocking run tp @a ~ ~" + parts[2] + " ~ " + parts[3] + " " + parts[4]));
			}
			case "command" -> step(PAUSE, () -> Duel.command(rest));
			case "setting" -> step(PAUSE, () -> set(parts[0], parts[1]));
			case "language" -> step(4, () -> {
				game.options.languageCode = rest;
				game.getLanguageManager().setSelected(rest);
				game.reloadResourcePacks();
			});
			case "scale" -> step(PAUSE, () -> {
				game.options.guiScale().set(Integer.parseInt(rest));
				game.resizeGui();
			});
			case "gui" -> step(PAUSE, () -> Here.showHud(game, rest.equals("on")));
			case "cape" -> step(PAUSE, () -> wearsCape = rest.equals("on"));
			case "view" -> step(PAUSE, () -> game.options.setCameraType(switch (rest) {
				case "back" -> CameraType.THIRD_PERSON_BACK;
				case "front" -> CameraType.THIRD_PERSON_FRONT;
				default -> CameraType.FIRST_PERSON;
			}));
			case "pause" -> step(PAUSE, () -> Here.show(game, new PauseScreen(true)));
			case "settings" -> step(1, () -> Here.show(game, new VideoSettingsScreen(Here.screen(game), game, game.options)));
			case "close" -> step(PAUSE, () -> Here.show(game, null));
			case "click" -> step(PAUSE, () -> {
				double scale = game.getWindow().getGuiScale();
				var event = new MouseButtonEvent(Double.parseDouble(parts[0]) / scale, Double.parseDouble(parts[1]) / scale,
						new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
				Here.screen(game).mouseClicked(event, false);
				if (Here.screen(game) != null) {
					Here.screen(game).mouseReleased(event);
				}
			});
			case "hover" -> step(PAUSE, () -> move(game, Double.parseDouble(parts[0]), Double.parseDouble(parts[1])));
			case "wheel" -> step(PAUSE, () -> Here.screen(game).mouseScrolled(1, 1, 0, Double.parseDouble(rest)));
			case "key" -> step(PAUSE, () -> {
				var key = new KeyEvent(Integer.parseInt(rest), 0, 0, false);
				game.keyboardHandler.keyPress(game.getWindow().handle(), 1, key);
				game.keyboardHandler.keyPress(game.getWindow().handle(), 0, key);
			});
			case "hold" -> {
				var key = key(game.options, parts[0]);
				step(Double.parseDouble(parts[1]), () -> key.setDown(true));
				step(0, () -> key.setDown(false));
			}
			case "wait" -> step(Double.parseDouble(rest), () -> {});
			case "shot" -> step(0.1, () -> shoot(rest));
			case "crack" -> step(0, () -> {
				var pos = new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
				game.level.destroyBlockProgress(pos.hashCode(), pos, Integer.parseInt(parts[3]));
			});
			case "film" -> {
				var film = rest.split(" ", 4);
				if (film.length > 3) {
					step(0, () -> Duel.command(film[3]));
				}
				for (int i = 0; i < Integer.parseInt(film[1]); i++) {
					var name = "%s-%02d".formatted(film[0], i);
					step(Double.parseDouble(film[2]), () -> shoot(name));
				}
			}
			case "report" -> step(0, () -> game.fillReport(new CrashReport("", new Throwable())).getSystemReport().toLineSeparatedString()
					.lines().filter(row -> row.strip().startsWith("Damascium"))
					.forEach(row -> System.out.println("STUDIO " + row.strip())));
			case "quit" -> step(0, game::stop);
			default -> System.out.println("STUDIO does not know " + line);
		}
	}

	private static void step(double seconds, Runnable action) {
		STEPS.add(() -> {
			action.run();
			pause(seconds);
		});
	}

	private static void pause(double seconds) {
		pauseEnd = System.nanoTime() + (long) (seconds * 1e9);
	}

	private static void shoot(String name) {
		Duel.shoot(image -> Duel.save(image, name));
	}

	private static void set(String name, String value) {
		try {
			var field = Settings.class.getField(name);
			field.set(Settings.get(), field.getType() == boolean.class ? (Object) Boolean.valueOf(value) : Integer.valueOf(value));
		} catch (ReflectiveOperationException broken) {
			System.out.println("STUDIO cannot set " + broken);
		}
	}

	/** The real mouse stays where it is. Its place is in the first two numbers, whose names differ between versions. */
	private static void move(Minecraft game, double... to) {
		var numbers = Arrays.stream(game.mouseHandler.getClass().getDeclaredFields())
				.filter(field -> field.getType() == double.class && !Modifier.isFinal(field.getModifiers())).toList();
		try {
			for (int i = 0; i < to.length; i++) {
				numbers.get(i).setAccessible(true);
				numbers.get(i).setDouble(game.mouseHandler, to[i]);
			}
		} catch (ReflectiveOperationException broken) {
			throw new IllegalStateException(broken);
		}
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
			default -> throw new IllegalArgumentException(name);
		};
	}
}
