package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Settings;
import java.util.Arrays;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

/** What {@link FarPainter} draws in one picture, the way the graphics card reads it. */
final class FarDraws {
	/** What needs a pipeline of its own. */
	enum Kind {
		SOLID, PLANTS, CLEAR,
		/** {@link #CLEAR} once more, behind everything that is there and a bit wider. */
		BORDER
	}

	static final int LOOK_BYTES = 112;
	/** How large a block stays for plants, in pixels for each that an edge of far terrain may be off. See docs/proof/horizon.md, 5 */
	private static final float PLANT_PIXELS = 2 / 3F;
	/** How far faces reach over their edges, in pixels in the middle of the picture. See docs/proof/horizon.md, 4. */
	private static final float OVERLAP = 1 / 64F;
	/** Water stands a bit below the top of its blocks, and rounding may move everything a little. */
	private static final float MARGIN = 1 / 4F;
	/** What graphics cards round corners to, in pixels. */
	private static final float SNAP = 1 / 256F;
	/** A face in a section has up to four times four of them. */
	private static final int PARTS = 16;

	private final FarEye sight;
	private final Matrix4f viewProjection = new Matrix4f();
	private final FrustumIntersection frustum = new FrustumIntersection();
	private final float[] numbers = new float[4];
	/** First the numbers of a place and then those of a draw. */
	private final IntList places = new IntList();
	private final IntList commands = new IntList();
	/** For each {@link Kind} where its draws begin and end in {@link #commands}. */
	private final int[] starts = new int[Kind.values().length];
	private final int[] ends = new int[Kind.values().length];
	/** Null between two pictures. */
	private Vec3 camera;
	private float fine;
	/** See {@link CameraPrecision#grazing}. */
	private float grazing;
	/** Whether sides that look away from the camera count as well. */
	private boolean isWhole;
	/** Null if everything stays where it is. */
	private SectionsInView.Movement movement;
	/** See {@link #cutUpTo}. */
	private float cutEnd;

	FarDraws(FarEye sight) {
		this.sight = sight;
	}

	/** Numbers that are written anew each time. */
	private static final class IntList {
		private int[] numbers = new int[1 << 10];
		private int count;

		void add(int number) {
			if (count == numbers.length) {
				numbers = Arrays.copyOf(numbers, 2 * numbers.length);
			}
			numbers[count++] = number;
		}

		void write(long to) {
			MemoryUtil.memIntBuffer(to, count).put(numbers, 0, count);
		}
	}

	/** To be called before anything is added. Only the first time in a picture does something. */
	void begin(Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (this.camera == null) {
			this.camera = camera;
			fine = Math.abs(projection.m11()) * sight.height() / 2 / (PLANT_PIXELS * Settings.get().horizonError);
			grazing = CameraPrecision.grazing(SNAP, sight.height(), Math.abs(projection.m11()));
			frustum.set(projection.mul(view, viewProjection), false);
			places.count = 0;
			commands.count = 0;
			Arrays.fill(starts, 0);
			Arrays.fill(ends, 0);
		}
	}

	/** For what sees all sides of something, like a light. */
	void beginWhole(Matrix4f view, Matrix4f projection, Vec3 camera) {
		begin(view, projection, camera);
		isWhole = true;
	}

	/** Between {@link #begin} and what is added: the pack may move corners and turn faces. */
	void allow(SectionsInView.Movement movement) {
		this.movement = movement;
	}

	/** Draws each face that is up to so many blocks away in parts, see damascium_cut in farpack.glsl. For 0 none of them. */
	void cutUpTo(float blocks) {
		cutEnd = blocks;
	}

	/** The next picture begins anew. */
	void end() {
		camera = null;
		isWhole = false;
		cutEnd = 0;
		movement = null;
	}

	/** Counted from the camera. */
	FrustumIntersection frustum() {
		return frustum;
	}

	/** Adds what the terrain has listed. */
	void add(Kind kind, FarTerrain terrain) {
		starts[kind.ordinal()] = commands.count;
		for (var mesh : terrain.listed) {
			if (mesh.arePlants == (kind == Kind.PLANTS)) {
				add(mesh);
			}
		}
		ends[kind.ordinal()] = commands.count;
	}

