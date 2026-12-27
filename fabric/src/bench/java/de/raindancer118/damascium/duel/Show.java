package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.duel.mixin.MouseAccessor;
import de.raindancer118.damascium.shading.Shading;
import de.raindancer118.damascium.ui.ShaderPacks;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Walks through all screens and takes a picture of each: tools/duel.sh ui damascium -Dduel.show=true
 * {@code -Dduel.looks=en_us:3,de_de:2,de_de:4} shows the settings in these languages and GUI scales, an empty one leaves them out.
 * {@code -Dduel.preview=true} looks through the window next to the settings instead, see {@link Previews}. {@code -Dduel.parade=true} shows
 * mobs with the models of a resource pack, see {@link Parade}. {@code -Dduel.prices=true} measures what each value of the settings costs,
 * see {@link Prices}. {@code -Dduel.tour=the_nether,the_end} visits these dimensions, {@code -Dduel.switches=true} tries out
 * {@link Switches} instead of the screens, with a pack {@link PackSwitches}, and {@code -Dduel.land=true} those of far terrain, see
 * {@link FarLooks}. {@code -Dduel.studio=} waits for wishes, see {@link Studio}.
 */
final class Show {
	/** Minecraft's own classes have no readable names in the finished game. */
	private static final Map<Class<?>, String> NAMES = Map.of(LevelLoadingScreen.class, "LevelLoadingScreen", ReceivingLevelScreen.class,
			"ReceivingLevelScreen", GenericMessageScreen.class, "GenericMessageScreen", ProgressScreen.class, "ProgressScreen",
			TitleScreen.class, "TitleScreen");
	private static final Set<String> LOADING = Set.of("overlay", "LevelLoadingScreen", "ReceivingLevelScreen", "GenericMessageScreen",
			"ProgressScreen");
	/** Of the everyday ones, and of the advanced ones as well. */
	static final int PAGES = 8;
	private static final int SHADERS = 3;
	private static final int ADVANCED_SHADERS = 4;
	private static final String LOOKS = System.getProperty("duel.looks", "en_us:3,de_de:2,de_de:4");
	private static final long START = System.nanoTime();
	/** Pictures that somebody else's first screen may stay. */
	private static final int WELCOME = 200;
	private static int welcomed;
	private static boolean planned;
	private static long nextPicture;
	private static int pictures;
	private static String lastScreen = "";

	private Show() {}

	static void afterFrame() {
		var game = Minecraft.getInstance();
		long now = System.nanoTime();
		Prices.frame(now);
		var screen = game.getOverlay() != null ? "overlay"
				: game.screen == null ? "none" : NAMES.getOrDefault(game.screen.getClass(), game.screen.getClass().getSimpleName());
		if (!screen.equals(lastScreen)) {
			System.out.println("SHOW %.2f s %s".formatted((now - START) / 1e9, screen));
			lastScreen = screen;
		}
		if (LOADING.contains(screen)) {
			if (now >= nextPicture) {
				Output.screenshot("way-%02d-%s".formatted(pictures++, screen));
				nextPicture = now + 250_000_000;
			}
			return;
		}
		if (!planned && screen.equals("TitleScreen")) {
			planned = true;
			plan(game);
		} else if (game.level == null && game.screen != null && !NAMES.containsKey(game.screen.getClass()) && ++welcomed % WELCOME == 0) {
			// Another mod that greets its players first, and may not know where to go from there
			if (welcomed / WELCOME % 2 == 1) {
				game.screen.onClose();
			} else {
				game.setScreen(new TitleScreen());
			}
		}
		Motion.spin();
		Steps.afterFrame(now);
	}

	/** @param seconds until the next step */
	static void step(double seconds, Runnable action) {
		Steps.add(() -> {
			action.run();
			Steps.pause(seconds);
		});
	}

	static void await(BooleanSupplier there) {
		Steps.add(() -> {
			if (!there.getAsBoolean()) {
				Steps.waitUntil(now -> there.getAsBoolean());
			}
		});
	}

	static void click(double x, double y) {
		var game = Minecraft.getInstance();
		double scale = game.getWindow().getGuiScale();
		game.screen.mouseClicked(x / scale, y / scale, 0);
		game.screen.mouseReleased(x / scale, y / scale, 0);
	}

	static double unit() {
		var window = Minecraft.getInstance().getWindow();
		return Math.min(Math.max(1, window.getGuiScale() / 3), Math.min(window.getWidth() / 960.0, window.getHeight() / 540.0));
	}

	/** Pages stand below each other on the left, 40 units apart. */
	static void clickPage(int index) {
		click(100 * unit(), (128 + 18 + 40 * index) * unit());
	}

	/** From the everyday pages to the advanced ones, or back. */
	static void clickLevel() {
		click(100 * unit(), Minecraft.getInstance().getWindow().getHeight() - 32 * unit());
	}

	private static void clickRow(int index) {
		clickRow(400, index, 0);
	}

