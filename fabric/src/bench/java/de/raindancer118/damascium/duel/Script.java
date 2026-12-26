package de.raindancer118.damascium.duel;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;

/** Pictures of any fighter: -Dduel.script=file with lines like "command time set noon", "wait 3" and "shot name". */
final class Script {
	static final String FILE = System.getProperty("duel.script");

	private Script() {}

	static void plan(Minecraft game) {
		Steps.add(() -> {
			game.options.renderDistance().set(Integer.getInteger("duel.rd", 8));
			game.options.broadcastOptions();
		});
		try {
			for (var line : Files.readAllLines(Path.of(FILE))) {
				var words = line.strip().split(" ", 2);
				switch (words[0]) {
					case "command" -> Steps.add(() -> Duel.command(words[1]));
					case "wait" -> Steps.add(() -> Steps.pause(Double.parseDouble(words[1])));
					case "shot" -> Steps.add(() -> Output.screenshot(words[1]));
					case "" -> {
					}
					default -> throw new IllegalArgumentException(line);
				}
			}
		} catch (IOException broken) {
			throw new UncheckedIOException(broken);
		}
	}
}