	/** Like {@link #add(Kind, FarTerrain)} for {@link Kind#SOLID}, but only what matters for a map of shadows. */
	void add(FarTerrain terrain, FarLight light) {
		starts[Kind.SOLID.ordinal()] = commands.count;
		for (var mesh : terrain.listed) {
			// The first run is all of them
			if (!terrain.near().hides(mesh.runs, 0, mesh.x, mesh.y, mesh.z)) {
				add(mesh, terrain.near(), light);
			}
		}
		ends[Kind.SOLID.ordinal()] = commands.count;
	}

	private void add(FarTerrain.Mesh mesh, NearSections near, FarLight light) {
		float x = (float) (mesh.x - camera.x);
		float y = (float) (mesh.y - camera.y);
		float z = (float) (mesh.z - camera.z);
		int[] runs = mesh.runs;
		int before = commands.count;
		int begin = -1;
		for (int run = FarSight.WORDS; run < runs.length; run += FarSight.WORDS) {
			boolean isDrawn = light.hits(runs, run, x, y, z) && !near.hides(runs, run, mesh.x, mesh.y, mesh.z);
			if (isDrawn && begin < 0) {
				begin = FarSight.begin(runs, run);
			} else if (!isDrawn && begin >= 0) {
				add(mesh, begin, FarSight.begin(runs, run));
				begin = -1;
			}
		}
		if (begin >= 0) {
			add(mesh, begin, mesh.faces() / Quads.BLOCK);
		}
		addPlace(mesh, before);
	}

	private void add(FarTerrain.Mesh mesh) {
		float lowX = (float) (mesh.x + mesh.low[0] - camera.x) - MARGIN;
		float lowY = (float) (mesh.y + mesh.low[1] - camera.y) - MARGIN;
		float lowZ = (float) (mesh.z + mesh.low[2] - camera.z) - MARGIN;
		float highX = (float) (mesh.x + mesh.high[0] - camera.x) + MARGIN;
		float highY = (float) (mesh.y + mesh.high[1] - camera.y) + MARGIN;
		float highZ = (float) (mesh.z + mesh.high[2] - camera.z) + MARGIN;
		float more = mesh.arePlants ? 1 + growth(lowX, lowY, lowZ, highX, highY, highZ) : 0;
		float loose = movement == null ? 0 : movement.reach(mesh.arePlants ? Layer.CUTOUT : Layer.SOLID);
		more += loose;
		if (!frustum.testAab(lowX - more, lowY - loose, lowZ - more, highX + more, highY + more, highZ + more)) {
			return;
		}
		// What has no side may be seen from everywhere
		int visible = isWhole || mesh.arePlants ? -1
				: 1 << FarQuads.WHOLE | seen(lowX - loose, lowY - loose, lowZ - loose, highX + loose, highY + loose, highZ + loose, grazing,
						movement == null ? 0 : movement.tilt(Layer.SOLID));
		int before = commands.count;
		int begin = mesh.nextBegin(visible, 0);
		while (begin != Integer.MAX_VALUE) {
			int end = mesh.endFrom(visible, begin);
			add(mesh, begin, end);
			begin = mesh.nextBegin(visible, end);
		}
		addPlace(mesh, before);
	}

	/** @param before how many numbers the commands had before those of the mesh */
	private void addPlace(FarTerrain.Mesh mesh, int before) {
		if (commands.count > before) {
			places.add(mesh.x);
			places.add(mesh.y);
			places.add(mesh.z);
			places.add(mesh.about);
		}
	}

	/**
	 * @param tilt how far faces may turn, see {@link FaceTilt#of(int)}
	 * @return the sides of a box that may be in the picture, whose places are counted from the eye
	 */
	static int seen(float lowX, float lowY, float lowZ, float highX, float highY, float highZ, float grazing, float tilt) {
		float x = Math.max(-lowX, highX);
		float y = Math.max(-lowY, highY);
		float z = Math.max(-lowZ, highZ);
		// Nobody knows here how large the faces are, but one block is the least
		float behind = 2 * grazing * (x * x + y * y + z * z);
		float behindX = behind + tilt * (y + z);
		float behindY = behind + tilt * (x + z);
		float behindZ = behind + tilt * (x + y);
		return bit(highY > -behindY, FarFaces.DOWN) | bit(lowY < behindY, FarFaces.UP) | bit(highZ > -behindZ, FarFaces.NORTH)
				| bit(lowZ < behindZ, FarFaces.SOUTH) | bit(highX > -behindX, FarFaces.WEST) | bit(lowX < behindX, FarFaces.EAST);
	}