	/**
	 * @param x in units
	 * @param gaps how many are above this row
	 */
	static void clickRow(int x, int index, int gaps) {
		click(x * unit(), rowY(index, gaps));
	}

	/** Rows are 44 units high, a gap between two groups of them 28. */
	private static double rowY(int index, int gaps) {
		return (76 + 22 + 44 * index + 28 * gaps) * unit();
	}

	/** Rests the mouse on a row, as if the player wanted to know more about it. */
	private static void hoverRow(int index) {
		hover(400, rowY(index, 0) / unit());
	}

	/** In units, like {@link #clickRow}. */
	static void hover(double x, double y) {
		var game = Minecraft.getInstance();
		var mouse = (MouseAccessor) game.mouseHandler;
		mouse.duel$x(x * unit());
		mouse.duel$y(y * unit());
		game.setLastInputType(InputType.MOUSE);
	}

	private static void plan(Minecraft game) {
		if (SomePacks.ARE_WANTED) {
			ShaderPacks.connect(new SomePacks());
		}
		planTitle(game);
		planWorld(game);
		if (Studio.FOLDER != null) {
			Studio.plan(game);
			return;
		}
		if (Boolean.getBoolean("duel.preview")) {
			Previews.plan(game, true);
		} else if (System.getProperty("duel.prices") != null) {
			Prices.plan(game);
		} else if (System.getProperty("duel.land") != null) {
			FarLooks.plan(game);
		} else if (Boolean.getBoolean("duel.parade")) {
			Parade.plan(game);
		} else if (Boolean.getBoolean("duel.switches")) {
			if (Shading.selected().isEmpty()) {
				Switches.plan(game);
			} else {
				PackSwitches.plan(game);
			}
		} else if (!LOOKS.isEmpty()) {
			planSettings(game);
		} else if (!Shading.selected().isEmpty()) {
			planPacks(game);
		}
		planEnd(game);
	}

	private static void planTitle(Minecraft game) {
		step(1.5, () -> {});
		step(0.2, () -> Output.screenshot("title-new"));
		if (Boolean.getBoolean("duel.preview")) {
			Previews.plan(game, false);
		}
		step(0.5, () -> game.setScreen(new VideoSettingsScreen(game.screen, game, game.options)));
		step(0.2, () -> Output.screenshot("settings-title"));
	}

	private static void planWorld(Minecraft game) {
		step(0.5, () -> {
			if (Joined.IS_WANTED) {
				Joined.open(game);
			} else {
				game.createWorldOpenFlows().openWorld("duel", () -> System.out.println("SHOW open cancelled"));
			}
		});
		await(() -> game.level != null && game.player != null && game.screen == null);
		step(4, () -> Duel.command("execute positioned 1300 0 1000 run tp @a ~ 250 ~"));
		step(14, () -> Duel.command("execute positioned 1300 0 1000 positioned over motion_blocking run tp @a ~ ~25 ~ 135 8"));
		step(0.2, () -> Output.screenshot("world"));
		for (var dimension : System.getProperty("duel.tour", "").split(",")) {
			if (!dimension.isEmpty()) {
				step(8, () -> Duel.command("execute in minecraft:" + dimension + " run tp @a 20 80 20 45 20"));
				step(0.2, () -> Output.screenshot("world-" + dimension));
			}
		}
	}

	private static void planPacks(Minecraft game) {
		step(0, () -> {
			try {
				Files.copy(Shading.folder().resolve("pack.zip"), Shading.folder().resolve("Another pack.zip"));
			} catch (IOException broken) {
				throw new UncheckedIOException(broken);
			}
		});
		step(1, () -> game.setScreen(new VideoSettingsScreen(new PauseScreen(true), game, game.options)));
		step(1.5, () -> clickPage(SHADERS));
		step(0.2, () -> Output.screenshot("settings-packs"));
		planPrepared(game);
		planPack(game, Shading.packs().size());
		planSmall(game);
	}

	static void planEnd(Minecraft game) {
		step(1, () -> {
			game.level.disconnect();
			game.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")));
			game.setScreen(new TitleScreen());
		});
		step(0.2, () -> Output.screenshot("title-last-place"));
		step(0, () -> {
			End.tell();
			game.stop();
		});
	}

