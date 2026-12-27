package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.device.GpuOutOfMemoryException;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Far terrain on the graphics card. It takes less than a third of the space that Distant Horizons needs for it. What is behind the camera
 * or looks away from it is left out in runs of faces, because each mesh has its faces sorted by their side. See docs/proof/far.md, 1.
 */
public final class FarTerrain {
	/** Faces in the form that the graphics card wants. Whoever has them has to {@link #free} them or give them to {@link #add}. */
	public static final class Packed {
		private final FarPacking faces;

		private Packed(FarPacking faces) {
			this.faces = faces;
		}

		public void free() {
			faces.free();
		}
	}

	/** What came as one {@link Packed}. */
	public static final class Mesh {
		final boolean arePlants;
		/** Its place in {@link MeshPlaces}. */
		private int id;
		private int first;
		private int count;
		/** For each side of its faces the first block with some of them, and the one behind the last. */
		final int[] begins = new int[FarPacking.SIDES];
		final int[] ends = new int[FarPacking.SIDES];
		/** The box around its faces. */
		final int[] low = new int[3];
		final int[] high = new int[3];
		/** See {@link FarSight#runs}. */
		int[] runs = {};
		/** Where the corner stands that its faces are counted from, in the world. */
		int x;
		int y;
		int z;
		/** What the shaders know of it besides that, see isFiner in far.vsh. */
		int about;

		Mesh(boolean arePlants) {
			this.arePlants = arePlants;
		}

		/** @return 0 if there was no room for them */
		public int faces() {
			return count;
		}

		int firstBlock() {
			return first / Quads.BLOCK;
		}

		/**
		 * @param visible one bit for each side that counts
		 * @return the first block from there on with any of them, or the largest number for none. Faces that let light through are not
		 * sorted by their side
		 */
		int nextBegin(int visible, int from) {
			int begin = Integer.MAX_VALUE;
			for (int side = 0; side < FarPacking.SIDES; side++) {
				if ((visible >> side & 1) != 0 && ends[side] > from) {
					begin = Math.min(begin, Math.max(begins[side], from));
				}
			}
			return begin;
		}

		/** @return the block behind the last one that belongs to {@link #nextBegin} without a gap */
		int endFrom(int visible, int begin) {
			int end = begin;
			int before;
			do {
				before = end;
				for (int side = 0; side < FarPacking.SIDES; side++) {
					if ((visible >> side & 1) != 0 && begins[side] <= end) {
						end = Math.max(end, ends[side]);
					}
				}
			} while (end > before);
			return end;
		}
	}

	/** The sections whose blocks are drawn, on the graphics card. */
	private static final class NearTable {
		private GpuBuffer buffer;
		private NearSections sent;
		/** How many were in there by then. More of them come to the same object. */
		private int additions;

		boolean holds(NearSections near) {
			return near == sent && near.additions() == additions;
		}
	}

	/** Less is not worth the trouble. */
	private static final int LEAST_LIMIT = 1 << 22;
	/** Vertices are counted with 32 bits, and each face has four. */
	private static final int MOST_ENTRIES = 1 << 26;
	/** From this bit on, how large the parts of a mesh are, as an exponent of 2. After that follows a bit for each one that others draw. */
	private static final int PART_SIZE = 8;
	private static final int FINER = 16;
	private static final int USAGE = GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER;

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");

	private static FarTerrain only;

	private final GpuDevice device = RenderSystem.getDevice();
	private final ComputeDevice card = ComputeDevice.of(device);
	private final Uploads uploads = new Uploads(device, card);
	private final int mostEntries = limit(device) / Quads.BLOCK * Quads.BLOCK;
	private final GrowingBuffer places = new GrowingBuffer("Damascium far faces", device, card, (long) mostEntries * FarPacking.PLACE_BYTES,
			USAGE);
	/** The last number of each entry. */
	private final GrowingBuffer looks = new GrowingBuffer("Damascium far looks", device, card, (long) mostEntries * FarPacking.LOOK_BYTES,
			USAGE);
	/** Null with Vulkan, where no pack draws. */
	private final MeshPlaces owners = DirectDraws.isPossible() ? new MeshPlaces(device, uploads, mostEntries) : null;
	private final Arena arena = Arena.of(0, places.isPaged(), mostEntries);
	private GpuBuffer textures;
	/**
	 * With a shader pack, a picture needs three in turn: for faces that show the blocks in some pixels, for all others, and for shadows.
	 */
	private final NearTable[] nearTables = {new NearTable(), new NearTable(), new NearTable()};
	private int table;

