package de.raindancer118.damascium.shading;

import static org.lwjgl.opengl.GL44C.*;
import static org.lwjgl.opengl.GL45C.glTextureSubImage2D;

import de.raindancer118.damascium.mixin.SpriteContentsAccessor;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * What blocks look like for rays that hit them in a {@link VoxelVolume}: which part of them is filled, their color, and where the textures
 * of their six sides are. Every kind that has been seen gets a number and six places in an image of the pack.
 */
final class VoxelLooks {
	static final int SIDES = 6;
	/** Above the place of a texture: its color depends on where the block is. */
	static final int TINTED = 0x8000;
	/** Of the eight parts of a block, half as large along each side. */
	private static final int PARTS = 8;
	private static final int NO_TINT = -1;
	private static final int WHITE = 0xFFFFFF;

	private record Look(int number, int color, int parts, int tintIndex) {}

	private static final Look NOTHING = new Look(0, 0, 0, NO_TINT);

	private final Textures.Volume image;
	private final Look[] known = new Look[Block.BLOCK_STATE_REGISTRY.size()];
	private final int room;
	/** Zero is nothing. */
	private int next = 1;

	/** @param image with two sides, six places in a row for each kind of block */
	VoxelLooks(Textures.Volume image) {
		this.image = image;
		room = room(image.width(), image.height());
	}

	/** @return how many kinds there is room for, the one that is nothing included. A row ends with a whole one, and numbers have 16 bits */
	static int room(int width, int height) {
		return Math.min(width / SIDES * height, 1 << Short.SIZE);
	}

	/** The textures are others now, or they have moved to other places. */
	void forget() {
		Arrays.fill(known, null);
		next = 1;
	}

	private Look look(BlockState state) {
		int id = Block.BLOCK_STATE_REGISTRY.getId(state);
		if (id < 0 || id >= known.length) {
			return NOTHING;
		}
		var look = known[id];
		if (look == null) {
			look = state.isAir() ? NOTHING : read(state);
			known[id] = look;
		}
		return look;
	}

	int number(BlockState state) {
		return look(state).number;
	}

	/** @return its color as 0xBBGGRR, and above it one bit for each part that is filled */
	int paint(BlockState state, BlockAndTintGetter level, BlockPos pos) {
		var look = look(state);
		int color = look.color;
		if (look.tintIndex != NO_TINT && look.parts != 0) {
			color = times(color, Minecraft.getInstance().getBlockColors().getColor(state, level, pos, look.tintIndex));
		}
		return color | look.parts << 24;
	}

	/** @param tint as 0xRRGGBB */
	private static int times(int color, int tint) {
		int red = (color & 255) * (tint >> 16 & 255) / 255;
		int green = (color >> 8 & 255) * (tint >> 8 & 255) / 255;
		int blue = (color >> 16 & 255) * (tint & 255) / 255;
		return red | green << 8 | blue << 16;
	}

	/** @return one bit for each part whose middle is in the block: 1 for the larger x, 2 for the larger y and 4 for the larger z */
	static int parts(BlockState state) {
		return parts(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs());
	}

	private static int parts(List<AABB> boxes) {
		int parts = 0;
		for (int i = 0; i < PARTS; i++) {
			double x = 0.25 + 0.5 * (i & 1);
			double y = 0.25 + 0.5 * (i >> 1 & 1);
			double z = 0.25 + 0.5 * (i >> 2);
			if (boxes.stream().anyMatch(box -> box.contains(x, y, z))) {
				parts |= 1 << i;
			}
		}
		return parts;
	}

	private Look read(BlockState state) {
		var game = Minecraft.getInstance();
		var model = game.getBlockRenderer().getBlockModel(state);
		var random = RandomSource.create(42);
		var places = new short[SIDES * 4];
		int tint = NO_TINT;
		int top = 0;
		long red = 0;
		long green = 0;
		long blue = 0;
		var loose = model.getQuads(state, null, random);
		for (var side : Direction.values()) {
			var quad = first(model.getQuads(state, side, random), loose, side);
			TextureAtlasSprite sprite = quad == null ? model.getParticleIcon() : quad.getSprite();
			boolean isTinted = quad != null && quad.isTinted();
			if (isTinted) {
				tint = quad.getTintIndex();
			}
			int color = average(sprite);
			red += color & 255;
			green += color >> 8 & 255;
			blue += color >> 16 & 255;
			int at = side.ordinal() * 4;
			places[at] = (short) sprite.getX();
			places[at + 1] = (short) sprite.getY();
			places[at + 2] = (short) (sprite.contents().width() | (isTinted ? TINTED : 0));
			places[at + 3] = (short) ((color & 255) >> 3 << 11 | (color >> 8 & 255) >> 2 << 5 | (color >> 16 & 255) >> 3);
			if (isTinted && side == Direction.UP) {
				top = color;
			}
		}
		// Ground that is green on top is green as a whole
		int color = top != 0 ? top : (int) (red / SIDES) | (int) (green / SIDES) << 8 | (int) (blue / SIDES) << 16;
		int number = 0;
		if (next < room) {
			number = next++;
			int perRow = image.width() / SIDES;
			glTextureSubImage2D(image.texture().getAsInt(), 0, number % perRow * SIDES, number / perRow, SIDES, 1, GL_RGBA_INTEGER,
					GL_UNSIGNED_SHORT, places);
		}
		return new Look(number, color, state.getFluidState().isEmpty() || state.canOcclude() ? parts(state) : 0, tint);
	}

	/** Models without sides of their own, like many of other mods, still have something that looks there. */
	private static BakedQuad first(List<BakedQuad> own, List<BakedQuad> loose, Direction side) {
		if (!own.isEmpty()) {
			return own.getFirst();
		}
		return loose.stream().filter(quad -> quad.getDirection() == side).findFirst().orElse(null);
	}

	/** The mean of what is not a hole, as 0xBBGGRR. */
	private static int average(TextureAtlasSprite sprite) {
		var contents = sprite.contents();
		var image = ((SpriteContentsAccessor) contents).damascium$image();
		long red = 0;
		long green = 0;
		long blue = 0;
		long count = 0;
		for (int y = 0; y < contents.height(); y++) {
			for (int x = 0; x < contents.width(); x++) {
				int pixel = image.getPixelRGBA(x, y);
				if (pixel >>> 24 > 25) {
					red += pixel & 255;
					green += pixel >> 8 & 255;
					blue += pixel >> 16 & 255;
					count++;
				}
			}
		}
		return count == 0 ? WHITE : (int) (red / count) | (int) (green / count) << 8 | (int) (blue / count) << 16;
	}
}
