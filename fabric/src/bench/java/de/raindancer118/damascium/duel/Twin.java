package de.raindancer118.damascium.duel;

import com.mojang.blaze3d.platform.NativeImage;
import de.raindancer118.damascium.batch.Batches;
import de.raindancer118.damascium.engine.FramePacing;
import de.raindancer118.damascium.engine.AnimatedTextures;
import de.raindancer118.damascium.engine.Outlines;
import de.raindancer118.damascium.engine.PlainPasses;
import de.raindancer118.damascium.engine.Rain;
import de.raindancer118.damascium.engine.Vignette;
import de.raindancer118.damascium.engine.WindowCopy;
import de.raindancer118.damascium.shading.ConstantUniforms;
import de.raindancer118.damascium.shading.EntityReplay;
import de.raindancer118.damascium.shading.SkyProof;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.system.MemoryUtil;

/**
 * Compares one part of Damascium with Minecraft's own way inside of one launch, in turns. What else the computer does then hits both alike.
 * {@code -Dduel.twin=batch}.
 */
public final class Twin {
	static final String WANTED = System.getProperty("duel.twin");
	static final boolean TURNING = Boolean.getBoolean("duel.turn");
	/** While a view stays the same the engine repeats what it found, whichever way it is told to go. So each frame has to be a new view. */
	public static final boolean HAS_NEW_VIEWS = "direct".equals(WANTED);

	private static NativeImage before;
	private static NativeImage ours;

	private Twin() {}

	static void set(boolean on) {
		// Only names Damascium's classes, the others play without them
		switch (WANTED) {
			case "batch" -> Batches.isOn = on;
			case "pack" -> PlainPasses.pack(on);
			case "shadows" -> PlainPasses.shadows(on);
			case "depth" -> PlainPasses.depth(on);
			case "sway" -> PlainPasses.sway(on);
			case "first" -> PlainPasses.depthOfPack = on;
			case "ahead" -> FramePacing.on = on;
			// With a real pack that has shadows
			case "twice" -> EntityReplay.on = on;
			case "steady" -> ConstantUniforms.on = on;
			case "direct" -> PlainPasses.everythingInView = on;
			case "window" -> WindowCopy.on = on;
			case "pairs" -> PlainPasses.pairs(on);
			case "vignette" -> Vignette.on = on;
			case "rain" -> Rain.on = on;
			case "moving" -> AnimatedTextures.on = on;
			// With a real pack and Distant Horizons
			case "covered" -> SkyProof.coverDistant(on);
			// With a real pack and far terrain
			case "edge" -> PlainPasses.narrowEdge(on);
			case "outlines" -> Outlines.on = on;
			default -> throw new IllegalArgumentException(WANTED);
		}
	}

	/** These need new meshes after each turn. */
	public static boolean isPack() {
		return WANTED != null && Set.of("pack", "shadows", "depth", "sway", "pairs").contains(WANTED);
	}

	static String name(boolean on) {
		return on ? "/new" : "/old";
	}

	static void shootOld() {
		before = shoot();
	}

	static void shootNew() {
		if (WANTED.equals("window")) {
			// Both from the same picture, otherwise the water has moved meanwhile
			before.close();
			WindowCopy.on = false;
			before = shoot();
			WindowCopy.on = true;
		}
		ours = shoot();
	}

	/** Takes a second picture the old way: what differs between those two changes by itself. */
	static void compare(String key, Path folder) {
		try (var old = before; var made = ours; var again = shoot()) {
			long moving = differences(old, again, null);
			var map = new NativeImage(old.getWidth(), old.getHeight(), true);
			long different = differences(old, made, map);
			System.out.println("DUEL %-22s %d of %d pixels differ from Minecraft's, %d by themselves".formatted(key, different,
					old.getWidth() * old.getHeight(), moving));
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

	/** What the window gets instead of what was drawn for it. */
	private static NativeImage shootWindow() {
		var picture = Minecraft.getInstance().getMainRenderTarget();
		picture.unbindWrite();
		if (!WindowCopy.show(picture, picture.width, picture.height)) {
			picture.blitToScreen(picture.width, picture.height);
		}
		var image = new NativeImage(picture.width, picture.height, false);
		var pixels = MemoryUtil.memAllocInt(picture.width * picture.height);
		GL11C.glReadPixels(0, 0, picture.width, picture.height, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, pixels);
		for (int i = 0; i < pixels.capacity(); i++) {
			// Nobody sees how opaque a window is
			image.setPixelRGBA(i % picture.width, i / picture.width, pixels.get(i) | 0xFF000000);
		}
		MemoryUtil.memFree(pixels);
		return image;
	}

	private static NativeImage shoot() {
		if (WANTED.equals("window")) {
			return shootWindow();
		}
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
