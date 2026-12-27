package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.batch.RingBuffer;
import de.raindancer118.damascium.shading.TerrainPasses;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL40C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;

/**
 * Far terrain on the graphics card, ours and with a shader pack that of Distant Horizons as well. It takes less than a third of the space
 * that Distant Horizons needs for it, and like nearby only those faces are drawn that the last picture has shown or that turn out to be
 * visible against their depth. Nothing is ever missing, see docs/proof/far.md.
 */
public final class FarTerrain {
	/** What came as one buffer. */
	public static final class Mesh {
		private final int id;
		private final boolean areTextured;
		/** {@link #SOLID}, also for what blends, or {@link #PLANTS}. */
		final int layer;
		private final int[] layers = new int[Layer.COUNT];
		/** Null once {@link #store} is through. */
		private CompletableFuture<Packed> packing;
		int first;
		int count;
		/** See {@link FarSight#runs}. */
		private int[] runs;
		/** In the world, where its places are counted from. */
		int x;
		int y;
		int z;

		private Mesh(int id, boolean areTextured, int layer) {
			this.id = id;
			this.areTextured = areTextured;
			this.layer = layer;
		}

		/** @return 0 until they are on the graphics card */
		public int faces() {
			return count;
		}
	}

	private record Place(int first, int count) {}

	/** Faces in the form that the graphics card wants. Whoever has them has to {@link #free} them or give them to {@link #add}. */
	public static final class Packed {
		private final ByteBuffer entries;
		private final ByteBuffer blocks;
		private final int[] runs;

		private Packed(FarQuads from) {
			entries = copy(from.entries());
			blocks = copy(from.blocks());
			runs = FarSight.runs(from.blocks());
		}

		private static ByteBuffer copy(ByteBuffer from) {
			var copy = MemoryUtil.memAlloc(from.remaining());
			MemoryUtil.memCopy(from, copy);
			return copy;
		}

		public void free() {
			MemoryUtil.memFree(entries);
			MemoryUtil.memFree(blocks);
		}
	}

	/** Where a mesh stands, for the shaders: three numbers and {@link #LISTED}. */
	private static final int PLACE_BYTES = 16;
	private static final int LISTED = 1;
	/** Together with {@link #LISTED}, if its faces have a texture instead of a second color. */
	private static final int TEXTURED = 2;
	/** From this bit on, how large its parts are, as an exponent of 2. After that follows one bit for each part that others draw. */
	private static final int PART_SIZE = 8;
	private static final int FINER = 16;
	/**
	 * What {@link #drawVisible} draws with. Each of these binds a program with all it needs but the corners, and returns its number.
	 *
	 * @param plants null if none are listed
	 * @param hasColors whether they write anything besides the depth
	 */
	public record Programs(IntSupplier solid, IntSupplier plants, boolean hasColors) {}

	/**
	 * How to get the same picture. The first one is always there, the others may be null.
	 *
	 * @param ofFaces draw everything at once
	 * @param ofDepth leave out the same pixels and write the same depth, but no color, so that the others only have to work for what is
	 * seen
	 * @param ofPixels color everything that these have marked, without any face, instead of the first ones. See docs/proof/far.md, 5
	 */
	public record Ways(Programs ofFaces, Programs ofDepth, Programs ofPixels) {}

	/** Where a picture is seen from, its size, and whether no pack moves anything in it. */
	record Picture(Viewpoint viewpoint, int width, int height, boolean isStill) {}

	/** What far.csh reads for each group: the first block and how many. */
	private static final int GROUP_BYTES = 8;
	/** At least what every driver allows as the start of a storage buffer. */
	private static final int STORAGE_ALIGN = 256;
	private static final int COMMAND_BYTES = QuadLists.COMMAND_BYTES;
	/** A face in a section has up to four times four of them. */
	private static final int PARTS = 16;
	/** Where a program finds which faces to draw. */
	static final int LIST_BINDING = TerrainPasses.FIRST_STORAGE + 3;
	/** The layers in {@link #visible}, as in fartest.glsl. */
	static final int SOLID = 0;
	static final int PLANTS = 1;
	/** Where they begin in the number of a block. */
	private static final int LAYER_BIT = 27;
	private static final int TEXTURES_BINDING = TerrainPasses.FIRST_STORAGE + 4;
	private static final int FEEDBACK_BINDING = TerrainPasses.FIRST_STORAGE + 5;
	/** Enough for more than Distant Horizons can show at all. Some drivers let a shader see much less. */
	private static final long LEAST_LIMIT = 1L << 30;

