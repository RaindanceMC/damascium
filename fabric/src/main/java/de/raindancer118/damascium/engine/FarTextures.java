package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

/**
 * The textures of far terrain, with and without a shader pack. The color of a face already has their mean, so all that is taken from them is how much
 * lighter or darker each point is. See docs/proof/horizon.md, 5. For several threads.
 *
 * <p>A texture keeps its number for as long as the game runs. So faces from before a change of textures stay right.
 */
public final class FarTextures {
	/** Left, top, width and height in the atlas, then what makes red, green, blue and alpha 1 on average. */
	private static final int BYTES = 32;
	private static final int MOST = 1 << 16;
	private static final float DARKEST = 1 / 255F;

	private static final Map<ResourceLocation, Integer> NUMBERS = new HashMap<>();
	/** Number 1 comes first, 0 is none. */
	private static final List<TextureAtlasSprite> SPRITES = new ArrayList<>();
	private static ByteBuffer data = room(256);
	private static boolean isChanged = true;

	private FarTextures() {}

	private static ByteBuffer room(int textures) {
		return ByteBuffer.allocateDirect(textures * BYTES).order(ByteOrder.nativeOrder());
	}

	/**
	 * @param red the mean of the texture, 0 to 1 as in a picture
	 * @param alpha how much of it is not a hole
	 * @return its number, or 0 if there are too many
	 */
	public static synchronized int number(TextureAtlasSprite sprite, float red, float green, float blue, float alpha) {
		int number = NUMBERS.computeIfAbsent(sprite.contents().name(), name -> SPRITES.size() + 1);
		if (number >= MOST) {
			return 0;
		}
		if (number > SPRITES.size()) {
			SPRITES.add(null);
		}
		if (SPRITES.get(number - 1) != sprite) {
			SPRITES.set(number - 1, sprite);
			write(number, sprite, red, green, blue, alpha);
		}
		return number;
	}

	private static void write(int number, TextureAtlasSprite sprite, float... mean) {
		int at = number * BYTES;
		if (at == data.capacity()) {
			data = room(2 * number).put(data.clear()).clear();
		}
		data.putFloat(at, sprite.getU0()).putFloat(at + 4, sprite.getV0()).putFloat(at + 8, sprite.getU1() - sprite.getU0())
				.putFloat(at + 12, sprite.getV1() - sprite.getV0());
		for (int i = 0; i < mean.length; i++) {
			data.putFloat(at + 16 + 4 * i, 1 / Math.max(DARKEST, mean[i]));
		}
		isChanged = true;
	}

	/** Only on the render thread, before faces with new numbers are drawn. */
	static synchronized void upload(Buffer to) {
		RenderSystem.assertOnRenderThread();
		if (isChanged) {
			isChanged = false;
			int bytes = (SPRITES.size() + 1) * BYTES;
			to.ensure(bytes, false);
			to.write(0, data.slice(0, bytes));
		}
	}
}