	private NearSections near = NearSections.NONE;
	/** Where the terrain nearby makes room for this one, with a shader pack. */
	public final NearEdge edge = new NearEdge();
	/** What is drawn next, in this order. */
	final List<Mesh> listed = new ArrayList<>();

	private FarTerrain() {
		if (!growAll(arena.capacity())) {
			places.close();
			looks.close();
			if (owners != null) {
				owners.close();
			}
			throw new GpuOutOfMemoryException("No room for anything far away");
		}
	}

	private boolean growAll(int capacity) {
		return places.grow((long) capacity * FarPacking.PLACE_BYTES) && looks.grow((long) capacity * FarPacking.LOOK_BYTES)
				&& (owners == null || owners.grow(capacity));
	}

	/** The only one. It stays for as long as the game runs. Only on the render thread. */
	public static FarTerrain get() {
		if (only == null) {
			only = new FarTerrain();
		}
		return only;
	}

	/** @return whether there is one now. Without memory for it, whoever wants to draw has to ask again later */
	public static boolean open() {
		try {
			return get() != null;
		} catch (RuntimeException failure) {
			tell(failure);
			return false;
		}
	}

	private static void tell(RuntimeException failure) {
		ComputeDevice.requireFull(failure);
		LOG.warn("The graphics card has no memory left, so nothing is drawn beyond the render distance in this world: {}",
				failure.getMessage());
	}

	/**
	 * Something of this picture could not be sent, and everything after it was not. All meshes have to be removed.
	 *
	 * @param failure thrown again if the reason was not the memory of the graphics card
	 */
	public void startOver(RuntimeException failure) {
		tell(failure);
		uploads.forget();
		FarTextures.sendAgain();
		for (var table : nearTables) {
			table.sent = null;
		}
		if (owners != null) {
			owners.sendAll();
		}
	}

	private static int limit(GpuDevice device) {
		return (int) Math.min(MOST_ENTRIES, Math.min(Version.texels(device), Game.largestBuffer(device) / FarPacking.PLACE_BYTES));
	}

	/** Whether this graphics card can do it. */
	public static boolean isPossible() {
		var device = RenderSystem.tryGetDevice();
		return device != null && limit(device) >= LEAST_LIMIT;
	}

	/** On any thread but the one that draws, a large mesh would hold up a picture for milliseconds. */
	public static Packed pack(FarFaces faces) {
		return new Packed(new FarPacking(faces));
	}

	/**
	 * Copies the faces to the graphics card.
	 * @param faces with textures from {@link FarTextures}
	 * @param arePlants whether they are sheets, which can be seen from both sides
	 */
	public Mesh add(Packed faces, boolean arePlants) {
		return add(faces.faces, arePlants);
	}

	/**
	 * Copies faces of Distant Horizons to the graphics card.
	 * @param corners as {@link FarQuads#pack} wants them, four for each
	 */
	public Mesh add(ByteBuffer corners, int count) {
		return add(new FarPacking(corners, count), false);
	}

	private Mesh add(FarPacking faces, boolean arePlants) {
		var mesh = new Mesh(arePlants);
		try {
			store(mesh, faces);
		} finally {
			faces.free();
		}
		return mesh;
	}

	public void remove(Mesh mesh) {
		if (mesh.count > 0) {
			arena.give(mesh.first, mesh.count);
			if (owners != null) {
				owners.remove(mesh.id);
			}
			if (places.isPaged()) {
				arena.shrink(arena.enough());
				places.shrink((long) arena.capacity() * FarPacking.PLACE_BYTES);
				looks.shrink((long) arena.capacity() * FarPacking.LOOK_BYTES);
			}
		}
	}

