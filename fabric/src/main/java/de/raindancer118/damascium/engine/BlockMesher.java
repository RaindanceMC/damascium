package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.platform.Additions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Builds the quads of one block, lit like Minecraft lights them. Smooth light looks at up to nine blocks per quad, which
 * {@link Region} keeps in plain arrays here instead of asking the world and several hash maps each time.
 */
final class BlockMesher {
	private static final Direction[] DIRECTIONS = Direction.values();
	private static final int NO_TINT = Integer.MIN_VALUE;
	private static final int[] STEP = {-Region.SIZE * Region.SIZE, Region.SIZE * Region.SIZE, -Region.SIZE, Region.SIZE, -1, 1};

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
	private Faces.Look[] looks = new Faces.Look[8];
	/** For models that have to be asked each time. */
	private final Faces.Look asked = new Faces.Look();
	/** Which side the corners below belong to, and whether to its outside. */
	private int cornersOf;
	/** The index the sink has the colour of. */
	private int tint = NO_TINT;

	BlockMesher(MeshSink sink) {
		this.sink = sink;
	}

	void build(Region region, Traits traits, BlockPos pos, int index, int x, int y, int z) {
		this.region = region;
		this.pos = pos;
		this.x = x;
		this.y = y;
		this.z = z;
		state = traits.state;
		offset = state.hasOffsetFunction() ? state.getOffset(region, pos) : null;
		cornersOf = -1;
		if (tint != -1) {
			tint = NO_TINT;
		}
		var model = traits.model;
		var faces = traits.faces();
		boolean asks = faces == Faces.UNKNOWN;
		boolean smooth = traits.emission == 0 && Minecraft.useAmbientOcclusion() && (asks ? model.useAmbientOcclusion() : faces.smooth);
		long seed = asks || faces.isRandom() ? state.getSeed(pos) : 0;
		int parts = asks ? 1 : faces.parts();
		if (asks) {
			looks[0] = asked;
		} else {
			if (looks.length < parts) {
				looks = new Faces.Look[parts];
			}
			faces.choose(seed, random, looks);
		}
		for (int side = 0; side <= Faces.ALWAYS; side++) {
			boolean covers = side < Faces.ALWAYS;
			if (covers && !shows(index, side)) {
				if (traits.solid && !region.traits(index + STEP[side]).solid) {
					sink.leak();
				}
				continue;
			}
			var direction = covers ? DIRECTIONS[side] : null;
			if (asks) {
				random.setSeed(seed);
				asked.set(side, model.getQuads(state, direction, random));
			}
			int whole = 0;
			for (int part = 0; part < parts; part++) {
				var look = looks[part];
				whole |= look.whole;
				var quads = look.quads[side];
				if (quads.length == 0) {
					continue;
				}
				if (smooth) {
					smooth(index, quads);
				} else {
					flat(quads, covers ? LevelRenderer.getLightColor(region, state, near.setWithOffset(pos, direction)) : -1);
				}
			}
			if (covers && traits.solid && (whole >> side & 1) == 0) {
				sink.leak();
			}
		}
	}

	private boolean shows(int index, int side) {
		int next = index + STEP[side];
		var neighbour = region.traits(next);
		if (neighbour.air) {
			return true;
		}
		var own = region.traits(index);
		return !(neighbour.solid && own.solid) && Cover.shows(state, own.cover, neighbour.state, neighbour.cover, side, region, pos, near);
	}

	private void flat(Baked[] quads, int color) {
		for (var quad : quads) {
			flat(quad, color);
		}
	}

	/** @param color of the light, -1 to look for it */
	private void flat(Baked quad, int color) {
		int here = color;
		if (color == -1) {
			here = LevelRenderer.getLightColor(region, state, lightFromOutside(quad) ? near.setWithOffset(pos, DIRECTIONS[quad.direction]) : pos);
		}
		float brightness = brightness(quad);
		for (int corner = 0; corner < 4; corner++) {
			shade[corner] = brightness;
			light[corner] = here;
		}
		emit(quad);
	}

