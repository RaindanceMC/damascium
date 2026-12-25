package de.raindancer118.damascium.looks;

import java.util.Arrays;
import java.util.List;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.joml.Vector3f;

/**
 * What a state of a redstone block says, written on it: how strong a signal is, how long a repeater waits, which note is played, and arrows
 * for the way things go. All of it is in the state, so nothing has to be asked or watched.
 *
 * @param digits what the top says, or an empty text
 * @param height of the top, in 1/16 of a block
 * @param isAside whether the middle of the top is taken
 * @param arrow the way the arrows on the sides point, or null
 * @param arrowHeight of the middle of the arrows, in 1/16 of a block
 * @param isActive whether it does something at the moment
 */
record Signs(String digits, float height, boolean isAside, Direction arrow, float arrowHeight, boolean isActive) {
	private static final Signs NONE = new Signs("", 0, false, null, 0, false);
	/** Rows of three texels from top to bottom, for each digit. */
	private static final int[] DIGITS = {0b111_101_101_101_111, 0b010_110_010_010_111, 0b111_001_111_100_111, 0b111_001_111_001_111,
		0b101_101_111_001_001, 0b111_100_111_001_111, 0b111_100_111_101_111, 0b111_001_010_010_010, 0b111_101_111_101_111,
		0b111_101_111_001_111};
	private static final int DIGIT_WIDTH = 3;
	private static final int DIGIT_HEIGHT = 5;
	/** Width and length of the parts of an arrow, from its tip on. The rim of a hopper only has room for a small one. */
	private static final int[][] ARROW = {{1, 1}, {3, 1}, {5, 1}, {7, 1}, {3, 3}};
	private static final int[][] SMALL_ARROW = {{1, 1}, {3, 1}, {5, 1}};
	private static final float MIDDLE = 8;
	private static final float TEXEL = 1 / 16F;
	/** Above the block, so that both can be told apart from far away. The plate is below the writing. */
	private static final float PLATE = 0.15F / 16;
	private static final float WRITING = 0.3F / 16;
	/** Like {@link Cards} stores them, blue first. */
	private static final int DARK = 0xFF2A2422;
	private static final int BRIGHT = 0xFFFFFFFF;
	private static final int RED = 0xFF3C50FF;

	static Signs of(BlockState state) {
		var block = state.getBlock();
		if (block instanceof RedStoneWireBlock) {
			int power = state.getValue(RedStoneWireBlock.POWER);
			return power == 0 ? NONE : digits(power, 0.3F, false, false);
		}
		if (block instanceof RepeaterBlock) {
			return digits(state.getValue(RepeaterBlock.DELAY), 2, true, state.getValue(RepeaterBlock.POWERED));
		}
		if (block instanceof HopperBlock) {
			return arrow(state.getValue(HopperBlock.FACING), 13, !state.getValue(HopperBlock.ENABLED));
		}
		if (block instanceof DispenserBlock) {
			return arrow(state.getValue(DispenserBlock.FACING), MIDDLE, state.getValue(DispenserBlock.TRIGGERED));
		}
		if (block instanceof PistonBaseBlock) {
			return arrow(state.getValue(DirectionalBlock.FACING), MIDDLE, state.getValue(PistonBaseBlock.EXTENDED));
		}
		if (block instanceof ObserverBlock) {
			// The signal comes out where it does not look
			return arrow(state.getValue(DirectionalBlock.FACING).getOpposite(), MIDDLE, state.getValue(ObserverBlock.POWERED));
		}
		if (state.hasProperty(BlockStateProperties.NOTE)) {
			return digits(state.getValue(BlockStateProperties.NOTE), 16, false, state.getValue(BlockStateProperties.POWERED));
		}
		if (state.hasProperty(BlockStateProperties.POWER) && state.getValue(BlockStateProperties.POWER) > 0) {
			var shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
			return shape.isEmpty() ? NONE
					: digits(state.getValue(BlockStateProperties.POWER), (float) shape.max(Direction.Axis.Y) * 16, false, false);
		}
		return NONE;
	}

