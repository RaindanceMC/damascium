package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.platform.Additions;
import de.raindancer118.damascium.shading.BlockMark;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Builds the quads of one block, lit like Minecraft lights them. Smooth light looks at up to nine blocks per quad, which {@link Region}
 * keeps in plain arrays here instead of asking the world and several hash maps each time.
 */
final class BlockMesher {
	private static final int NO_TINT = Integer.MIN_VALUE;
	/** Of the light, if every quad has to look for its own. */
	private static final int NO_COLOR = -1;
	private static final int[] STEP = {-Region.SIZE * Region.SIZE, Region.SIZE * Region.SIZE, -Region.SIZE, Region.SIZE, -1, 1};
	/** Along x, y and z, as {@link PackedQuad#DIRECTIONS} has them. */
	private static final int[] FIRST_SIDES = {4, 0, 2};

	private final MeshSink sink;
	private final RandomSource random = RandomSource.createNewThreadLocalInstance();
	private final BlockColors colors = Minecraft.getInstance().getBlockColors();
	private final BlockPos.MutableBlockPos near = new BlockPos.MutableBlockPos();
	private final float[] shade = new float[4];
	private final int[] light = new int[4];
	private final float[] cornerShade = new float[4];
	private final int[] cornerLight = new int[4];
	/** The block at hand. */
	private Region region;
	private BlockState state;
	private BlockPos pos;
	private int x;
	private int y;
	private int z;
	/** null for blocks in the grid. Plants stand a bit beside it. */
	private Vec3 offset;
	private StateQuads.Look[] looks = new StateQuads.Look[8];
	/** For models that have to be asked each time. */
	private final StateQuads.Look asked = new StateQuads.Look();
	/** Which side the corners below belong to, and whether to its outside. */
	private int cornersOf;
	/** Whether roots may still come that the shader pack must not take for leaves. */
	private boolean awaitsRoots;
	/** The index the sink has the colour of. */
	private int tint = NO_TINT;

	BlockMesher(MeshSink sink) {
		this.sink = sink;
	}

	void build(Region region, BlockTraits traits, BlockPos pos, int index, int x, int y, int z) {
		this.region = region;
		this.pos = pos;
		this.x = x;
		this.y = y;
		this.z = z;
		state = traits.state;
		offset = state.hasOffsetFunction() ? state.getOffset(region, pos) : null;
		cornersOf = -1;
		awaitsRoots = traits.rootMark != traits.mark;
		if (tint != -1) {
			tint = NO_TINT;
		}
		var model = traits.model;
		var faces = traits.faces();
		boolean isAsked = faces == StateQuads.UNKNOWN;
		boolean isSmooth = traits.emission == 0 && Minecraft.useAmbientOcclusion()
				&& (isAsked ? model.useAmbientOcclusion() : faces.smooth);
		long seed = isAsked || faces.isRandom() ? state.getSeed(pos) : 0;
		int parts = isAsked ? 1 : faces.parts();
		if (isAsked) {
			looks[0] = asked;
		} else {
			if (looks.length < parts) {
				looks = new StateQuads.Look[parts];
			}
			faces.choose(seed, random, looks);
		}
		for (int side = 0; side <= StateQuads.ALWAYS; side++) {
			boolean covers = side < StateQuads.ALWAYS;
			if (covers && !shows(index, side)) {
				if (traits.solid && !region.traits(index + STEP[side]).solid) {
					sink.leak();
				}
				continue;
			}
			if (!covers && traits.bushy && !showsTwigs(traits, index)) {
				continue;
			}
			if (isAsked) {
				random.setSeed(seed);
				asked.set(side, model.getQuads(state, covers ? PackedQuad.DIRECTIONS[side] : null, random));
			}
			int whole = draw(index, side, parts, isSmooth);
			if (covers && traits.solid && (whole >> side & 1) == 0) {
				sink.leak();
			}
		}
	}