	/** @return how bright the side is, unless that has to be kept apart from the occlusion */
	private float brightness(Baked quad) {
		float brightness = region.getShade(DIRECTIONS[quad.direction], quad.shaded);
		if (!region.style.occlusionInAlpha()) {
			return brightness;
		}
		sink.brightness = brightness;
		return 1;
	}

	private void smooth(int index, Baked[] quads) {
		for (var quad : quads) {
			if (quad.flat) {
				flat(quad, -1);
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

	private void emit(Baked quad) {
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
	private boolean lightFromOutside(Baked baked) {
		return baked.onSide || baked.level && state.isCollisionShapeFullBlock(region, pos);
	}

	/** Light and shade at the four corners of a side, each the average of the four blocks that meet there. */
	private void corners(int index, int side, boolean outside) {
		int middle = outside ? index + STEP[side] : index;
		int[] along = Baked.ALONG[side];
		int a = middle + STEP[along[0]];
		int b = middle + STEP[along[1]];
		int c = middle + STEP[along[2]];
		int d = middle + STEP[along[3]];
		int cellA = region.cell(a);
		int cellB = region.cell(b);
		int cellC = region.cell(c);
		int cellD = region.cell(d);
		int further = Additions.FIXED_CORNERS ? 0 : STEP[side];
		boolean openA = (region.cell(a + further) & Region.LETS_LIGHT_BY) != 0;
		boolean openB = (region.cell(b + further) & Region.LETS_LIGHT_BY) != 0;
		boolean openC = (region.cell(c + further) & Region.LETS_LIGHT_BY) != 0;
		boolean openD = (region.cell(d + further) & Region.LETS_LIGHT_BY) != 0;
		int lonely = Additions.FIXED_CORNERS ? b : a;
		int front = index + STEP[side];
		int own = region.cell(outside || !region.traits(front).solid ? front : index);
		float ownShade = region.shade(middle);
		corner(0, cellA, a, cellC, c, openA || openC ? a + STEP[along[2]] : a, own, ownShade);
		corner(1, cellA, a, cellD, d, openA || openD ? a + STEP[along[3]] : a, own, ownShade);
		corner(2, cellB, b, cellC, c, openB || openC ? b + STEP[along[2]] : lonely, own, ownShade);
		corner(3, cellB, b, cellD, d, openB || openD ? b + STEP[along[3]] : lonely, own, ownShade);
	}

	private void corner(int corner, int cellOne, int one, int cellTwo, int two, int between, int own, float ownShade) {
		int cellBetween = region.cell(between) & Region.LIGHT;
		cellOne &= Region.LIGHT;
		cellTwo &= Region.LIGHT;
		own &= Region.LIGHT;
		cornerLight[corner] = (cellOne == 0 ? own : cellOne) + (cellTwo == 0 ? own : cellTwo) + (cellBetween == 0 ? own : cellBetween) + own >> 2 & 0xFF00FF;
		float open = (region.shade(two) + region.shade(one) + region.shade(between) + ownShade) * 0.25F;
		float strength = region.style.occlusion();
		cornerShade[corner] = strength == 1 ? open : 1 - (1 - open) * strength;
	}

	/** Between the corners of the block, light and shade change evenly. */
	private void spread(Baked baked, float brightness) {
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
			int high = (int) ((cornerLight[0] >> 16) * ac + (cornerLight[1] >> 16) * ad + (cornerLight[2] >> 16) * bc + (cornerLight[3] >> 16) * bd);
			int low = (int) ((cornerLight[0] & 255) * ac + (cornerLight[1] & 255) * ad + (cornerLight[2] & 255) * bc + (cornerLight[3] & 255) * bd);
			light[i] = high << 16 | low;
		}
	}
}