	private static int bit(boolean isSet, int bit) {
		return isSet ? 1 << bit : 0;
	}

	/** @return by how many blocks the plants in a box may grow at most */
	private float growth(float lowX, float lowY, float lowZ, float highX, float highY, float highZ) {
		float x = Math.max(-lowX, highX);
		float y = Math.max(-lowY, highY);
		float z = Math.max(-lowZ, highZ);
		return Math.max(0, (float) Math.sqrt(x * x + y * y + z * z) / fine - 1);
	}

	/** @return how often to draw each face of a mesh, so that the shader can take another part of it each time */
	private int parts(FarTerrain.Mesh mesh) {
		if (cutEnd == 0) {
			return 1;
		}
		double x = Math.max(mesh.x + mesh.low[0] - camera.x, camera.x - mesh.x - mesh.high[0]);
		double z = Math.max(mesh.z + mesh.low[2] - camera.z, camera.z - mesh.z - mesh.high[2]);
		// The shader rounds
		return Math.max(x, z) < cutEnd + 1 ? PARTS : 1;
	}

	/** @param begin and end in blocks of the mesh */
	private void add(FarTerrain.Mesh mesh, int begin, int end) {
		int place = places.count / 4;
		int parts = parts(mesh);
		int last = (mesh.firstBlock() + end) * Quads.BLOCK;
		for (int first = (mesh.firstBlock() + begin) * Quads.BLOCK; first < last; first += QuadLists.CHUNK) {
			int count = Math.min(QuadLists.CHUNK, last - first);
			commands.add(6 * count);
			commands.add(parts);
			commands.add(0);
			commands.add(4 * first);
			commands.add(place);
		}
	}

	/** @return by which angle faces reach over their edges */
	float seam(Matrix4f projection) {
		return OVERLAP * 2 / (sight.height() * Math.abs(projection.m11()));
	}

	/** @return at how many blocks plants stop shrinking */
	float fine() {
		return fine;
	}

	/** What the shaders call Far. */
	void writeLook(long to, Matrix4f projection, NearSections near) {
		var settings = Settings.get();
		FarLook.grade(settings, sight.nearBlocks(), numbers);
		write(to, 4);
		for (int size = 0; size < FarLook.WAVES; size++) {
			FarLook.wave(settings, sight.isPaused(), size, camera, numbers);
			write(to + 16 + 16L * size, 4);
		}
		FarLook.water(settings, numbers);
		write(to + 64, 2);
		MemoryUtil.memPutFloat(to + 72, seam(projection));
		MemoryUtil.memPutFloat(to + 76, fine);
		MemoryUtil.memPutInt(to + 80, near.x);
		MemoryUtil.memPutInt(to + 84, near.y);
		MemoryUtil.memPutInt(to + 88, near.z);
		MemoryUtil.memPutInt(to + 92, near.side);
		MemoryUtil.memPutInt(to + 96, near.height);
		MemoryUtil.memPutInt(to + 100, settings.horizonTextures ? 1 : 0);
	}

	private void write(long to, int count) {
		for (int i = 0; i < count; i++) {
			MemoryUtil.memPutFloat(to + 4L * i, numbers[i]);
		}
	}

	/** @return how large the places and then the commands are */
	int bytes() {
		return placeBytes() + commands.count * Integer.BYTES;
	}

	int placeBytes() {
		return places.count * Integer.BYTES;
	}

	void write(long to) {
		places.write(to);
		commands.write(to + placeBytes());
	}

	boolean isEmpty() {
		return commands.count == 0;
	}

	/** @return how many bytes behind the first place its commands start */
	long start(Kind kind) {
		return placeBytes() + (long) starts[kind.ordinal()] * Integer.BYTES;
	}

	/** @return how many bytes its commands take */
	long length(Kind kind) {
		return (long) (ends[kind.ordinal()] - starts[kind.ordinal()]) * Integer.BYTES;
	}
}