	/** So many of the meshes that come in plain bytes are packed at the same time. */
	private static final int MOST_WAITING = 8;
	private static final long CALM_NANOS = 1_000_000_000L;
	/** About so many faces move from one picture to the next, a bit more than a megabyte. */
	private static final int MOST_MOVED = 1 << 16;
	/** One for each thread that has packed something at the same time as others. They take about a megabyte. */
	private static final Queue<FarQuads> PACKERS = new ConcurrentLinkedQueue<>();
	/** How large a block stays for plants, in pixels for each that an edge of far terrain may be off. See docs/proof/horizon.md, 5 */
	private static final float PLANT_PIXELS = 2 / 3F;
	/** How far faces reach over their edges, in pixels in the middle of the picture. See docs/proof/horizon.md, 4. */
	static final float OVERLAP = 1 / 64F;

	private static Boolean isPossible;
	private static FarTerrain only;

	private final int mostEntries = (int) Math.min(Buffer.limit() / FarQuads.BYTES, 1 << 26) / Quads.BLOCK * Quads.BLOCK;
	private final QuadMemory memory = new QuadMemory(0, mostEntries, this::grow);
	final Buffer entries = memory.share(FarQuads.BYTES);
	private final Buffer blocks = Buffer.large(blockBytes(memory.capacity()), blockBytes(mostEntries));
	private final Program pick = pickProgram();
	final VisibleQuads visible = new VisibleQuads(pick, memory.capacity(), mostEntries);
	private final Program cull = cullProgram();
	private final CornerFeedback feedback = new CornerFeedback();
	private final DepthTest depthTest = new DepthTest(feedback);
	/** Without a shader pack nobody moves the corners. */
	private final DepthTest stillTest = new DepthTest(null);
	private final FarSight sight = new FarSight();
	/** What is drawn next without a look at the depth: the first face, how many, and how often. */
	private static final int RANGE = 3;
	private final IntArrayList ranges = new IntArrayList();
	/** Where the terrain nearby makes room for this one, with a shader pack. */
	public final NearEdge edge = new NearEdge();
	/** Whether the depth comes first. */
	private final Trial trial = new Trial();
	private final GpuStopwatch stopwatch = new GpuStopwatch(trial::took);
	/** Whether pixels get their colors without any face once the depth is there. It takes longer if a pack does little for a pixel. */
	private final Trial colorTrial = new Trial();
	private final GpuStopwatch colorStopwatch = new GpuStopwatch(colorTrial::took);
	private final Buffer indices = TerrainRenderer.quadIndices(QuadLists.CHUNK);
	private final int vertexArray = GL45C.glCreateVertexArrays();
	/** Draws and runs of blocks, new in every picture. */
	private final RingBuffer numbers = new RingBuffer(1 << 18);

	private final Buffer textures = new Buffer(1 << 13);
	private final Buffer places = new Buffer(1 << 12);
	private final ListTable table = new ListTable(1 << 12);
	/** What {@link #places} has to hold for the list that is being made. */
	private ByteBuffer newPlaces;

	/** What other threads are packing. */
	private final ArrayDeque<Mesh> waiting = new ArrayDeque<>();
	private final ArrayDeque<Integer> freeIds = new ArrayDeque<>();
	/** What is on the graphics card, by where it begins. */
	private final TreeMap<Integer, Mesh> stored = new TreeMap<>();
	/** Nobody is there any more, but the next picture still starts with what the last one has seen there. */
	private final List<Place> leaving = new ArrayList<>();
	private boolean isTidy = true;
	private long lastStored;
	/** The first one is nobody's, see {@link #remove}. */
	private int ids = 1;

	private NearSections near = NearSections.NONE;

	/** What is drawn next, in this order. */
	final List<Mesh> listed = new ArrayList<>();
	/** How many faces per layer the picture could show at all. */
	private final int[] inSight = new int[Layer.OPAQUE];
	/** Those of the packs, by their number. */
	private final Map<Integer, Program> programs = new HashMap<>();
	private final Vector4f[] planes = Stream.generate(Vector4f::new).limit(6).toArray(Vector4f[]::new);

