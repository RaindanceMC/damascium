package de.raindancer118.damascium.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.raindancer118.damascium.Bare;
import de.raindancer118.damascium.engine.Engine;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.datafix.DataFixers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Minecraft's own option for the render distance goes up to 128, but nothing is drawn or asked for that nobody can draw. */
@SuppressWarnings("removal")
class FarOptionsTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void goesFartherThanMinecraft(@TempDir Path folder) throws Exception {
		Files.writeString(folder.resolve("options.txt"),
				"version:" + SharedConstants.getCurrentVersion().dataVersion().version() + "\nrenderDistance:128\n");
		var game = Bare.make(Minecraft.class);
		Bare.put(game, Minecraft.class, "fixerUpper", DataFixers.getDataFixer());
		var instance = Minecraft.class.getDeclaredField("instance");
		Bare.UNSAFE.putObject(Bare.UNSAFE.staticFieldBase(instance), Bare.UNSAFE.staticFieldOffset(instance), game);
		var options = new Options(game, folder.toFile());
		assertEquals(128, options.renderDistance().get());
		// There is no graphics card here, so nobody but Minecraft could draw
		assertEquals(32, Engine.farthest());
		assertEquals(32, options.getEffectiveRenderDistance());
		assertEquals(32, Engine.farthestInWorld());
		options.setServerRenderDistance(10);
		assertEquals(10, options.getEffectiveRenderDistance());
	}
}