	private static void planSettings(Minecraft game) {
		step(1, () -> game.setScreen(new PauseScreen(true)));
		step(3, () -> game.setScreen(new VideoSettingsScreen(game.screen, game, game.options)));
		for (var look : LOOKS.split(",")) {
			var language = look.split(":")[0];
			int scale = Integer.parseInt(look.split(":")[1]);
			step(1, () -> {
				game.getLanguageManager().setSelected(language);
				game.getLanguageManager().onResourceManagerReload(game.getResourceManager());
				game.options.guiScale().set(scale);
				game.resizeDisplay();
				game.setScreen(new VideoSettingsScreen(new PauseScreen(true), game, game.options));
			});
			for (int page = 0; page < PAGES; page++) {
				planPage(game, look.replace(':', '-') + "-" + page, page);
			}
			step(0.5, () -> clickLevel());
			for (int page = 0; page < PAGES; page++) {
				planPage(game, look.replace(':', '-') + "-more-" + page, page);
			}
		}
		if (SomePacks.ARE_WANTED) {
			step(0.2, () -> clickPage(SHADERS));
			step(1.5, () -> clickRow(3));
			step(0.2, () -> Output.screenshot("settings-pack-problem"));
			step(1.5, () -> clickRow(2));
			planPack(game, 3);
		}
		step(3, () -> clickPage(0));
		// Moves the first slider
		step(0.12, () -> {
			game.screen.keyPressed(GLFW.GLFW_KEY_TAB, 0, 0);
			for (int i = 0; i < 4; i++) {
				game.screen.keyPressed(GLFW.GLFW_KEY_LEFT, 0, 0);
			}
		});
		step(8, () -> Output.screenshot("settings-changed-hot"));
		step(0.2, () -> Output.screenshot("settings-changed-cold"));
		step(1, () -> "cloud".chars().forEach(c -> game.screen.charTyped((char) c, 0)));
		step(0.2, () -> Output.screenshot("settings-search"));
	}

	private static void planPage(Minecraft game, String name, int page) {
		// The first look at a page waits for the measured frame time
		step(page == 0 ? 3 : 0.7, () -> clickPage(page));
		step(0.2, () -> Output.screenshot("settings-" + name));
		for (int row : new int[] {0, 3, 8}) {
			step(0.7, () -> hoverRow(row));
			step(0, () -> Output.screenshot("tip-" + name + "-" + row));
		}
		step(0.2, () -> game.screen.mouseScrolled(0, 0, 0, -12));
		step(0.2, () -> Output.screenshot("settings-" + name + "-below"));
	}

	/** Marks another pack as one to prepare, and shows what stands in front of the world while the chosen one is loaded again. */
	private static void planPrepared(Minecraft game) {
		step(0.5, () -> clickLevel());
		step(0.5, () -> clickPage(ADVANCED_SHADERS));
		step(1.5, () -> clickRow(1));
		step(0.2, () -> Output.screenshot("settings-prepared"));
		step(1, () -> clickRow(0));
		step(0.2, () -> Output.screenshot("settings-prepared-on"));
		step(1, () -> game.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0));
		step(0.2, () -> Output.screenshot("settings-prepared-back"));
		step(0.5, () -> clickLevel());
		step(0.5, () -> clickPage(SHADERS));
		step(0.3, () -> Shading.reload());
		step(0.2, () -> Output.screenshot("swap-loading"));
		step(1, () -> Output.screenshot("swap-loaded"));
	}

	/** On the page with the packs. */
	static void openPack(int packs) {
		// Below the packs, no pack and a gap
		step(1.5, () -> clickRow(400, packs + 1, 1));
	}

	/** Opens the settings of the chosen pack and one screen in there. */
	private static void planPack(Minecraft game, int packs) {
		openPack(packs);
		step(0.2, () -> Output.screenshot("settings-pack-main"));
		for (int row : new int[] {0, 5}) {
			step(0.7, () -> hoverRow(row));
			step(0, () -> Output.screenshot("tip-pack-" + row));
		}
		step(1, () -> game.screen.mouseScrolled(0, 0, 0, -20));
		step(0.2, () -> Output.screenshot("settings-pack-main-end"));
		step(1, () -> game.screen.mouseScrolled(0, 0, 0, 20));
		// The first one below a gap in Complementary
		step(1.5, () -> clickRow(400, 4, 1));
		step(0.2, () -> Output.screenshot("settings-pack-inside"));
		step(1, () -> game.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0));
		step(0.2, () -> Output.screenshot("settings-pack-back"));
	}

	/** Hand, glowing outline, panorama and a change of the pack while it draws with fewer pixels. */
	private static void planSmall(Minecraft game) {
		var pack = Shading.selected();
		step(3, () -> {
			game.setScreen(null);
			Duel.command("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
			Duel.command("execute as @a at @s anchored eyes run summon minecraft:pig ^ ^ ^6 {NoAI:1b,NoGravity:1b,Glowing:1b}");
		});
		step(0.2, () -> Output.screenshot("small-100"));
		step(2, () -> Settings.get().shaderResolution = 65);
		step(0.2, () -> Output.screenshot("small-65"));
		step(1, () -> game.grabPanoramixScreenshot(Output.FOLDER.toFile(), 512, 512));
		step(0.2, () -> Output.screenshot("small-65-after-panorama"));
		step(4, () -> Shading.select(""));
		step(0.2, () -> Output.screenshot("small-65-without-pack"));
		step(6, () -> Shading.select(pack));
		step(0.2, () -> Output.screenshot("small-65-again"));
		step(0, () -> Settings.get().shaderResolution = 100);
	}
}
