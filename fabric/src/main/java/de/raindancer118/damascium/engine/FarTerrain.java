package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.batch.RingBuffer;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntSupplier;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL40C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;

/**
 * The terrain of Distant Horizons on the graphics card, for shader packs. It is stored in less than a third of the space, and like nearby
 * only those faces are drawn that the last picture has shown or that turn out to be visible against their depth. Nothing is ever missing,
 * see docs/proof/far.md.
 */
public final class FarTerrain {
	/** What Distant Horizons sends as one buffer. */
	public static final class Mesh {
		private final int id;
		private final boolean areTextured;
		private final int[] layers = new int[Layer.COUNT];
		/** Null once {@link #store} is through. */
		private CompletableFuture<FarQuads> packing;
		int first;
		int count;

		private Mesh(int id, boolean areTextured) {
			this.id = id;
			this.areTextured = areTextured;
		}
	}

	/** Where a mesh stands, for the shaders: three numbers and {@link #LISTED}. */
	private static final int PLACE_BYTES = 16;
	private static final int LISTED = 1;
	/** Together with {@link #LISTED}, if its faces have a texture instead of a second color. */
	private static final int TEXTURED = 2;
	/** Blocks that a group of far.csh goes over. */
	private static final int RUN = 64;
	private static final int RUN_BYTES = 8;
	/** At least what every driver allows as the start of a storage buffer. */
	private static final int STORAGE_ALIGN = 256;
	private static final int COMMAND_BYTES = QuadLists.COMMAND_BYTES;
	/** Where a program finds which faces to draw. */
	static final int LIST_BINDING = TerrainPasses.FIRST_STORAGE + 3;
	private static final int FEEDBACK_BINDING = TerrainPasses.FIRST_STORAGE + 5;
	/** Enough for more than Distant Horizons can show at all. Some drivers let a shader see much less. */
	private static final long LEAST_LIMIT = 1L << 30;

	/** Each takes about a megabyte. */
	private static final int MOST_PACKERS = 8;

	private static Boolean isPossible;
	private static FarTerrain only;

	private final int mostEntries = (int) Math.min(Buffer.limit() / FarQuads.BYTES, 1 << 26) / Quads.BLOCK * Quads.BLOCK;
	private final Arena arena = Arena.of(0, Buffer.canGrow(), mostEntries);
	private final Buffer entries = Buffer.large((long) arena.capacity() * FarQuads.BYTES, (long) mostEntries * FarQuads.BYTES);
	private final Buffer blocks = Buffer.large((long) arena.capacity() / Quads.BLOCK * FarQuads.BLOCK_BYTES,
			(long) mostEntries / Quads.BLOCK * FarQuads.BLOCK_BYTES);
	final VisibleQuads visible = new VisibleQuads(pickProgram(), arena.capacity(), mostEntries);
	private final Program cull = cullProgram();
	private final CornerFeedback feedback = new CornerFeedback();
	private final DepthTest depthTest = new DepthTest(feedback);
	/** Without a shader pack nobody moves the corners. */
	private final DepthTest stillTest = new DepthTest(null);
	private final Buffer indices = TerrainRenderer.quadIndices(QuadLists.CHUNK);
	private final int vertexArray = GL45C.glCreateVertexArrays();
	/** Draws and runs of blocks, new in every picture. */
	private final RingBuffer numbers = new RingBuffer(1 << 18);

	private final Buffer places = new Buffer(1 << 12);
	/** What {@link #places} should hold, and what it does. */
	private ByteBuffer newPlaces = buffer(1 << 12);
	private ByteBuffer oldPlaces = buffer(1 << 12);

	/** What other threads are packing. */
	private final ArrayDeque<Mesh> waiting = new ArrayDeque<>();
	private final ArrayDeque<FarQuads> packers = new ArrayDeque<>();
	private final ArrayDeque<Integer> freeIds = new ArrayDeque<>();
	/** The first one is nobody's, see {@link #remove}. */
	private int ids = 1;

	/** One bit for each chunk that is drawn from its blocks, and how many of them there are along each axis. */
	private long[] near = {};
	private int nearSide;

	/** What is drawn next, in this order. */
	final List<Mesh> listed = new ArrayList<>();
	/** Those of the packs, by their number. */
	private final Map<Integer, Program> programs = new HashMap<>();
	private final Vector4f[] planes = Stream.generate(Vector4f::new).limit(6).toArray(Vector4f[]::new);

