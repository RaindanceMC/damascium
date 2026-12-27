package de.raindancer118.damascium.engine;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The textures of far terrain, with and without a shader pack. The color of a face already has their mean, so all that is taken from them
 * is how much lighter or darker each point is. See docs/proof/horizon.md, 5. For several threads.
 *
 * <p>A texture keeps its number for as long as the game runs. So faces from before a change of textures stay right.
 */
public final class FarTextures {
	/**
	 * Left, top, width and height in the atlas, then what makes red, green, blue and alpha 1 on average, then the number of the block in
	 * the shader pack, 1 for a liquid or -1, and how much light it gives.
	 */
	private static final int BYTES = 48;
	private static final int BLOCK = 32;
	private static final float UNKNOWN = -1;
	private static final int MOST = 1 << 16;
	private static final float DARKEST = 1 / 255F;

	private static final Map<ResourceLocation, Integer> NUMBERS = new HashMap<>();
	/** Number 1 comes first, 0 is none. */
	private static final List<TextureAtlasSprite> SPRITES = new ArrayList<>();
	/** What stands for each of them, see {@link #stands}. */
	private static final List<BlockState> BLOCKS = new ArrayList<>();
	private static ByteBuffer data = room(256);
	/** What the shader pack calls a block, -1 for nothing. */
	private static ToIntFunction<BlockState> names = any -> -1;
	private static boolean isChanged = true;

	private FarTextures() {}

	static {
		// A face without a texture
		data.putFloat(BLOCK, UNKNOWN).putFloat(BLOCK + 4, UNKNOWN);
	}

	private static ByteBuffer room(int textures) {
		return ByteBuffer.allocateDirect(textures * BYTES).order(ByteOrder.nativeOrder());
	}

	/**
	 * @param state a block with this texture
	 * @param red the mean of the texture, 0 to 1 as in a picture
	 * @param alpha how much of it is not a hole
	 * @return its number, or 0 if there are too many
	 */
	public static synchronized int number(TextureAtlasSprite sprite, BlockState state, float red, float green, float blue, float alpha) {
		int number = NUMBERS.computeIfAbsent(sprite.contents().name(), name -> SPRITES.size() + 1);
		if (number >= MOST) {
			return 0;
		}
		if (number > SPRITES.size()) {
			SPRITES.add(null);
			BLOCKS.add(null);
		}
		if (SPRITES.get(number - 1) != sprite) {
			SPRITES.set(number - 1, sprite);
			write(number, sprite, red, green, blue, alpha);
		}
		if (stands(state, BLOCKS.get(number - 1), sprite.contents().name())) {
			BLOCKS.set(number - 1, state);
			writeBlock(number);
		}
		return number;
	}

	/**
	 * Many blocks have the texture of another one, like slabs or those that silverfish live in.
	 * @param other the one that stands for the texture so far, or null
	 * @return whether this one is better, no matter which of the two was seen first
	 */
	static boolean stands(BlockState state, BlockState other, ResourceLocation texture) {
		if (other == null) {
			return true;
		}
		boolean isNamesake = isNamesake(state, texture);
		return isNamesake == isNamesake(other, texture) ? Block.getId(state) < Block.getId(other) : isNamesake;
	}

	private static boolean isNamesake(BlockState state, ResourceLocation texture) {
		var block = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		return block.getNamespace().equals(texture.getNamespace()) && texture.getPath().endsWith("/" + block.getPath());
	}

	/** From now on, faces tell this about their blocks. */
	public static synchronized void name(ToIntFunction<BlockState> names) {
		FarTextures.names = names;
		for (int number = 1; number <= BLOCKS.size(); number++) {
			writeBlock(number);
		}
	}

	private static void writeBlock(int number) {
		var state = BLOCKS.get(number - 1);
		data.putFloat(number * BYTES + BLOCK, names.applyAsInt(state))
				.putFloat(number * BYTES + BLOCK + 4, state.getBlock() instanceof LiquidBlock ? 1 : -1)
				.putFloat(number * BYTES + BLOCK + 8, state.getLightEmission());
		isChanged = true;
	}

	/** @return the mean of a texture and how much of it is not a hole, or null if it has no number yet */
	public static synchronized float[] mean(ResourceLocation texture) {
		var number = NUMBERS.get(texture);
		if (number == null || number > SPRITES.size()) {
			return null;
		}
		float[] mean = new float[4];
		for (int i = 0; i < mean.length; i++) {
			mean[i] = 1 / data.getFloat(number * BYTES + 16 + 4 * i);
		}
		return mean;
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

	/** The graphics card may not have got them the last time. */
	static synchronized void sendAgain() {
		isChanged = true;
	}

	/**
	 * @return all of them for the graphics card, before faces with new numbers are drawn. Null if nothing has changed since the last time
	 */
	static synchronized ByteBuffer changes() {
		if (!isChanged) {
			return null;
		}
		isChanged = false;
		return data.slice(0, (SPRITES.size() + 1) * BYTES).order(ByteOrder.nativeOrder());
	}
}
