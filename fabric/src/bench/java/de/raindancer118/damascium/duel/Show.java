package de.raindancer118.damascium.duel;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.shaders.Feature;
import de.raindancer118.damascium.shaders.ShaderPack;
import de.raindancer118.damascium.shaders.StandardMacros;
import de.raindancer118.damascium.shading.Shading;
import de.raindancer118.damascium.ui.ShaderPacks;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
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
 * {@code -Dduel.tour=the_nether,the_end} visits these dimensions, {@code -Dduel.switches=true} tries out {@link Switches} instead of the screens,
 * with a pack {@link PackSwitches}.
 */
final class Show {
	private static final Path OUT = Path.of(System.getProperty("duel.out", "duel-out"));
	private static final Deque<Runnable> STEPS = new ArrayDeque<>();
	/** Minecraft's own classes have no readable names in the finished game. */
	private static final Map<Class<?>, String> NAMES = Map.of(LevelLoadingScreen.class, "LevelLoadingScreen", ReceivingLevelScreen.class, "ReceivingLevelScreen",
		GenericMessageScreen.class, "GenericMessageScreen", ProgressScreen.class, "ProgressScreen", TitleScreen.class, "TitleScreen");
	/** Shows the settings of this shader pack, too, without drawing with it: {@code -Dduel.packs=/path/to/Pack.zip} */
	private static final String PACK = System.getProperty("duel.packs", "");
	private static final boolean PACKS = !PACK.isEmpty();
	private static final int PAGES = 8;
	private static final int SHADERS = 5;
	private static final String LOOKS = System.getProperty("duel.looks", "en_us:3,de_de:2,de_de:4");
	private static final long START = System.nanoTime();
	private static boolean planned;
	private static long next;
	private static int pictures;
	private static String lastScreen = "";

	private Show() {
	}

	static void afterFrame() {
		var game = Minecraft.getInstance();
		long now = System.nanoTime();
		var screen = game.getOverlay() != null ? "overlay" : game.screen == null ? "none" : NAMES.getOrDefault(game.screen.getClass(), game.screen.getClass().getSimpleName());
		if (!screen.equals(lastScreen)) {
			System.out.printf("SHOW %.2f s %s%n", (now - START) / 1e9, screen);
			lastScreen = screen;
		}
		if (now < next) {
			return;
		}
		if (game.getOverlay() != null || screen.equals("LevelLoadingScreen") || screen.equals("ReceivingLevelScreen") || screen.equals("GenericMessageScreen")
			|| screen.equals("ProgressScreen")) {
			shoot("way-%02d-%s".formatted(pictures++, screen));
			wait(0.25);
			return;
		}
		if (!planned && screen.equals("TitleScreen")) {
			planned = true;
			plan(game);
		}
		if (planned && !STEPS.isEmpty()) {
			STEPS.poll().run();
		}
	}

	private static void wait(double seconds) {
		next = System.nanoTime() + (long) (seconds * 1e9);
	}

	static void step(double seconds, Runnable action) {
		STEPS.add(() -> {
			action.run();
			wait(seconds);
		});
	}

	private static void awaitWorld(Minecraft game) {
		if (game.level == null || game.player == null || game.screen != null) {
			STEPS.addFirst(() -> awaitWorld(game));
		}
	}

	private static void click(double x, double y) {
		var game = Minecraft.getInstance();
		double scale = game.getWindow().getGuiScale();
		game.screen.mouseClicked(x / scale, y / scale, 0);
		game.screen.mouseReleased(x / scale, y / scale, 0);
	}

	private static double unit() {
		var window = Minecraft.getInstance().getWindow();
		return Math.min(Math.max(1, window.getGuiScale() / 3), Math.min(window.getWidth() / 960.0, window.getHeight() / 540.0));
	}

	/** Pages stand below each other on the left, 40 units apart. */
	private static void clickPage(int index) {
		click(100 * unit(), (128 + 18 + 40 * index) * unit());
	}

	/** Rows are 44 units high. */
	private static void clickRow(int index) {
		click(400 * unit(), (76 + 22 + 44 * index) * unit());
	}

	/** Has something to choose from without drawing with it. */
	private static final class SomePacks implements ShaderPacks {
		private final Map<String, String> saved = new HashMap<>();
		private String selected = "";

		@Override
		public List<String> packs() {
			return List.of("A shader pack with a name that goes on and on until it does not fit any more, not even on the whole page.zip", Path.of(PACK).getFileName().toString(), "Unpacked pack");
		}

		@Override
		public String selected() {
			return selected;
		}

		@Override
		public String last() {
			return "";
		}

		@Override
		public void select(String name) {
			selected = name;
		}

		@Override
		public ShaderPack open(String name) throws IOException {
			return ShaderPack.open(Path.of(PACK), saved, StandardMacros.of("1.21.1", "1.8.8", "LINUX", "4.6", "4.60", "NVIDIA", "", List.of()), EnumSet.allOf(Feature.class));
		}

		@Override
		public void change(String name, Map<String, String> values) {
			saved.putAll(values);
		}

		@Override
		public void reload() {
		}

		@Override
		public String problem() {
			return selected.startsWith("Unpacked") ? "composite3.fsh line 118: 'shadowtex2' was not declared" : null;
		}
	}