	private FarTerrain() {
		GL45C.glVertexArrayElementBuffer(vertexArray, indices.id());
	}

	/** The only one. It stays for as long as the game runs, another world or pack finds everything in its place. Only on the render thread. */
	public static FarTerrain get() {
		if (only == null) {
			only = new FarTerrain();
		}
		return only;
	}

	/** Whether this graphics card can do it. */
	public static boolean isPossible() {
		if (isPossible == null) {
			isPossible = ComputeRenderer.supportsPacks() && Buffer.limit() >= LEAST_LIMIT;
		}
		return isPossible;
	}

	/** @return in small steps what compiles the programs, see {@link ProgramPreparation} */
	static List<Runnable> preparation() {
		return List.of(FarTerrain::pickProgram, FarTerrain::cullProgram);
	}

	private static Program pickProgram() {
		return Program.compute("pick", "LOOSE", "FAR");
	}

	private static Program cullProgram() {
		return Program.compute("far", "LOOSE");
	}

	/**
	 * @param isListed whether the draws only name what is visible, or go over all of it
	 * @return what a program needs to find the corners. It declares iris_Place, iris_Color and iris_Extra, and has to be called with
	 * damascium_inputs() before the main function of the pack and with damascium_outputs() after it.
	 */
	public static String inputs(boolean isListed) {
		return (isListed ? "#define DAMASCIUM_LISTED\n" : "") + ShaderTexts.whole("farpack.glsl");
	}

	private static ByteBuffer buffer(int bytes) {
		return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
	}

	/**
	 * Takes the faces out of a buffer that the caller may use for something else afterwards. Other threads pack them, a large mesh would
	 * hold up a picture for milliseconds.
	 *
	 * @param quads how many faces of 64 bytes
	 * @param areTextured whether they have textures from {@link FarTextures}
	 */
	public Mesh add(ByteBuffer data, int quads, boolean areTextured) {
		if (waiting.size() == MOST_PACKERS) {
			store(waiting.pop());
		}
		var mesh = new Mesh(freeIds.isEmpty() ? ids++ : freeIds.pop(), areTextured);
		var copy = MemoryUtil.memAlloc(quads * FarQuads.QUAD_BYTES);
		MemoryUtil.memCopy(MemoryUtil.memAddress(data), MemoryUtil.memAddress(copy), copy.capacity());
		var packer = packers.isEmpty() ? new FarQuads() : packers.pop();
		mesh.packing = CompletableFuture.supplyAsync(() -> {
			try {
				packer.pack(copy, quads, mesh.id, areTextured);
				return packer;
			} finally {
				MemoryUtil.memFree(copy);
			}
		}, Util.backgroundExecutor());
		waiting.add(mesh);
		return mesh;
	}

	public void remove(Mesh mesh) {
		if (mesh.packing != null) {
			packers.push(mesh.packing.join());
			waiting.remove(mesh);
		} else if (mesh.count > 0) {
			visible.listing.account(mesh.layers, -1);
			// The next picture still starts with the faces of this one. In blocks of nobody they are left out
			blocks.clear((long) mesh.first / Quads.BLOCK * FarQuads.BLOCK_BYTES, (long) mesh.count / Quads.BLOCK * FarQuads.BLOCK_BYTES);
			arena.give(mesh.first, mesh.count);
			shrink();
		}
		freeIds.push(mesh.id);
	}

	/** Gives back memory once much of it is empty. */
	private void shrink() {
		int enough = entries.growsInPlace() ? arena.enough() : arena.capacity();
		if (enough < arena.capacity()) {
			arena.shrink(enough);
			entries.shrink((long) enough * FarQuads.BYTES);
		}
	}

	/** Copies what the other threads have packed to the graphics card. */
	private void storeFinished() {
		waiting.removeIf(mesh -> {
			if (!mesh.packing.isDone()) {
				return false;
			}
			store(mesh);
			return true;
		});
	}