	private void store(Mesh mesh, FarPacking faces) {
		int count = faces.count;
		if (count == 0) {
			return;
		}
		int first = arena.take(count);
		if (first < 0) {
			first = grow(count) ? arena.take(count) : -1;
		}
		if (first < 0) {
			return;
		}
		mesh.first = first;
		mesh.count = count;
		faces.describe(mesh);
		uploads.add(faces.places, places.get(), (long) first * FarPacking.PLACE_BYTES);
		uploads.add(faces.looks, looks.get(), (long) first * FarPacking.LOOK_BYTES);
		if (owners != null) {
			mesh.id = owners.add(first, count);
		}
	}

	/** @return false if there is no room for more */
	private boolean grow(int count) {
		int larger = Arena.grown(arena.capacity(), count, places.isPaged(), mostEntries);
		if (larger == arena.capacity()) {
			return false;
		}
		uploads.flush();
		if (!growAll(larger)) {
			return false;
		}
		arena.grow(larger);
		return true;
	}

	/** From the next picture on, faces of these sections are left out, because their blocks are drawn. See docs/proof/horizon.md, 3. */
	public void leaveOut(NearSections near) {
		this.near = near;
	}

	/** Starts a new list of what to draw. */
	public void beginList() {
		listed.clear();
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
		if (mesh.count > 0) {
			mesh.x = x;
			mesh.y = y;
			mesh.z = z;
			mesh.about = Integer.numberOfTrailingZeros(part) << PART_SIZE | finer << FINER;
			listed.add(mesh);
			if (owners != null) {
				owners.put(mesh.id, x, y, z, mesh.about);
			}
		}
	}

	/**
	 * To be called at the end of each picture. Distant Horizons hands over faces in any of them, also where none are drawn, and what waits
	 * in {@link Uploads} does not outlive the picture.
	 */
	public static void sendRest() {
		if (only != null) {
			only.uploads.flush();
		}
	}

	/** Sends everything that the next picture needs. Not while a render pass is open. */
	void flush() {
		var changes = FarTextures.changes();
		if (changes != null) {
			textures = room(textures, "Damascium far textures", changes.remaining());
			uploads.add(changes, textures, 0);
		}
		for (int i = 0; i < nearTables.length && !nearTables[table].holds(near); i++) {
			table = (table + 1) % nearTables.length;
		}
		if (!nearTables[table].holds(near)) {
			// The one that was used before all others
			table = (table + 1) % nearTables.length;
			send(near, nearTables[table]);
		}
		if (owners != null) {
			owners.send();
		}
		uploads.flush();
	}

	private void send(NearSections near, NearTable to) {
		var table = ByteBuffer.allocateDirect(near.bytes()).order(ByteOrder.nativeOrder());
		near.write(table, 0);
		to.buffer = room(to.buffer, "Damascium near sections", table.capacity());
		to.sent = near;
		to.additions = near.additions();
		uploads.add(table, to.buffer, 0);
	}

	private GpuBuffer room(GpuBuffer buffer, String name, int bytes) {
		if (buffer != null && buffer.size() >= bytes) {
			return buffer;
		}
		var larger = ComputeDevice.buffer(device, name, USAGE | GpuBuffer.USAGE_COPY_DST,
				Integer.highestOneBit(Math.max(bytes, 1 << 12) - 1) << 1);
		if (buffer != null) {
			uploads.flush();
			buffer.close();
		}
		return larger;
	}

	GpuBuffer places() {
		return places.get();
	}

	GpuBuffer looks() {
		return looks.get();
	}

	/** Which mesh each face belongs to. Not with Vulkan. */
	MeshPlaces owners() {
		return owners;
	}

	/** See {@link FarTextures}. */
	GpuBuffer textures() {
		return textures;
	}

	/** See {@link NearSections#write}. */
	GpuBuffer nearTable() {
		return nearTables[table].buffer;
	}

	/** Which sections {@link #nearTable()} knows. */
	NearSections near() {
		return near;
	}

	/** @return how much all programs together have left of the card, in bytes. If nobody knows, there is always enough */
	public long left() {
		var memory = card == null ? null : card.memory();
		return memory == null ? VideoMemory.left() : VideoMemory.left(memory.all(), memory.free());
	}

	/** @return how many bytes it takes on the graphics card */
	public long bytes() {
		return places.bytes() + looks.bytes() + (owners == null ? 0 : owners.bytes());
	}
}
