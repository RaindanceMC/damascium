package de.raindancer118.damascium.engine;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/**
 * Finds those sections of a list that are in view and writes the draws for them, from their boxes alone. The processor does all of it, so
 * hidden ones are drawn as well. See docs/PROOF.md, lemma 14. The arithmetic is the one of cull.csh.
 */
final class SectionsInView {
	static final int COMMAND_BYTES = 20;
	/** Sides facing the camera fall into at most this many separate runs. */
	private static final int RUNS = 4;
	private static final int ALL_SIDES = (1 << Quads.SIDES) - 1;
	/** How far behind a side something still counts as facing the eye, in blocks. */
	static final float EDGE_ON = 0.001F;
	/** The same for each block of distance times itself. See docs/PROOF.md, lemma 51. */
	static final float GRAZING = 4E-5F;

	/** A section that begins where something is still turned ends up to 48 blocks behind that. */
	static final float BEHIND = 48;

	/** Says how far something may be from where its mesh has it, by layer. */
	interface Movement {
		/** @return in blocks */
		float reach(int layer);

		/** @return see {@link FaceTilt#of(int)} */
		float tilt(int layer);

		/** @return up to how many blocks away */
		default float turnsWithin() {
			return Swaying.FARTHEST;
		}
	}

	private final DrawTable table;
	/** Whether it is a light that looks. */
	private final boolean isForLight;
	/** No fog reaches these, so their program does without it. */
	private final Found clear = new Found();
	private final Found foggy = new Found();
	/** How many of the draws written last are in front of the fog. */
	int fogFreeDraws;

	/** How far corners may move, in blocks, and how far the faces of each layer may turn. See docs/proof/atmosphere.md, lemma 1. */
	private float spare;
	private final float[] tilts = new float[Layer.OPAQUE];
	private boolean isAnyTilted;
	private float turnsUpTo;

	SectionsInView(DrawTable table) {
		this(table, false);
	}

	/**
	 * @param isForLight whether to draw what throws shadows. Light comes through holes, so there most sides count that look away from it,
	 * see docs/PROOF.md, lemma 7
	 */
	SectionsInView(DrawTable table, boolean isForLight) {
		this.table = table;
		this.isForLight = isForLight;
	}

	private static final class Found {
		int[] ids = {};
		/** One bit per side that faces the camera. */
		byte[] sides = {};
		/** The same for faces that may have turned a bit, by layer. Null as long as none do. */
		byte[][] turned;
		int count;

		void clear(int most) {
			if (ids.length < most) {
				ids = new int[most + most / 2];
				sides = new byte[ids.length];
			}
			count = 0;
		}

		void add(int id, int facing) {
			ids[count] = id;
			sides[count++] = (byte) facing;
		}

		void addTurned(int layer, int facing) {
			if (turned == null || turned[layer].length < ids.length) {
				var before = turned;
				turned = new byte[Layer.OPAQUE][ids.length];
				for (int i = 0; before != null && i < before.length; i++) {
					System.arraycopy(before[i], 0, turned[i], 0, before[i].length);
				}
			}
			turned[layer][count - 1] = (byte) facing;
		}
	}

	/** Takes over how far the wind moves things in this picture. */
	void allow(Movement movement) {
		spare = movement.reach(Layer.TRANSLUCENT);
		isAnyTilted = false;
		turnsUpTo = movement.turnsWithin() + BEHIND;
		for (int layer = 0; layer < Layer.OPAQUE; layer++) {
			spare = Math.max(spare, movement.reach(layer));
			tilts[layer] = movement.tilt(layer);
			isAnyTilted |= tilts[layer] > 0;
		}
	}

	/**
	 * Finds the sections in view, in the given order but for those in front of the fog, which come first.
	 *
	 * @param candidates ids, of which the first {@code count} matter. For a light those of {@link ShadowCasters}
	 * @param planes around the view, from the camera
	 * @param eye from the camera, see {@link CameraPrecision#eye}
	 * @param narrowed what may be seen in the same view, or null
	 * @param fogFreeDistance sections count as in front of the fog if no point of them is further away from the camera
	 */
	void find(int[] candidates, int count, Vector4f[] planes, Vec3 camera, Vector3f eye, ViewReach narrowed, float fogFreeDistance) {
		var cubes = new CubeFrustum(planes, spare);
		clear.clear(count);
		foggy.clear(count);
		for (int i = 0; i < count; i++) {
			int id = ShadowCasters.id(candidates[i]);
			int always = ShadowCasters.isWhole(candidates[i]) ? ALL_SIDES : 0;
			float x = (float) (table.x(id) - camera.x);
			float y = (float) (table.y(id) - camera.y);
			float z = (float) (table.z(id) - camera.z);
			// Most are out of view, and this finds nearly all of those without a look at their boxes
			if (!table.leansOut(id) && (!cubes.touches(x + 8, y + 8, z + 8) || narrowed != null && !narrowed.meets(table.slot(id)))) {
				continue;
			}
			int low = table.low(id);
			int high = table.high(id);
			float lowX = x - 8 + (low & 0xFF) / 4F - spare;
			float lowY = y - 8 + (low >> 8 & 0xFF) / 4F - spare;
			float lowZ = z - 8 + (low >> 16 & 0xFF) / 4F - spare;
			float highX = x - 8 + (high & 0xFF) / 4F + spare;
			float highY = y - 8 + (high >> 8 & 0xFF) / 4F + spare;
			float highZ = z - 8 + (high >> 16 & 0xFF) / 4F + spare;
			if (!ViewFrustum.touches(planes, planes.length, lowX, lowY, lowZ, highX, highY, highZ)) {
				continue;
			}
			float awayX = farther(lowX, highX);
			float awayY = farther(lowY, highY);
			float awayZ = farther(lowZ, highZ);
			float farthest = square(awayX) + square(awayY) + square(awayZ);
			float edge = EDGE_ON + GRAZING * farthest;
			int facing = facing(lowX, lowY, lowZ, highX, highY, highZ, eye, edge, edge, edge);
			var found = farthest < fogFreeDistance * fogFreeDistance ? clear : foggy;
			found.add(id, facing | always);
			if (isAnyTilted) {
				awayX = Math.min(awayX + Math.abs(eye.x), turnsUpTo);
				awayY = Math.min(awayY + Math.abs(eye.y), turnsUpTo);
				awayZ = Math.min(awayZ + Math.abs(eye.z), turnsUpTo);
				for (int layer = 0; layer < Layer.OPAQUE; layer++) {
					float edgeX = edge + tilts[layer] * (awayY + awayZ);
					float edgeY = edge + tilts[layer] * (awayX + awayZ);
					float edgeZ = edge + tilts[layer] * (awayX + awayY);
					found.addTurned(layer, facing(lowX, lowY, lowZ, highX, highY, highZ, eye, edgeX, edgeY, edgeZ) | always);
				}
			}
		}
	}