	private void store(Mesh mesh) {
		var packer = mesh.packing.join();
		mesh.packing = null;
		packers.push(packer);
		mesh.count = packer.entries().remaining() / FarQuads.BYTES;
		if (mesh.count == 0) {
			return;
		}
		mesh.first = arena.take(mesh.count);
		if (mesh.first < 0) {
			grow(mesh.count);
			mesh.first = arena.take(mesh.count);
		}
		if (mesh.first < 0) {
			mesh.count = 0;
			return;
		}
		entries.write((long) mesh.first * FarQuads.BYTES, packer.entries());
		blocks.write((long) mesh.first / Quads.BLOCK * FarQuads.BLOCK_BYTES, packer.blocks());
		mesh.layers[0] = mesh.count;
		visible.listing.account(mesh.layers, 1);
	}

	private void grow(int count) {
		arena.grow(Arena.grown(arena.capacity(), count, entries.growsInPlace(), mostEntries));
		entries.ensure((long) arena.capacity() * FarQuads.BYTES, true);
		blocks.ensure((long) arena.capacity() / Quads.BLOCK * FarQuads.BLOCK_BYTES, true);
		visible.grow(arena.capacity());
	}

	/**
	 * From the next list on, faces of these chunks are left out, because their blocks are drawn. See docs/proof/horizon.md, 3.
	 *
	 * @param side how many chunks there are along each axis, a power of two of at least 16. The bit of a chunk is at z * side + x, both
	 *        modulo the side
	 */
	public void leaveOut(long[] chunks, int side) {
		near = chunks;
		nearSide = side;
	}

	/** Starts a new list of what to draw. */
	public void beginList() {
		listed.clear();
		storeFinished();
		int bytes = ids * PLACE_BYTES + near.length * Long.BYTES;
		if (newPlaces.capacity() < bytes) {
			newPlaces = buffer(2 * bytes);
		}
		newPlaces.limit(bytes);
		MemoryUtil.memSet(newPlaces.slice(0, bytes), 0);
		newPlaces.putInt(0, ids).putInt(4, nearSide);
		for (int i = 0; i < near.length; i++) {
			newPlaces.putLong(ids * PLACE_BYTES + i * Long.BYTES, near[i]);
		}
	}

	/** @param x of the corner that all places in the mesh are counted from, in the world */
	public void list(Mesh mesh, int x, int y, int z) {
		if (mesh.packing != null) {
			waiting.remove(mesh);
			store(mesh);
		}
		if (mesh.count > 0) {
			listed.add(mesh);
			newPlaces.putInt(mesh.id * PLACE_BYTES, x).putInt(mesh.id * PLACE_BYTES + 4, y).putInt(mesh.id * PLACE_BYTES + 8, z)
					.putInt(mesh.id * PLACE_BYTES + 12, mesh.areTextured ? LISTED | TEXTURED : LISTED);
		}
	}

	private void writePlaces() {
		if (newPlaces.slice(0, newPlaces.limit()).equals(oldPlaces.slice(0, oldPlaces.limit()))) {
			return;
		}
		places.ensure(newPlaces.capacity(), false);
		places.write(0, newPlaces);
		var written = newPlaces;
		newPlaces = oldPlaces;
		oldPlaces = written;
	}

	/**
	 * Draws what is visible of the listed meshes.
	 * @param bindProgram binds the program of the pack with all it needs but the corners, and returns its number
	 * @param depthTexture that it draws into
	 * @param isStill whether the program leaves all corners where they are. Those of shader packs may not
	 */
	public void drawVisible(IntSupplier bindProgram, Matrix4f view, Matrix4f projection, Vec3 camera, int depthTexture, int width,
			int height, boolean isStill) {
		writePlaces();
		if (listed.isEmpty()) {
			return;
		}
		var viewpoint = new Viewpoint(view, projection, camera);
		bindListed(bindProgram, viewpoint, width, height, isStill);
		VisibleQuads.draw(visible.last, 0);
		visible.begin();
		var depthTest = isStill ? stillTest : this.depthTest;
		depthTest.look(depthTexture, width, height, viewpoint);
		cull(viewpoint, depthTest);
		entries.bindStorage(0);
		visible.pick(depthTest, viewpoint);
		bindListed(bindProgram, viewpoint, width, height, isStill);
		VisibleQuads.drawNew(visible.next, 0);
		visible.keep();
		if (!isStill) {
			feedback.update();
		}
		TerrainRenderer.release();
	}

