package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.platform.InputConstants;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.shading.ColorProof;
import de.raindancer118.damascium.shading.Shading;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** What {@link Switches} is for the settings and keys that need a shader pack: the same with PACK=. */
final class PackSwitches {
	private static String pack;

	private PackSwitches() {}

	private static void press(int key) {
		KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(key));
	}

	private static void say(String what) {
		var screen = Minecraft.getInstance().screen;
		System.out.println("SWITCH " + what + ": pack '" + Shading.selected() + "', draws " + Shading.isOn() + ", problem "
				+ Shading.problem() + ", screen "
				+ (screen == null ? "none" : screen.getClass().getSimpleName()));
	}

	static void plan(Minecraft game) {
		Show.step(0, () -> pack = Shading.selected());
		Show.step(1, () -> Duel.command("tick freeze"));
		Show.step(0.2, ColorProof::compare);
		for (int chunks : new int[] {32, 4, 1, 0, 32}) {
			Show.step(2, () -> Settings.get().shadowDistance = chunks);
			Show.step(0.2, () -> Output.screenshot("shadow-" + chunks));
		}
		for (int space = 1; space <= 4; space++) {
			int next = space;
			Show.step(1, () -> Settings.get().colorSpace = next);
			Show.step(0.2, () -> Output.screenshot("colors-" + next));
		}
		Show.step(1, () -> Settings.get().colorSpace = 0);
		Show.step(2, () -> press(InputConstants.KEY_K));
		Show.step(0, () -> say("K"));
		Show.step(6, () -> press(InputConstants.KEY_K));
		Show.step(0, () -> say("K again"));
		Show.step(6, () -> press(InputConstants.KEY_R));
		Show.step(0, () -> say("R"));
		Show.step(1.5, () -> press(InputConstants.KEY_O));
		Show.step(0.2, () -> say("O"));
		Show.openPack(Shading.packs().size());
		Show.step(1, () -> game.screen.onFilesDrop(List.of(settings())));
		Show.step(0.2, () -> {
			System.out.println("SWITCH settings from a file: " + read(Shading.folder().resolve(pack + ".txt")));
			Output.screenshot("pack-from-file");
		});
		Show.step(1, () -> game.screen.onFilesDrop(List.of(copy())));
		Show.step(0.2, () -> {
			System.out.println("SWITCH dropped pack: " + Shading.packs());
			Output.screenshot("pack-dropped");
		});
		Show.step(4, () -> game.setScreen(null));
		Show.step(0, () -> {
			say("in the end");
			Duel.command("tick unfreeze");
		});
	}

	/** Two that Complementary knows and one that nobody does. */
	private static Path settings() {
		return write(Path.of("dropped.txt"), "WATER_STYLE_DEFINE=1\nBLOCKLIGHT_FLICKERING=2\nNOBODY_KNOWS_THIS=1\n");
	}

	private static Path copy() {
		try {
			return Files.copy(Shading.folder().resolve(pack), Files.createDirectories(Path.of("dropped")).resolve(pack));
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}

	private static Path write(Path file, String text) {
		try {
			return Files.writeString(file, text);
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}

	private static String read(Path file) {
		try {
			return Files.exists(file) ? Files.readString(file).replace('\n', ' ') : "none";
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}
}