	private FarTerrain() {
		GL45C.glVertexArrayElementBuffer(vertexArray, indices.id());
	}

	/**
	 * The only one. It stays for as long as the game runs, another world or pack finds everything in its place. Only on the render thread.
	 */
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
		return Stream.concat(Stream.of(FarTerrain::pickProgram, FarTerrain::cullProgram, RingCheck::program),
				NearEdge.preparation().stream()).toList();
	}

	private static Program pickProgram() {
		return Program.compute("pick", "LOOSE", "FAR");
	}

	private static Program cullProgram() {
		return Program.compute("far", "LOOSE", "FAR");
	}

	/**
	 * @param isListed whether the draws only name what is visible, or go over all of it
	 * @param arePlants whether the faces are the sheets of plants
	 * @return what a program needs to find the corners. It declares iris_Place, iris_Color and iris_Extra, and has to be called with
	 * damascium_inputs() before the main function of the pack and with damascium_outputs() after it.
	 */
	public static String inputs(boolean isListed, boolean arePlants) {
		return (isListed ? "#define DAMASCIUM_LISTED\n" : "") + (arePlants ? "#define PLANTS\n" : "") + ShaderTexts.whole("farpack.glsl")
				+ ShaderTexts.whole("pattern.glsl") + ShaderTexts.whole("look.glsl");
	}

	/**
	 * For all faces whose blocks may be drawn in some pixels and not in others. It declares damascium_isShared, whether that is so,
	 * damascium_Ring (see {@link NearEdge#describe}) and ringEnd().
	 */
	public static String sharedInputs() {
		return "#define SHARED\n" + cutInputs() + ShaderTexts.whole("ring.glsl");
	}

	/** For large faces that blend, with a pack that expects single blocks. They are drawn in parts where the player could tell. */
	public static String cutInputs() {
		return "#define CUT\n" + inputs(false, false);
	}

	/** On any thread but the one that draws, a large mesh would hold up a picture for milliseconds. */
	public static Packed pack(FarFaces faces) {
		return pack(packer -> packer.pack(faces));
	}

	private static Packed pack(Consumer<FarQuads> how) {
		var known = PACKERS.poll();
		var packer = known == null ? new FarQuads() : known;
		how.accept(packer);
		var packed = new Packed(packer);
		PACKERS.add(packer);
		return packed;
	}

	/**
	 * Takes the faces out of a buffer that the caller may use for something else afterwards. Other threads pack them.
	 * @param quads how many faces of 64 bytes, without textures
	 */
	public Mesh add(ByteBuffer data, int quads) {
		if (waiting.size() == MOST_WAITING) {
			store(waiting.pop());
		}
		var mesh = mesh(false, SOLID);
		var copy = MemoryUtil.memAlloc(quads * FarQuads.QUAD_BYTES);
		MemoryUtil.memCopy(MemoryUtil.memAddress(data), MemoryUtil.memAddress(copy), copy.capacity());
		mesh.packing = CompletableFuture.supplyAsync(() -> {
			try {
				return pack(packer -> packer.pack(copy, quads));
			} finally {
				MemoryUtil.memFree(copy);
			}
		}, Util.backgroundExecutor());
		waiting.add(mesh);
		return mesh;
	}

	/**
	 * Copies the faces to the graphics card.
	 * @param faces with textures from {@link FarTextures}
	 * @param arePlants whether they are sheets, which can be seen from both sides
	 */
	public Mesh add(Packed faces, boolean arePlants) {
		var mesh = mesh(true, arePlants ? PLANTS : SOLID);
		store(mesh, faces);
		return mesh;
	}

	private Mesh mesh(boolean areTextured, int layer) {
		return new Mesh(freeIds.isEmpty() ? ids++ : freeIds.pop(), areTextured, layer);
	}

	public void remove(Mesh mesh) {
		if (mesh.packing != null) {
			mesh.packing.join().free();
			waiting.remove(mesh);
		} else if (mesh.count > 0) {
			visible.listing.account(mesh.layers, -1);
			leave(mesh);
			if (stored.isEmpty()) {
				visible.forgetAll();
				giveBack();
				memory.tidy();
			}
		}
		freeIds.push(mesh.id);
	}

	private void leave(Mesh mesh) {
		// In blocks of nobody faces are left out
		blocks.clear(blockBytes(mesh.first), blockBytes(mesh.count));
		leaving.add(new Place(mesh.first, mesh.count));
		stored.remove(mesh.first);
	}

	private static long blockBytes(int faces) {
		return (long) faces / Quads.BLOCK * FarQuads.BLOCK_BYTES;
	}

	/** Others may have the places of what is gone, once a picture was drawn without it. See docs/proof/far.md, 3 */
	private void giveBack() {
		if (leaving.isEmpty()) {
			return;
		}
		leaving.forEach(place -> memory.give(place.first, place.count));
		leaving.clear();
		isTidy = false;
	}

	/** Gives back the memory that nobody needs once nothing has come for a while. The driver takes milliseconds for that. */
	private void tidy() {
		if (!isTidy && System.nanoTime() - lastStored > CALM_NANOS) {
			memory.tidy();
			isTidy = true;
			if (memory.hasGaps()) {
				fillGaps();
			}
		}
	}

	/** Moves a few of the last meshes into the gaps between the others. For the next picture they are new. */
	private void fillGaps() {
		int left = MOST_MOVED;
		for (var mesh : List.copyOf(stored.descendingMap().values())) {
			int to = memory.moveBack(mesh.first, mesh.count);
			if (to >= 0) {
				blocks.copyWithin(blockBytes(mesh.first), blockBytes(to), blockBytes(mesh.count));
				leave(mesh);
				mesh.first = to;
				stored.put(to, mesh);
				left -= mesh.count;
				if (left <= 0) {
					return;
				}
			}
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
		var faces = mesh.packing.join();
		mesh.packing = null;
		store(mesh, faces);
	}

	private void store(Mesh mesh, Packed faces) {
		try {
			upload(mesh, faces);
		} finally {
			faces.free();
		}
	}

	private void upload(Mesh mesh, Packed faces) {
		mesh.count = faces.entries.remaining() / FarQuads.BYTES;
		if (mesh.count == 0) {
			return;
		}
		mesh.first = memory.take(mesh.count);
		if (mesh.first < 0) {
			mesh.count = 0;
			return;
		}
		mesh.runs = faces.runs;
		FarQuads.belongTo(mesh.id, faces.blocks);
		entries.write((long) mesh.first * FarQuads.BYTES, faces.entries);
		blocks.write(blockBytes(mesh.first), faces.blocks);
		mesh.layers[mesh.layer] = mesh.count;
		visible.listing.account(mesh.layers, 1);
		stored.put(mesh.first, mesh);
		lastStored = System.nanoTime();
	}

	private void grow(int capacity) {
		blocks.ensure(blockBytes(capacity), true);
		visible.grow(capacity);
	}

	/** From the next list on, faces of these sections are left out, because their blocks are drawn. See docs/proof/horizon.md, 3. */
	public void leaveOut(NearSections near) {
		this.near = near;
	}

	/** Starts a new list of what to draw. */
	public void beginList() {
		listed.clear();
		storeFinished();
		int bytes = ids * PLACE_BYTES + near.bytes();
		newPlaces = table.begin(bytes);
		newPlaces.putInt(0, ids).putInt(4, near.side).putInt(8, near.height);
		near.write(newPlaces, ids * PLACE_BYTES);
	}

	/** @param x of the corner that all places in the mesh are counted from, in the world */
	public void list(Mesh mesh, int x, int y, int z) {
		list(mesh, x, y, z, 0, 1);
	}

	/**
	 * @param finer what to leave out because others are drawn there: of a square of 4 by 4 parts that begins at the corner, one bit for
	 * each, along x first. No face may go from one part into the next
	 * @param part how many blocks each of them is long, a power of 2
	 */
	public void list(Mesh mesh, int x, int y, int z, int finer, int part) {
		if (mesh.packing != null) {
			waiting.remove(mesh);
			store(mesh);
		}
		if (mesh.count > 0) {
			mesh.x = x;
			mesh.y = y;
			mesh.z = z;
			listed.add(mesh);
			newPlaces.putInt(mesh.id * PLACE_BYTES, x).putInt(mesh.id * PLACE_BYTES + 4, y).putInt(mesh.id * PLACE_BYTES + 8, z)
					.putInt(mesh.id * PLACE_BYTES + 12, (mesh.areTextured ? LISTED | TEXTURED : LISTED)
							| Integer.numberOfTrailingZeros(part) << PART_SIZE | finer << FINER);
		}
	}

	private void writePlaces() {
		var changes = table.changes();
		if (changes != null) {
			places.ensure(changes.capacity(), false);
			places.write(0, changes);
		}
	}

	/**
	 * Draws what is visible of the listed meshes, first everything solid and then the plants.
	 *
	 * @param depthTexture that it draws into
	 * @param isStill whether the programs leave all corners where they are. Those of shader packs may not
	 * @param shift as in {@link TerrainPasses#shift}
	 */
	public void drawVisible(Ways ways, Matrix4f view, Matrix4f projection, Vec3 camera, int depthTexture, int width, int height,
			boolean isStill, Vector2f shift) {
		writePlaces();
		if (listed.isEmpty()) {
			return;
		}
		var picture = new Picture(new Viewpoint(view, projection, camera, shift), width, height, isStill);
		feedback.knowShift(shift != null);
		if (!isStill) {
			feedback.beginPicture();
		}
		if (ways.ofDepth == null) {
			findVisible(ways.ofFaces, picture, depthTexture);
		} else {
			drawFaster(ways, picture, depthTexture);
		}
		visible.keep();
		giveBack();
		tidy();
		if (!isStill) {
			feedback.update();
		}
		TerrainRenderer.release();
	}

	/** Either at once, or first the depth and then the colors of what is in front. See docs/PROOF.md, lemma 10 */
	private void drawFaster(Ways ways, Picture picture, int depthTexture) {
		trial.look(picture.viewpoint.view());
		boolean depthFirst = trial.second();
		if (trial.wantsTime()) {
			stopwatch.start(depthFirst);
		}
		if (depthFirst) {
			findVisible(ways.ofDepth, picture, depthTexture);
			colorFaster(ways, picture);
		} else {
			findVisible(ways.ofFaces, picture, depthTexture);
		}
		stopwatch.stop();
	}

	/** Once the depth is there: either every pixel once, or the faces again. */
	private void colorFaster(Ways ways, Picture picture) {
		if (ways.ofPixels == null) {
			drawColors(ways.ofFaces, picture);
			return;
		}
		colorTrial.look(picture.viewpoint.view());
		boolean arePixels = colorTrial.second();
		if (colorTrial.wantsTime()) {
			colorStopwatch.start(arePixels);
		}
		if (arePixels) {
			colorPixels(ways.ofPixels, picture);
		} else {
			drawColors(ways.ofFaces, picture);
		}
		colorStopwatch.stop();
	}

	private void drawColors(Programs with, Picture picture) {
		drawColors(with.solid, SOLID, picture);
		if (with.plants != null) {
			drawColors(with.plants, PLANTS, picture);
		}
		RenderSystem.depthMask(true);
		RenderSystem.depthFunc(GL11C.GL_LEQUAL);
	}

	private void drawColors(IntSupplier bindProgram, int layer, Picture picture) {
		bindListed(bindProgram, layer, picture);
		RenderSystem.depthMask(false);
		RenderSystem.depthFunc(GL11C.GL_EQUAL);
		VisibleQuads.draw(visible.next, layer);
	}

	private void colorPixels(Programs with, Picture picture) {
		RenderSystem.disableDepthTest();
		bind(with.solid, picture.viewpoint, seam(picture));
		GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
		if (with.plants != null) {
			bind(with.plants, picture.viewpoint, seam(picture)).set("damascium_Fine", fine(picture));
			GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
		}
		RenderSystem.enableDepthTest();
	}

	/** Draws what the last picture found, then finds out what else can be seen and draws that. */
	private void findVisible(Programs with, Picture picture, int depthTexture) {
		bindListed(with.solid, SOLID, picture);
		maskColors(with.hasColors);
		VisibleQuads.draw(visible.last, SOLID);
		int most = listed.stream().mapToInt(mesh -> mesh.runs.length / FarSight.WORDS).sum() * GROUP_BYTES;
		int offset = numbers.take(most, STORAGE_ALIGN);
		int groups = writeGroups(picture, numbers.address(offset));
		visible.listing.expect(inSight);
		visible.begin();
		var depthTest = picture.isStill ? stillTest : this.depthTest;
		depthTest.look(depthTexture, picture.width, picture.height, picture.viewpoint);
		if (groups > 0) {
			GL30C.glBindBufferRange(GL43C.GL_SHADER_STORAGE_BUFFER, 1, numbers.id(), offset, (long) groups * GROUP_BYTES);
			cull(picture, depthTest, groups);
		}
		entries.bindStorage(0);
		pick.use();
		describe(pick, picture);
		visible.pick(depthTest, picture.viewpoint);
		bindListed(with.solid, SOLID, picture);
		maskColors(with.hasColors);
		VisibleQuads.drawNew(visible.next, SOLID);
		if (with.plants != null) {
			bindListed(with.plants, PLANTS, picture);
			maskColors(with.hasColors);
			VisibleQuads.draw(visible.next, PLANTS);
		}
		maskColors(true);
	}

	private static void maskColors(boolean areDrawn) {
		RenderSystem.colorMask(areDrawn, areDrawn, areDrawn, areDrawn);
	}

	void bindListed(IntSupplier bindProgram, int layer, Picture picture) {
		var program = bind(bindProgram, picture.viewpoint, seam(picture));
		if (layer == PLANTS) {
			program.set("damascium_Fine", fine(picture));
		}
		if (!picture.isStill) {
			feedback.ask(program, layer, picture.viewpoint, picture.width, picture.height);
			feedback.bind(FEEDBACK_BINDING);
		}
		visible.list.bindStorage(LIST_BINDING);
		if (!picture.isStill) {
			feedback.probe(program, picture.viewpoint);
		}
	}

	/** @param seam by which angle faces reach over their edges */
	private Program bind(IntSupplier bindProgram, Viewpoint viewpoint, float seam) {
		var program = programs.computeIfAbsent(bindProgram.getAsInt(), Program::of);
		viewpoint.setCamera(program, "damascium_CameraBlock", "damascium_CameraOffset");
		program.set("damascium_Seam", seam);
		entries.bindStorage(TerrainPasses.FIRST_STORAGE);
		blocks.bindStorage(TerrainPasses.FIRST_STORAGE + 1);
		places.bindStorage(TerrainPasses.FIRST_STORAGE + 2);
		program.set("damascium_IsTextured", Settings.get().horizonTextures ? 1 : 0);
		FarTextures.upload(textures);
		textures.bindStorage(TEXTURES_BINDING);
		TerrainRenderer.bindVertexArray(vertexArray);
		return program;
	}

	/** Finds the blocks in which something could be visible. */
	private void cull(Picture picture, DepthTest depthTest, int groups) {
		visible.bindWork();
		blocks.bindStorage(7);
		places.bindStorage(8);
		cull.use();
		cull.set("Total", groups);
		cull.set("Region", visible.listing.blocks);
		describe(cull, picture);
		var viewProjection = picture.viewpoint.viewProjection(new Matrix4f());
		for (int i = 0; i < planes.length; i++) {
			viewProjection.frustumPlane(i, planes[i]);
		}
		cull.set("Planes", planes);
		depthTest.describe(cull, picture.viewpoint);
		// As ROW in frame.glsl
		int row = 1 << 15;
		GL43C.glDispatchCompute(Math.min(groups, row), (groups + row - 1) / row, 1);
	}

	/**
	 * Writes the blocks of all runs that may be in the picture, and counts their faces in {@link #inSight}.
	 *
	 * @return how many groups go over them
	 */
	private int writeGroups(Picture picture, long to) {
		float perBlock = picture.isStill ? 0 : feedback.movementPerDistance(picture.viewpoint.projection(), picture.width, picture.height);
		sight.look(picture.viewpoint, perBlock, picture.isStill ? 0 : feedback.tilt.of(Layer.SOLID), grazing(picture), fine(picture));
		long at = to - GROUP_BYTES;
		Arrays.fill(inSight, 0);
		for (var mesh : listed) {
			sight.enter(mesh.x, mesh.y, mesh.z, mesh.layer == PLANTS, picture.isStill ? 0 : feedback.movements[mesh.layer].allowed());
			int[] runs = mesh.runs;
			if (!sight.mayShow(runs, 0)) {
				continue;
			}
			int first = mesh.layer << LAYER_BIT | mesh.first / Quads.BLOCK;
			int begun = 0;
			int before = -1;
			for (int run = FarSight.WORDS; run < runs.length; run += FarSight.WORDS) {
				if (!sight.mayShow(runs, run)) {
					continue;
				}
				int next = run + FarSight.WORDS;
				int begin = FarSight.begin(runs, run);
				int end = next == runs.length ? mesh.count / Quads.BLOCK : FarSight.begin(runs, next);
				if (begin != before || end - begun > FarSight.RUN) {
					at += GROUP_BYTES;
					begun = begin;
					MemoryUtil.memPutInt(at, first + begin);
				}
				MemoryUtil.memPutInt(at + 4, end - begun);
				inSight[mesh.layer] += (end - begin) * Quads.BLOCK;
				before = end;
			}
		}
		return (int) ((at - to) / GROUP_BYTES) + 1;
	}

	/** Tells a test how the corners will be moved. Only faces with textures reach over their edges. */
	private void describe(Program test, Picture picture) {
		test.set("Fine", fine(picture));
		test.set("Grazing", grazing(picture));
		test.set("Seam", listed.stream().anyMatch(mesh -> mesh.areTextured) ? seam(picture) : 0);
	}

	/** @return at how many blocks of distance plants stop shrinking. See docs/proof/horizon.md, 5 */
	private static float fine(Picture picture) {
		float pixels = picture.height * picture.viewpoint.projection().m11() / 2;
		return pixels / (PLANT_PIXELS * Settings.get().horizonError);
	}

	private static float grazing(Picture picture) {
		return FarSight.grazing(DepthTest.SNAP, picture.height, picture.viewpoint.projection().m11());
	}

	private static float seam(Picture picture) {
		return seam(picture.viewpoint, picture.height, OVERLAP);
	}

	/** @return as damascium_Seam, for an overlap in pixels in the middle of a picture with that many lines. See docs/proof/horizon.md, 4 */
	private static float seam(Viewpoint viewpoint, int height, float overlap) {
		return overlap * 2 / (height * viewpoint.projection().m11());
	}

	/**
	 * Draws the listed meshes as they are, for what blends.
	 *
	 * @param cutEnd up to how many blocks away {@link #cutInputs} draws faces in parts, 0 for any other program
	 * @param bindProgram like those of {@link Programs}
	 */
	public void drawAll(IntSupplier bindProgram, Matrix4f view, Matrix4f projection, Vec3 camera, float cutEnd) {
		drawAll(bindProgram, new Viewpoint(view, projection, camera), 0, cutEnd);
	}

	/**
	 * Draws them into a map of shadows, those that matter for it.
	 *
	 * @param cutEnd as in {@link #drawAll}, because a shadow has to be off by as much as what it falls on
	 */
	public void drawForLight(IntSupplier bindProgram, Matrix4f view, Matrix4f projection, Vec3 camera, FarLight light, float cutEnd) {
		ranges.clear();
		for (var mesh : listed) {
			float x = (float) (mesh.x - camera.x);
			float y = (float) (mesh.y - camera.y);
			float z = (float) (mesh.z - camera.z);
			int[] runs = mesh.runs;
			// The first one is all of them
			if (isNear(mesh, 0)) {
				continue;
			}
			int parts = parts(mesh, camera, cutEnd);
			for (int run = FarSight.WORDS; run < runs.length; run += FarSight.WORDS) {
				if (light.hits(runs, run, x, y, z) && !isNear(mesh, run)) {
					int next = run + FarSight.WORDS;
					int begin = Quads.BLOCK * FarSight.begin(runs, run);
					int end = next == runs.length ? mesh.count : Quads.BLOCK * FarSight.begin(runs, next);
					addRange(mesh.first + begin, end - begin, parts);
				}
			}
		}
		writePlaces();
		if (!ranges.isEmpty()) {
			var program = bind(bindProgram, new Viewpoint(view, projection, camera), 0);
			program.set("damascium_Reach", light.reach);
			program.set("damascium_CutEnd", cutEnd);
			drawRanges();
		}
	}

	/** Whether the blocks themselves are drawn wherever a run has faces, so that the shader would leave out all of them. */
	private boolean isNear(Mesh mesh, int run) {
		int first = mesh.runs[run];
		int second = mesh.runs[run + 1];
		int third = mesh.runs[run + 2];
		// Some sides belong to the block before their corner
		return near.containsAll(mesh.x + (first & 0xFFFF) - 1 >> 4, mesh.y + (first >>> 16) - 1 >> 4, mesh.z + (second & 0xFFFF) - 1 >> 4,
				mesh.x + (second >>> 16) >> 4, mesh.y + (third & 0xFFFF) >> 4, mesh.z + (third >>> 16) >> 4);
	}

	/** Like {@link #drawAll}, but in a picture of that height all faces reach over their edges by a part of a pixel. */
	void drawWider(IntSupplier bindProgram, Viewpoint viewpoint, int height, float overlap) {
		drawAll(bindProgram, viewpoint, seam(viewpoint, height, overlap), 0);
	}

	private void drawAll(IntSupplier bindProgram, Viewpoint viewpoint, float seam, float cutEnd) {
		ranges.clear();
		listed.forEach(mesh -> addRange(mesh.first, mesh.count, parts(mesh, viewpoint.camera(), cutEnd)));
		writePlaces();
		if (!ranges.isEmpty()) {
			bind(bindProgram, viewpoint, seam).set("damascium_CutEnd", cutEnd);
			drawRanges();
		}
	}

	/** @return how often to draw each face of a mesh, so that damascium_cut in farpack.glsl can take another part of it each time */
	private static int parts(Mesh mesh, Vec3 camera, float cutEnd) {
		if (cutEnd == 0) {
			return 1;
		}
		int[] all = mesh.runs;
		double x = Math.max(mesh.x + (all[0] & 0xFFFF) - camera.x, camera.x - mesh.x - (all[1] >>> 16));
		double z = Math.max(mesh.z + (all[1] & 0xFFFF) - camera.z, camera.z - mesh.z - (all[2] >>> 16));
		// The shader rounds
		return Math.max(x, z) < cutEnd + 1 ? PARTS : 1;
	}

	/** One command draws as much as possible, but the indices only reach that far. */
	private void addRange(int first, int count, int parts) {
		int last = ranges.size() - RANGE;
		if (last >= 0 && ranges.getInt(last) + ranges.getInt(last + 1) == first && ranges.getInt(last + 1) + count <= QuadLists.CHUNK
				&& ranges.getInt(last + 2) == parts) {
			ranges.set(last + 1, ranges.getInt(last + 1) + count);
			return;
		}
		for (int at = 0; at < count; at += QuadLists.CHUNK) {
			ranges.add(first + at);
			ranges.add(Math.min(QuadLists.CHUNK, count - at));
			ranges.add(parts);
		}
	}

	private void drawRanges() {
		int draws = ranges.size() / RANGE;
		int offset = numbers.take(draws * COMMAND_BYTES, 4);
		long at = numbers.address(offset);
		for (int i = 0; i < ranges.size(); i += RANGE) {
			MemoryUtil.memPutInt(at, 6 * ranges.getInt(i + 1));
			MemoryUtil.memPutInt(at + 4, ranges.getInt(i + 2));
			MemoryUtil.memPutInt(at + 8, 0);
			MemoryUtil.memPutInt(at + 12, 4 * ranges.getInt(i));
			MemoryUtil.memPutInt(at + 16, 0);
			at += COMMAND_BYTES;
		}
		GL30C.glBindBuffer(GL40C.GL_DRAW_INDIRECT_BUFFER, numbers.id());
		VisibleQuads.drawIndirect(offset, draws);
		TerrainRenderer.release();
	}

	/** @return how much memory the faces and what belongs to them take */
	public long bytes() {
		return Stream.concat(Stream.of(entries, blocks, textures, places), visible.buffers()).mapToLong(Buffer::size).sum()
				- memory.emptyBytes();
	}

	/** @param reshapes whether the pack that comes makes triangles of its own behind the corners */
	public void restart(boolean reshapes) {
		feedback.restart(reshapes);
	}

	/** The programs of a pack are gone, and whichever comes next may get their numbers, even {@link FarPainter}'s. */
	public void forgetPrograms() {
		programs.clear();
	}
}