	private static void plan(Minecraft game) {
		if (PACKS) {
			ShaderPacks.connect(new SomePacks());
		}
		step(1.5, () -> { });
		step(0.2, () -> shoot("title-new"));
		step(0.5, () -> game.setScreen(new VideoSettingsScreen(game.screen, game, game.options)));
		step(0.2, () -> shoot("settings-title"));
		step(0.5, () -> game.createWorldOpenFlows().openWorld("duel", () -> System.out.println("SHOW open cancelled")));
		STEPS.add(() -> awaitWorld(game));
		step(4, () -> Duel.command("execute positioned 1300 0 1000 run tp @a ~ 250 ~"));
		step(14, () -> Duel.command("execute positioned 1300 0 1000 positioned over motion_blocking run tp @a ~ ~25 ~ 135 8"));
		step(0.2, () -> shoot("world"));
		for (var dimension : System.getProperty("duel.tour", "").split(",")) {
			if (!dimension.isEmpty()) {
				step(8, () -> Duel.command("execute in minecraft:" + dimension + " run tp @a 20 80 20 45 20"));
				step(0.2, () -> shoot("world-" + dimension));
			}
		}
		if (Boolean.getBoolean("duel.switches")) {
			if (Shading.selected().isEmpty()) {
				Switches.plan(game);
			} else {
				PackSwitches.plan(game);
			}
		} else if (!LOOKS.isEmpty()) {
			planSettings(game);
		} else if (!Shading.selected().isEmpty()) {
			step(1, () -> game.setScreen(new VideoSettingsScreen(new PauseScreen(true), game, game.options)));
			step(1.5, () -> clickPage(SHADERS));
			step(0.2, () -> shoot("settings-packs"));
			planPack(game, Shading.packs().size());
			planSmall(game);
		}
		step(1, () -> {
			game.level.disconnect();
			game.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(Component.translatable("menu.savingLevel")));
			game.setScreen(new TitleScreen());
		});
		step(0.2, () -> shoot("title-last-place"));
		step(0, () -> {
			System.out.println("DUEL done");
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
				int index = page;
				// The first look at a page waits for the measured frame time
				step(index == 0 ? 3 : 0.7, () -> clickPage(index));
				step(0.2, () -> shoot("settings-" + look.replace(':', '-') + "-" + index));
				step(0.2, () -> game.screen.mouseScrolled(0, 0, 0, -12));
				step(0.2, () -> shoot("settings-" + look.replace(':', '-') + "-" + index + "-below"));
			}
		}
		if (PACKS) {
			step(0.2, () -> clickPage(SHADERS));
			step(1.5, () -> clickRow(3));
			step(0.2, () -> shoot("settings-pack-problem"));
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
		step(8, () -> shoot("settings-changed-hot"));
		step(0.2, () -> shoot("settings-changed-cold"));
		step(1, () -> "cloud".chars().forEach(c -> game.screen.charTyped((char) c, 0)));
		step(0.2, () -> shoot("settings-search"));
	}

	/** On the page with the packs */
	static void openPack(int packs) {
		// Below the packs, no pack and a gap
		step(1.5, () -> click(400 * unit(), (76 + 22 + 44 * (packs + 1) + 28) * unit()));
	}

	/** Opens the settings of the chosen pack and one screen in there. */
	private static void planPack(Minecraft game, int packs) {
		openPack(packs);
		step(0.2, () -> shoot("settings-pack-main"));
		step(1, () -> game.screen.mouseScrolled(0, 0, 0, -20));
		step(0.2, () -> shoot("settings-pack-main-end"));
		step(1, () -> game.screen.mouseScrolled(0, 0, 0, 20));
		// The first one below a gap in Complementary
		step(1.5, () -> click(400 * unit(), (76 + 22 + 44 * 4 + 28) * unit()));
		step(0.2, () -> shoot("settings-pack-inside"));
		step(1, () -> game.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0));
		step(0.2, () -> shoot("settings-pack-back"));
	}

	/** Hand, glowing outline, panorama and a change of the pack while it draws with fewer pixels */
	private static void planSmall(Minecraft game) {
		var pack = Shading.selected();
		step(3, () -> {
			game.setScreen(null);
			Duel.command("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
			Duel.command("execute as @a at @s anchored eyes run summon minecraft:pig ^ ^ ^6 {NoAI:1b,NoGravity:1b,Glowing:1b}");
		});
		step(0.2, () -> shoot("small-100"));
		step(2, () -> Settings.get().shaderResolution = 65);
		step(0.2, () -> shoot("small-65"));
		step(1, () -> game.grabPanoramixScreenshot(OUT.toFile(), 512, 512));
		step(0.2, () -> shoot("small-65-after-panorama"));
		step(4, () -> Shading.select(""));
		step(0.2, () -> shoot("small-65-without-pack"));
		step(6, () -> Shading.select(pack));
		step(0.2, () -> shoot("small-65-again"));
		step(0, () -> Settings.get().shaderResolution = 100);
	}

	static void shoot(String name) {
		try (var image = Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
			Files.createDirectories(OUT);
			image.writeToFile(OUT.resolve(name + ".png"));
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}
}