	/** Leaves without holes have no twigs either, and nobody sees those deep in a tree. */
	private boolean showsTwigs(BlockTraits traits, int index) {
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

	/** @return one bit for each side of the block that its quads cover completely */
	private int draw(int index, int side, int parts, boolean isSmooth) {
		int whole = 0;
		for (int part = 0; part < parts; part++) {
			var look = looks[part];
			whole |= look.whole;
			var quads = look.quads[side];
			if (quads.length == 0) {
				continue;
			}
			if (side == StateQuads.ALWAYS && region.traits(index).bushy) {
				twigs(index, quads);
			} else if (isSmooth) {
				smooth(index, quads);
			} else if (side < StateQuads.ALWAYS) {
				flat(quads, LevelRenderer.getLightColor(region, state, near.setWithOffset(pos, PackedQuad.DIRECTIONS[side])));
			} else {
				flat(quads, NO_COLOR);
			}
		}
		return whole;
	}

	/** They reach out of their block, where it is as light as around it, and each end is as bright as the sides it looks to. */
	private void twigs(int index, PackedQuad[] quads) {
		int sky = 0;
		int block = 0;
		for (int step : STEP) {
			long cell = region.cell(index + step);
			sky = Math.max(sky, (int) cell & 0xFF0000);
			block = Math.max(block, (int) cell & 0xFF);
		}
		for (var quad : quads) {
			boolean isEven = brightness(quad) == 1 && region.style.occlusionInAlpha();
			var positions = quad.quad.getVertices();
			for (int corner = 0; corner < 4; corner++) {
				light[corner] = sky | block;
				shade[corner] = isEven ? 1 : shadeTowards(positions, corner * 8, quad.shaded);
			}
			emit(quad);
		}
	}

	/** @return what the sides that a corner looks to have on average, seen from the middle of the block */
	private float shadeTowards(int[] positions, int at, boolean isShaded) {
		float sum = 0;
		float length = 0;
		for (int axis = 0; axis < 3; axis++) {
			float distance = Float.intBitsToFloat(positions[at + axis]) - 0.5F;
			int side = FIRST_SIDES[axis] + (distance > 0 ? 1 : 0);
			sum += distance * distance * region.shade(side, isShaded);
			length += distance * distance;
		}
		return sum / length;
	}

	private boolean shows(int index, int side) {
		int next = index + STEP[side];
		var neighbour = region.traits(next);
		if (neighbour.air) {
			return true;
		}
		var own = region.traits(index);
		return !(neighbour.solid && own.solid)
				&& FaceOcclusion.shows(state, own.cover, neighbour.state, neighbour.cover, side, region, pos, near);
	}

	private void flat(PackedQuad[] quads, int color) {
		for (var quad : quads) {
			flat(quad, color);
		}
	}

	/** @param color of the light, or {@link #NO_COLOR} */
	private void flat(PackedQuad quad, int color) {
		int here = color;
		if (color == NO_COLOR) {
			here = LevelRenderer.getLightColor(region, state,
					lightFromOutside(quad) ? near.setWithOffset(pos, PackedQuad.DIRECTIONS[quad.direction]) : pos);
		}
		float brightness = brightness(quad);
		for (int corner = 0; corner < 4; corner++) {
			shade[corner] = brightness;
			light[corner] = here;
		}
		emit(quad);
	}

	/** @return how bright the side is, unless that has to be kept apart from the occlusion */
	private float brightness(PackedQuad quad) {
		float brightness = region.shade(quad);
		if (!region.style.occlusionInAlpha()) {
			return brightness;
		}
		sink.brightness = brightness;
		return 1;
	}

	private void smooth(int index, PackedQuad[] quads) {
		for (var quad : quads) {
			if (quad.flat) {
				flat(quad, NO_COLOR);
				continue;
			}
			boolean outside = lightFromOutside(quad);
			int corners = quad.direction << 1 | (outside ? 1 : 0);
			if (corners != cornersOf) {
				cornersOf = corners;
				corners(index, quad.direction, outside);
			}
			spread(quad, brightness(quad));
			emit(quad);
		}
	}

	private void emit(PackedQuad quad) {
		if (awaitsRoots && quad.shaded) {
			awaitsRoots = false;
			sink.mark(BlockMark.at(region.traits(Region.index(x, y, z)).rootMark, x, y, z));
		}
		if (quad.tint != tint) {
			tint = quad.tint;
			sink.tint(tint == -1 ? -1 : colors.getColor(state, region, pos, tint));
		}
		if (offset == null && quad.movable) {
			sink.quad(quad, x, y, z, shade, light);
		} else if (offset == null) {
			sink.quad(quad, (float) x, (float) y, (float) z, shade, light);
		} else {
			sink.quad(quad, (float) (x + offset.x), (float) (y + offset.y), (float) (z + offset.z), shade, light);
		}
	}

	/** @return whether the quad lies flat on the side of the block, so the light in front of it counts */
	private boolean lightFromOutside(PackedQuad baked) {
		return baked.onSide || baked.level && state.isCollisionShapeFullBlock(region, pos);
	}

	/** Light and shade at the four corners of a side, each the average of the four blocks that meet there. */
	private void corners(int index, int side, boolean outside) {
		int middle = outside ? index + STEP[side] : index;
		int[] along = PackedQuad.ALONG[side];
		int a = middle + STEP[along[0]];
		int b = middle + STEP[along[1]];
		int c = middle + STEP[along[2]];
		int d = middle + STEP[along[3]];
		long cellA = region.cell(a);
		long cellB = region.cell(b);
		long cellC = region.cell(c);
		long cellD = region.cell(d);
		int further = Additions.FIXED_CORNERS ? 0 : STEP[side];
		boolean openA = (region.cell(a + further) & Region.LETS_LIGHT_BY) != 0;
		boolean openB = (region.cell(b + further) & Region.LETS_LIGHT_BY) != 0;
		boolean openC = (region.cell(c + further) & Region.LETS_LIGHT_BY) != 0;
		boolean openD = (region.cell(d + further) & Region.LETS_LIGHT_BY) != 0;
		int lonely = Additions.FIXED_CORNERS ? b : a;
		int front = index + STEP[side];
		int own = (int) region.cell(outside || !region.traits(front).solid ? front : index) & Region.LIGHT;
		float ownShade = Region.shade(region.cell(middle));
		corner(0, cellA, cellC, region.cell(openA || openC ? a + STEP[along[2]] : a), own, ownShade);
		corner(1, cellA, cellD, region.cell(openA || openD ? a + STEP[along[3]] : a), own, ownShade);
		corner(2, cellB, cellC, region.cell(openB || openC ? b + STEP[along[2]] : lonely), own, ownShade);
		corner(3, cellB, cellD, region.cell(openB || openD ? b + STEP[along[3]] : lonely), own, ownShade);
	}

	private void corner(int corner, long one, long two, long between, int own, float ownShade) {
		int lightOne = (int) one & Region.LIGHT;
		int lightTwo = (int) two & Region.LIGHT;
		int lightBetween = (int) between & Region.LIGHT;
		cornerLight[corner] = (lightOne == 0 ? own : lightOne) + (lightTwo == 0 ? own : lightTwo) + (lightBetween == 0 ? own : lightBetween)
				+ own >> 2 & 0xFF00FF;
		float open = (Region.shade(two) + Region.shade(one) + Region.shade(between) + ownShade) * 0.25F;
		float strength = region.style.occlusion();
		cornerShade[corner] = strength == 1 ? open : 1 - (1 - open) * strength;
	}

	/** Between the corners of the block, light and shade change evenly. */
	private void spread(PackedQuad baked, float brightness) {
		if (baked.same != null) {
			for (int i = 0; i < 4; i++) {
				shade[i] = cornerShade[baked.same[i]] * brightness;
				light[i] = cornerLight[baked.same[i]];
			}
			return;
		}
		for (int i = 0; i < 4; i++) {
			float ac = baked.weights[4 * i];
			float ad = baked.weights[4 * i + 1];
			float bc = baked.weights[4 * i + 2];
			float bd = baked.weights[4 * i + 3];
			shade[i] = (cornerShade[0] * ac + cornerShade[1] * ad + cornerShade[2] * bc + cornerShade[3] * bd) * brightness;
			int high = (int) ((cornerLight[0] >> 16) * ac + (cornerLight[1] >> 16) * ad + (cornerLight[2] >> 16) * bc
					+ (cornerLight[3] >> 16) * bd);
			int low = (int) ((cornerLight[0] & 255) * ac + (cornerLight[1] & 255) * ad + (cornerLight[2] & 255) * bc
					+ (cornerLight[3] & 255) * bd);
			light[i] = high << 16 | low;
		}
	}
}