	/** @return one bit per side that may face the eye. The last three numbers say how far behind a side it still may. */
	static int facing(float lowX, float lowY, float lowZ, float highX, float highY, float highZ, Vector3f eye, float edgeX,
			float edgeY, float edgeZ) {
		return 1 << Quads.ANY | (highY > eye.y - edgeY ? 1 << Quads.DOWN : 0) | (highX > eye.x - edgeX ? 1 << Quads.WEST : 0)
				| (highZ > eye.z - edgeZ ? 1 << Quads.NORTH : 0) | (lowY < eye.y + edgeY ? 1 << Quads.UP : 0)
				| (lowZ < eye.z + edgeZ ? 1 << Quads.SOUTH : 0) | (lowX < eye.x + edgeX ? 1 << Quads.EAST : 0);
	}

	private static float farther(float low, float high) {
		return Math.max(-low, high);
	}

	private static float square(float value) {
		return value * value;
	}

	/** @return room for how many draws {@link #write} needs */
	int mostDraws(int layer) {
		int sections = clear.count + foggy.count;
		return layer < Layer.OPAQUE ? RUNS * sections : sections;
	}

	/**
	 * Writes the draws of one layer for the sections found last.
	 *
	 * @param to where they go, {@link #COMMAND_BYTES} each
	 * @return how many there are
	 */
	int write(int layer, long to) {
		return write(layer, to, 0);
	}

	/**
	 * The same for {@code glMultiDrawElementsBaseVertex}, which wants the lengths of all draws in one array and the first vertices in
	 * another.
	 *
	 * @param firstVertices where those go, in bytes from where the lengths go. 0 for whole commands
	 */
	int write(int layer, long to, long firstVertices) {
		int size = firstVertices == 0 ? COMMAND_BYTES : 4;
		long behind = write(clear, layer, to, firstVertices);
		fogFreeDraws = (int) ((behind - to) / size);
		return (int) ((write(foggy, layer, behind, firstVertices) - to) / size);
	}

	/** @return where the next draw goes */
	private long write(Found found, int layer, long to, long firstVertices) {
		long at = to;
		byte[] sides = layer < Layer.OPAQUE && isAnyTilted && found.turned != null ? found.turned[layer] : found.sides;
		for (int i = 0; i < found.count; i++) {
			int id = found.ids[i];
			int groups = DrawTable.groups(id, layer);
			at = layer < Layer.OPAQUE ? writeRuns(at, id, groups, sides[i] | table.emptySides(id, layer) | leaks(id, layer), firstVertices)
					: put(at, groups, groups + 1, id, firstVertices);
		}
		return at;
	}

	/** @return the sides that a light needs in any case */
	private int leaks(int id, int layer) {
		return !isForLight ? 0 : layer == Layer.SOLID ? table.leaks(id) : ALL_SIDES;
	}

	/**
	 * One draw for each run of sides next to each other that face the camera.
	 *
	 * @param groups where those of the layer begin
	 * @param facing one bit per side. Those without quads may have one as well, so they do not split a run
	 */
	private long writeRuns(long at, int id, int groups, int facing, long firstVertices) {
		while (facing != 0) {
			// Adding to the lowest bit carries on up to the first side that is not part of the run
			int rest = facing + (facing & -facing);
			at = put(at, groups + Integer.numberOfTrailingZeros(facing), groups + Integer.numberOfTrailingZeros(rest), id, firstVertices);
			facing &= rest;
		}
		return at;
	}

	/** Writes one draw for the groups from one up to another, unless they are empty. */
	private long put(long at, int from, int to, int id, long firstVertices) {
		int first = table.start(from);
		int quads = table.start(to) - first;
		if (quads == 0) {
			return at;
		}
		MemoryUtil.memPutInt(at, 6 * quads);
		if (firstVertices != 0) {
			MemoryUtil.memPutInt(at + firstVertices, 4 * first);
			return at + 4;
		}
		MemoryUtil.memPutInt(at + 4, 1);
		MemoryUtil.memPutInt(at + 8, 0);
		MemoryUtil.memPutInt(at + 12, 4 * first);
		MemoryUtil.memPutInt(at + 16, id);
		return at + COMMAND_BYTES;
	}
}
