package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.platform.Additions;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;

/**
 * Builds the quads of one block, lit like Minecraft lights them. Smooth light looks at up to nine blocks per quad, which {@link Region}
 * keeps in plain arrays here instead of asking the world and several hash maps each time.
 */
final class BlockMesher {
	private static final int NO_TINT = Integer.MIN_VALUE;
	/** Of the light, if every quad has to look for its own. */
	private static final int NO_COLOR = -1;
	private static final int[] STEP = BlockLight.STEP;

	private final MeshSink sink;
	private final RandomSource random = new SingleThreadedRandomSource(0);
	private final StateQuads.Asker asker = new StateQuads.Asker();
	private final QuadShading shades = new QuadShading();
	private final BlockLight light = Lighting.of(shades);
	/** The block at hand. */
	private Region region;
	private BlockTraits traits;
	private BlockState state;
	private BlockPos pos;
	private int index;
	private int x;
	private int y;
	private int z;
	/** Plants stand a bit beside the grid, all others are just moved. */
	private boolean beside;
	private float besideX;
	private float besideY;
	private float besideZ;
	private StateQuads.Look[] looks = new StateQuads.Look[8];
	/** The index the shades have the colour of. */
	private int tint = NO_TINT;

	BlockMesher(MeshSink sink) {
		this.sink = sink;
	}

	void build(Region region, BlockTraits traits, BlockPos pos, int index, int x, int y, int z) {
		this.region = region;
		this.traits = traits;
		this.pos = pos;
		this.index = index;
		this.x = x;
		this.y = y;
		this.z = z;
		state = traits.state;
		beside = state.hasOffsetFunction();
		if (beside) {
			var offset = state.getOffset(pos);
			besideX = Version.stored(x + (float) offset.x);
			besideY = Version.stored(y + (float) offset.y);
			besideZ = Version.stored(z + (float) offset.z);
		}
		if (tint != -1) {
			tint = NO_TINT;
		}
		int parts = choose();
		int covers = traits.solid ? 0b111111 : 0;
		int whole = 0;
		for (int part = 0; part < parts; part++) {
			covers |= looks[part].covers;
			whole |= looks[part].whole;
		}
		int shown = 1 << StateQuads.ALWAYS;
		for (int left = covers; left != 0; left &= left - 1) {
			int side = Integer.numberOfTrailingZeros(left);
			if (shows(side)) {
				shown |= 1 << side;
			} else if (traits.solid && !region.traits(index + STEP[side]).solid) {
				sink.leak();
			}
		}
		if (traits.solid && (shown & ~whole & 0b111111) != 0) {
			sink.leak();
		}
		boolean isSmooth = region.style.smoothLight() && traits.emission == 0 && looks[0].smooth;
		light.begin(region, traits, pos, index);
		if (traits.bushy && !showsTwigs()) {
			shown &= ~(1 << StateQuads.ALWAYS);
		}
		for (int part = 0; part < parts; part++) {
			var look = looks[part];
			for (int i = 0; i < look.count; i++) {
				int side = look.sides[i];
				if ((shown >> side & 1) == 0) {
					continue;
				}
				var quad = look.quads[i];
				tint(quad);
				if (traits.bushy && side == StateQuads.ALWAYS) {
					light.twig(quad);
				} else if (isSmooth) {
					light.smooth(quad, lightFromOutside(quad));
				} else {
					flat(quad, side);
				}
				emit(quad, look.layers[i]);
			}
		}
	}

	/** Leaves without holes have no twigs either, and nobody sees those deep in a tree. */
	private boolean showsTwigs() {
		if (traits.filled == traits) {
			return false;
		}
		for (int step : STEP) {
			var neighbour = region.traits(index + step);
			if (!neighbour.leaves && !neighbour.solid) {
				return true;
			}
		}
		return false;
	}

	/** @return how many looks the block consists of */
	private int choose() {
		var faces = traits.faces();
		if (faces == StateQuads.UNKNOWN) {
			looks[0] = traits.ask(asker, state.getSeed(pos));
			return 1;
		}
		int parts = faces.parts();
		if (looks.length < parts) {
			looks = new StateQuads.Look[parts];
		}
		faces.choose(faces.isRandom() ? state.getSeed(pos) : 0, random, looks);
		return parts;
	}

	private boolean shows(int side) {
		var neighbour = region.traits(index + STEP[side]);
		if (neighbour.air) {
			return true;
		}
		return !(neighbour.solid && traits.solid) && (neighbour.hides
				? Additions.shows(region, pos, state, neighbour.state, PackedQuad.DIRECTIONS[side])
				: FaceOcclusion.shows(state, traits.cover, neighbour.state, neighbour.cover, side));
	}

	private void tint(PackedQuad quad) {
		if (quad.tint != tint) {
			tint = quad.tint;
			shades.tint(tint == -1 ? -1 : traits.tints.at(tint, region, pos));
		}
	}

	private void flat(PackedQuad quad, int side) {
		int from = side < StateQuads.ALWAYS ? index + STEP[side] : lightFromOutside(quad) ? index + STEP[quad.direction] : index;
		light.flat(quad, region.light(from, traits));
	}

	private void emit(PackedQuad quad, int layer) {
		if (quad.emission != 0) {
			shades.glow(quad.emission);
		}
		if (beside) {
			sink.quad(quad, layer, besideX, besideY, besideZ, shades.colors(), shades.light);
		} else if (quad.movable) {
			sink.quad(quad, layer, x, y, z, shades.colors(), shades.light);
		} else {
			sink.quad(quad, layer, (float) x, (float) y, (float) z, shades.colors(), shades.light);
		}
	}

	/** @return whether the quad lies flat on the side of the block, so the light in front of it counts */
	private boolean lightFromOutside(PackedQuad quad) {
		return quad.onSide || quad.level && state.isCollisionShapeFullBlock(region, pos);
	}
}
