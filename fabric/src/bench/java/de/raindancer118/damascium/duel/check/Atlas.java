package de.raindancer118.damascium.duel.check;

import de.raindancer118.damascium.engine.AnimatedTextures;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;

/** Plays every tick of the moving textures twice, together and one by one, and compares the whole atlas in all sizes. Lemma 18. */
public final class Atlas {
	private record Before(SpriteContents.Ticker ticker, int frame, int subFrame) {}

	private static final List<Before> TICKED = new ArrayList<>();

	private Atlas() {}

	public static void ticks(SpriteContents.Ticker ticker) {
		TICKED.add(new Before(ticker, ticker.frame, ticker.subFrame));
	}

	public static void tick(TextureAtlas atlas, Runnable cycle) {
		int id = atlas.getId();
		if (width(id, 0) == 0) {
			// Still empty
			cycle.run();
			return;
		}
		int levels = GL45C.glGetTextureParameteri(id, GL12C.GL_TEXTURE_MAX_LEVEL) + 1;
		TICKED.clear();
		var before = read(id, levels);
		cycle.run();
		var together = read(id, levels);
		// Whatever was written to a wrong place would be in both pictures otherwise
		write(id, before);
		var ticked = List.copyOf(TICKED);
		for (var each : ticked) {
			each.ticker.frame = each.frame;
			each.ticker.subFrame = each.subFrame;
		}
		AnimatedTextures.on = false;
		cycle.run();
		AnimatedTextures.on = true;
		var single = read(id, levels);
		for (int level = 0; level < levels; level++) {
			int size = level;
			long different = 0;
			long moved = 0;
			for (int i = 0; i < single[level].length; i++) {
				different += single[level][i] == together[level][i] ? 0 : 1;
				moved += single[level][i] == before[level][i] ? 0 : 1;
			}
			long wrong = different;
			Checks.same("moving textures" + (moved > 0 ? "" : ", nothing moved"), different == 0,
					() -> wrong + " pixels of size " + size + " in " + atlas.location());
		}
	}

	private static int width(int id, int level) {
		return GL45C.glGetTextureLevelParameteri(id, level, GL11C.GL_TEXTURE_WIDTH);
	}

	private static int[][] read(int id, int levels) {
		GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, 0);
		GL11C.glPixelStorei(GL11C.GL_PACK_ALIGNMENT, 4);
		var pixels = new int[levels][];
		for (int level = 0; level < levels; level++) {
			int count = width(id, level) * GL45C.glGetTextureLevelParameteri(id, level, GL11C.GL_TEXTURE_HEIGHT);
			var buffer = MemoryUtil.memAllocInt(count);
			GL45C.glGetTextureImage(id, level, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, buffer);
			pixels[level] = new int[count];
			buffer.get(pixels[level]);
			MemoryUtil.memFree(buffer);
		}
		return pixels;
	}

	private static void write(int id, int[][] pixels) {
		GL11C.glPixelStorei(GL12C.GL_UNPACK_ROW_LENGTH, 0);
		GL11C.glPixelStorei(GL12C.GL_UNPACK_SKIP_PIXELS, 0);
		GL11C.glPixelStorei(GL12C.GL_UNPACK_SKIP_ROWS, 0);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 4);
		for (int level = 0; level < pixels.length; level++) {
			var buffer = MemoryUtil.memAllocInt(pixels[level].length);
			buffer.put(pixels[level]).flip();
			int width = width(id, level);
			GL45C.glTextureSubImage2D(id, level, 0, 0, width, pixels[level].length / width, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, buffer);
			MemoryUtil.memFree(buffer);
		}
	}
}