	void bindListed(IntSupplier bindProgram, Viewpoint viewpoint, int width, int height, boolean isStill) {
		var program = bind(bindProgram, viewpoint);
		if (!isStill) {
			feedback.ask(program, 0, viewpoint, width, height);
			feedback.bind(FEEDBACK_BINDING);
		}
		visible.list.bindStorage(LIST_BINDING);
	}

	private Program bind(IntSupplier bindProgram, Viewpoint viewpoint) {
		var program = programs.computeIfAbsent(bindProgram.getAsInt(), Program::of);
		viewpoint.setCamera(program, "damascium_CameraBlock", "damascium_CameraOffset");
		entries.bindStorage(TerrainPasses.FIRST_STORAGE);
		blocks.bindStorage(TerrainPasses.FIRST_STORAGE + 1);
		places.bindStorage(TerrainPasses.FIRST_STORAGE + 2);
		TerrainRenderer.bindVertexArray(vertexArray);
		return program;
	}

	/** Finds the blocks in which something could be visible. */
	private void cull(Viewpoint viewpoint, DepthTest depthTest) {
		int runs = listed.stream().mapToInt(mesh -> (mesh.count / Quads.BLOCK + RUN - 1) / RUN).sum();
		int bytes = runs * RUN_BYTES;
		int offset = numbers.take(bytes, STORAGE_ALIGN);
		long at = numbers.address(offset);
		for (var mesh : listed) {
			int end = (mesh.first + mesh.count) / Quads.BLOCK;
			for (int block = mesh.first / Quads.BLOCK; block < end; block += RUN) {
				MemoryUtil.memPutInt(at, block);
				MemoryUtil.memPutInt(at + 4, Math.min(RUN, end - block));
				at += RUN_BYTES;
			}
		}
		GL30C.glBindBufferRange(GL43C.GL_SHADER_STORAGE_BUFFER, 1, numbers.id(), offset, bytes);
		visible.bindWork();
		blocks.bindStorage(7);
		places.bindStorage(8);
		cull.use();
		cull.set("Total", runs);
		cull.set("Region", visible.listing.blocks);
		var viewProjection = viewpoint.viewProjection(new Matrix4f());
		for (int i = 0; i < planes.length; i++) {
			viewProjection.frustumPlane(i, planes[i]);
		}
		cull.set("Planes", planes);
		depthTest.describe(cull, viewpoint);
		// As ROW in frame.glsl
		int row = 1 << 15;
		GL43C.glDispatchCompute(Math.min(runs, row), (runs + row - 1) / row, 1);
	}

	/**
	 * Draws the listed meshes as they are, for what blends and for the light.
	 * @param bindProgram as for {@link #drawVisible}
	 */
	public void drawAll(IntSupplier bindProgram, Matrix4f view, Matrix4f projection, Vec3 camera) {
		writePlaces();
		if (listed.isEmpty()) {
			return;
		}
		int draws = listed.stream().mapToInt(mesh -> (mesh.count + QuadLists.CHUNK - 1) / QuadLists.CHUNK).sum();
		int offset = numbers.take(draws * COMMAND_BYTES, 4);
		long at = numbers.address(offset);
		for (var mesh : listed) {
			int end = mesh.first + mesh.count;
			for (int first = mesh.first; first < end; first += QuadLists.CHUNK) {
				MemoryUtil.memPutInt(at, 6 * Math.min(QuadLists.CHUNK, end - first));
				MemoryUtil.memPutInt(at + 4, 1);
				MemoryUtil.memPutInt(at + 8, 0);
				MemoryUtil.memPutInt(at + 12, 4 * first);
				MemoryUtil.memPutInt(at + 16, 0);
				at += COMMAND_BYTES;
			}
		}
		bind(bindProgram, new Viewpoint(view, projection, camera));
		GL30C.glBindBuffer(GL40C.GL_DRAW_INDIRECT_BUFFER, numbers.id());
		VisibleQuads.drawIndirect(offset, draws);
		TerrainRenderer.release();
	}

	/**
	 * Another pack comes, and its programs may get the numbers of the old ones.
	 *
	 * @param reshapes whether it makes triangles of its own behind the corners
	 */
	public void restart(boolean reshapes) {
		programs.clear();
		feedback.restart(reshapes);
	}
}
