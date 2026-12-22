package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.batch.Batches;
import de.raindancer118.damascium.engine.Ahead;
import de.raindancer118.damascium.engine.PlainPasses;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/**
 * Compares one part of Damascium with Minecraft's own way inside of one launch, in turns. What else the computer does then
 * hits both alike. {@code -Dduel.twin=batch}
 */
public final class Twin {
	static final String WANTED = System.getProperty("duel.twin");
	static final boolean TURNING = Boolean.getBoolean("duel.turn");

	private static NativeImage before;
	private static NativeImage ours;

	private Twin() {
	}

	static void set(boolean on) {
		// Only names Damascium's classes, the others play without them
		switch (WANTED) {
			case "batch" -> Batches.on = on;
			case "pack" -> PlainPasses.pack(on);
			case "shadows" -> PlainPasses.shadows(on);
			case "depth" -> PlainPasses.depth(on);
			case "sway" -> PlainPasses.sway(on);
			case "first" -> PlainPasses.depthOfPack = on;
			case "ahead" -> Ahead.on = on;
			case "direct" -> PlainPasses.everythingInView = on;
			default -> throw new IllegalArgumentException(WANTED);
		}
	}

	/** These need new meshes after each turn. */
	public static boolean isPack() {
		return WANTED != null && !Set.of("batch", "first", "ahead", "direct").contains(WANTED);
	}

	static String name(boolean on) {
		return on ? "/new" : "/old";
	}

	static void shootOld() {
		before = shoot();
	}

	static void shootNew() {
		ours = shoot();
	}

	/** Takes a second picture the old way: what differs between those two changes by itself. */
	static void compare(String key, Path folder) {
		try (var old = before; var made = ours; var again = shoot()) {
			long moving = differences(old, again, null);
			var map = new NativeImage(old.getWidth(), old.getHeight(), true);
			long different = differences(old, made, map);
			System.out.printf("DUEL %-22s %d of %d pixels differ from Minecraft's, %d by themselves%n", key, different, old.getWidth() * old.getHeight(), moving);
			if (different > 0) {
				var name = key.replace('/', '-');
				old.writeToFile(folder.resolve(name + "-old.png"));
				made.writeToFile(folder.resolve(name + "-new.png"));
				map.writeToFile(folder.resolve(name + "-difference.png"));
			}
			map.close();
		} catch (IOException failure) {
			throw new IllegalStateException(failure);
		}
	}

	private static NativeImage shoot() {
		return Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget());
	}

	private static long differences(NativeImage a, NativeImage b, NativeImage map) {
		long count = 0;
		for (int y = 0; y < a.getHeight(); y++) {
			for (int x = 0; x < a.getWidth(); x++) {
				boolean same = a.getPixelRGBA(x, y) == b.getPixelRGBA(x, y);
				count += same ? 0 : 1;
				if (map != null) {
					map.setPixelRGBA(x, y, same ? 0xFF000000 : 0xFFFFFFFF);
				}
			}
		}
		return count;
	}
}