	private static Signs digits(int number, float height, boolean isAside, boolean isActive) {
		return new Signs(Integer.toString(number), height, isAside, null, 0, isActive);
	}

	private static Signs arrow(Direction to, float height, boolean isActive) {
		return new Signs("", 0, false, to, height, isActive);
	}

	boolean isEmpty() {
		return digits.isEmpty() && arrow == null;
	}

	/** @param plain a texture of one color, white or nearly */
	void write(Dress.Quads quads, TextureAtlasSprite plain) {
		if (!digits.isEmpty()) {
			writeDigits(quads.at(height == 2 * MIDDLE ? Direction.UP : null), plain);
		}
		if (arrow == null) {
			return;
		}
		for (var side : Direction.values()) {
			// A hopper is open at the top
			if (side.getAxis() != arrow.getAxis() && (arrowHeight == MIDDLE || side.getAxis().isHorizontal())) {
				writeArrow(quads.at(side), plain, side, arrowHeight == MIDDLE ? ARROW : SMALL_ARROW);
			}
		}
	}

	/** So that somebody who looks north can read it. */
	private void writeDigits(List<BakedQuad> quads, TextureAtlasSprite plain) {
		var board = new Board(plain, Direction.UP, new Vector3f((isAside ? 3 : MIDDLE) * TEXEL, height * TEXEL, 0.5F), Direction.NORTH);
		int width = digits.length() * (DIGIT_WIDTH + 1) - 1;
		float left = -width / 2F;
		float top = DIGIT_HEIGHT / 2F;
		quads.add(board.box(left - 1, top + 1, width + 2, DIGIT_HEIGHT + 2, PLATE, DARK));
		for (int i = 0; i < digits.length(); i++) {
			int texels = DIGITS[digits.charAt(i) - '0'];
			for (int row = 0; row < DIGIT_HEIGHT; row++) {
				int line = texels >> (DIGIT_HEIGHT - 1 - row) * DIGIT_WIDTH & 7;
				int from = 0;
				while (from < DIGIT_WIDTH) {
					int to = from;
					while (to < DIGIT_WIDTH && (line >> DIGIT_WIDTH - 1 - to & 1) != 0) {
						to++;
					}
					if (to > from) {
						quads.add(board.box(left + i * (DIGIT_WIDTH + 1) + from, top - row, to - from, 1, WRITING, color()));
					}
					from = to + 1;
				}
			}
		}
	}

	private void writeArrow(List<BakedQuad> quads, TextureAtlasSprite plain, Direction side, int[][] parts) {
		var middle = new Vector3f(0.5F, arrowHeight * TEXEL, 0.5F).fma(0.5F, side.step());
		var board = new Board(plain, side, middle, arrow);
		float top = Arrays.stream(parts).mapToInt(part -> part[1]).sum() / 2F;
		for (int[] part : parts) {
			quads.add(board.box(-part[0] / 2F - 0.5F, top + 0.5F, part[0] + 1, part[1] + 1, PLATE, DARK));
			quads.add(board.box(-part[0] / 2F, top, part[0], part[1], WRITING, color()));
			top -= part[1];
		}
	}

	private int color() {
		return isActive ? RED : BRIGHT;
	}

	/**
	 * A place to write on.
	 *
	 * @param side it can be seen from
	 * @param up where the upper end is
	 */
	private record Board(TextureAtlasSprite plain, Direction side, Vector3f middle, Direction up) {
		/**
		 * @param left in texels from the middle, like the others
		 * @param above how far it is above the board, in blocks
		 */
		BakedQuad box(float left, float top, float width, float height, float above, int color) {
			var corners = new Vector3f[] {at(left, top, above), at(left, top - height, above), at(left + width, top - height, above),
				at(left + width, top, above)};
			return Cards.front(corners, new Cards.Patch(plain, 0.5F, 0.5F, 0.5F, 0.5F), color, -1, side, true);
		}

		private Vector3f at(float right, float up, float above) {
			return this.up.step().cross(side.step()).mul(right * TEXEL).fma(up * TEXEL, this.up.step()).fma(above, side.step()).add(middle);
		}
	}
}
