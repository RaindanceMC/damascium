package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Preset;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.platform.View;
import de.raindancer118.damascium.shading.TerrainPasses;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.slf4j.LoggerFactory;

/**
 * Renders the terrain of one world. Replaces Minecraft's section management: workers build the meshes, {@link Reach}
 * finds the sections worth looking at, {@link Gpu} keeps the geometry and decides what to draw.
 */
public final class Engine {
	/** Keeps one frame from stalling when many meshes finish at once. */
	private static final long UPLOAD_NANOS = 2_000_000;
	/** Copying the blocks for the workers must not hold up a frame either, as soon as they have enough to do. */
	private static final long COPY_NANOS = 1_000_000;
	/** Long frames may spend this part of their time on each of the two, otherwise the workers wait for the next one most of the time. */
	private static final int BUSY_SHARE = 6;
	private static final long MOST_NANOS = 5_000_000;
	/** Whatever nobody looks at gets this part of the time between two frames, but at least a little of it. */
	private static final int SPARE_SHARE = 16;
	private static final long LEAST_SPARE_NANOS = 40_000;
	private static final int LEAST_JOBS = Workers.THREADS * 4;
	private static final int MOST_JOBS = 1024;
	private static final int MOST_UNLISTED = 512;
	private static final ExecutorService SEARCH = Executors.newSingleThreadExecutor(job -> {
		var thread = new Thread(job, "Damascium search");
		thread.setDaemon(true);
		return thread;
	});
	private static Boolean supported;
	private static Engine current;

	private record Built(Section section, int generation, Mesh mesh) {
	}

	private record Sorted(Section section, int generation, int[] from, int[] quads, int[] marks) {
	}

	private record Looked(int first, int generation, long[] sight) {
	}

	private final ClientLevel level;
	private final LevelRenderer renderer;
	private final Grid grid;
	private final Reach finder;
	private final Gpu gpu;
	/** Of the shader pack in use, or null. */
	private final TerrainPasses passes;
	private final int passesVersion;
	private final Style style;
	private final Matrix4f picture = new Matrix4f();
	private final FrustumIntersection inPicture = new FrustumIntersection();
	private final Clouds clouds = new Clouds();
	private final Section[] sections;
	private final boolean[] dirty;
	private final Foliage foliage;
	private int leafDistance = Preset.EVERYWHERE;
	private final ConcurrentLinkedQueue<Built> built = new ConcurrentLinkedQueue<>();
	private final ConcurrentLinkedQueue<Built> builtSpare = new ConcurrentLinkedQueue<>();
	/** Those of them that are waiting for a quiet moment. */
	private final ArrayDeque<Built> spares = new ArrayDeque<>();
	private long lastUpdate = System.nanoTime();
	private long busyNanos;
	private long spareNanos;
	private final ConcurrentLinkedQueue<Sorted> sorted = new ConcurrentLinkedQueue<>();
	private final ConcurrentLinkedQueue<Looked> looked = new ConcurrentLinkedQueue<>();
	/** First slots of columns whose unbuilt sections need to be looked through, so the search gets past them. */
	private final IntOpenHashSet unseen = new IntOpenHashSet();
	private final Edges edges = new Edges();
	private final ReferenceLinkedOpenHashSet<Section> withBlockEntities = new ReferenceLinkedOpenHashSet<>();
	private final ReferenceLinkedOpenHashSet<Section> sortable = new ReferenceLinkedOpenHashSet<>();
	private Reach.Result reach;
	private CompletableFuture<Reach.Result> search;
	private boolean searchAgain = true;
	/** Something that was in the picture already changed so that more is visible now. That must not come a frame late. */
	private boolean searchNow;
	/** Sections in reach got their first quads or lost the last ones. */
	private boolean listAgain;
	/** The same, but nobody has to know before they come into view. */
	private final ArrayList<Section> unlisted = new ArrayList<>();
	private boolean workLeft = true;
	private final Backlog backlog = new Backlog();
	private final Copies copies = new Copies();
	/** The view that nothing in the backlog was in. Until something changes, only what nobody looks at is left of it. */
	private final Matrix4f finished = new Matrix4f();
	private Vec3 finishedFrom;
	/** Something in view has to wait, for a worker or for its neighbours. */
	private boolean missing;
	/** Sections in view on their way through the workers, with a shader pack all of them. */
	private int jobs;
	private int spareJobs;
	private int builds;
	private int looks;
	private int mostJobs = LEAST_JOBS;
	private Vec3 camera = Vec3.ZERO;
	private Frustum view;
	private Vec3 sortedFor = Vec3.ZERO;
	private int cameraX = Integer.MIN_VALUE;
	private int cameraY;
	private int cameraZ;
	private boolean cull = true;
	private volatile boolean closed;

	/** Counts up whenever holes in textures move. */
	private static int holes;
	private int seenHoles;

	private Engine(ClientLevel level, LevelRenderer renderer, int distance, TerrainPasses passes) {
		this.passes = passes;
		passesVersion = passes == null ? 0 : passes.version();
		style = Style.of(passes);
		this.level = level;
		this.renderer = renderer;
		grid = new Grid(distance, level.getMinSection(), level.getSectionsCount());
		finder = new Reach(grid);
		sections = new Section[grid.slots()];
		for (int i = 0; i < sections.length; i++) {
			sections[i] = new Section(i);
		}
		dirty = new boolean[grid.slots()];
		foliage = new Foliage(grid);
		Traits.forget(passes);
		gpu = new Gpu(grid.slots(), passes);
	}

	/** @return null if the graphics card lacks something or the player wants it that way, then Minecraft keeps rendering itself */
	public static Engine create(ClientLevel level, LevelRenderer renderer, int distance) {
		if (supported == null) {
			supported = Gpu.supported();
		}
		return supported && Settings.get().renderer ? new Engine(level, renderer, distance, passes()) : null;
	}

	/** Tells shader packs how the terrain is drawn. Happens by itself with the first world, but they may want to know before. */
	public static void introduce() {
		if (Settings.get().renderer && Gpu.supported() && Gpu.supportsPacks()) {
			PackPainter.introduce();
		}
	}

	private static TerrainPasses passes() {
		if (!Gpu.supportsPacks()) {
			return null;
		}
		PackPainter.introduce();
		return TerrainPasses.current();
	}

	/** @return whether another shader pack, or none, needs other meshes. Then there has to be a new engine. */
	public boolean isOutdated() {
		var now = passes();
		return now != passes || now != null && now.version() != passesVersion;
	}

	/** Before anything of a frame is drawn: what the player will see of it. */
	public void look(Matrix4f view, Matrix4f projection) {
		inPicture.set(projection.mul(view, picture), false);
	}

	/** @return false if walls hide the box for sure. Whether it is in view is another question. See docs/PROOF.md, lemma 9 */
	public boolean mayShow(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		if (reach == null || maxX - minX > 64 || maxY - minY > 64 || maxZ - minZ > 64) {
			return true;
		}
		int toX = SectionPos.posToSectionCoord(maxX);
		int toY = SectionPos.posToSectionCoord(maxY);
		int toZ = SectionPos.posToSectionCoord(maxZ);
		for (int y = SectionPos.posToSectionCoord(minY); y <= toY; y++) {
			for (int z = SectionPos.posToSectionCoord(minZ); z <= toZ; z++) {
				for (int x = SectionPos.posToSectionCoord(minX); x <= toX; x++) {
					int slot = grid.slot(x, y, z);
					if (slot < 0 || grid.state[slot] == Grid.UNKNOWN || reach.contains(slot)) {
						return true;
					}
				}
			}
		}
		return false;
	}

	/** @return false if a ball is outside of the picture or behind walls */
	public boolean mayShow(double x, double y, double z, float radius) {
		return inPicture.testSphere((float) (x - camera.x), (float) (y - camera.y), (float) (z - camera.z), radius + 0.05F) && mayShow(x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
	}

	/** @return the one of the world the player is in, or null if Minecraft draws it */
	public static Engine current() {
		return current;
	}

	public static void show(Engine engine) {
		current = engine;
	}

	/** Other blocks may be visible through a texture now. */
	public static void texturesChanged() {
		holes++;
	}

	public void close() {
		closed = true;
		for (var section : sections) {
			release(section);
		}
		spares.addAll(built);
		spares.addAll(builtSpare);
		spares.forEach(late -> late.mesh.free());
		gpu.delete();
		clouds.delete();
	}

	// World changes

	public void chunkLoaded(int x, int z) {
		for (int dz = -1; dz <= 1; dz++) {
			for (int dx = -1; dx <= 1; dx++) {
				open(x + dx, z + dz, true);
			}
		}
	}

	/**
	 * Makes a column known once its neighbours are loaded. Before that its borders would be built wrong.
	 *
	 * @param patient whether diagonal ones that are missing may still come
	 */
	private void open(int x, int z, boolean patient) {
		int first = grid.slot(x, grid.bottom, z);
		if (first < 0 || grid.state[first] != Grid.UNKNOWN || dirty[first]) {
			return;
		}
		var chunks = chunks(x, z);
		if (chunks == null) {
			return;
		}
		if (patient && !Edges.isComplete(i -> chunks[i] != null)) {
			edges.add(x, z, System.nanoTime());
			return;
		}
		for (int i = 0; i < grid.height; i++) {
			int slot = first + i;
			if (isEmpty(chunks[4], x, i, z)) {
				grid.sight[slot] = Grid.OPEN;
				grid.state[slot] = Grid.READY;
			} else {
				dirty[slot] = true;
				unseen.add(first);
			}
		}
		workArrived();
		searchAgain = true;
	}

	private boolean isEmpty(LevelChunk chunk, int x, int index, int z) {
		return chunk.getSection(index).hasOnlyAir() && !View.hasExtras(level, x, grid.bottom + index, z);
	}

	/** @return the chunk and its neighbours by row, diagonal ones may be missing. Null if it cannot be built */
	private LevelChunk[] chunks(int x, int z) {
		var chunks = new LevelChunk[9];
		var source = level.getChunkSource();
		for (int i = 0; i < 9; i++) {
			chunks[i] = source.getChunk(x + i % 3 - 1, z + i / 3 - 1, ChunkStatus.FULL, false);
		}
		return Edges.isBuildable(i -> chunks[i] != null) ? chunks : null;
	}

	public void sectionChanged(int x, int y, int z) {
		copies.changed(SectionPos.asLong(x, y, z));
		int slot = grid.slot(x, y, z);
		if (slot >= 0 && (grid.state[slot] != Grid.UNKNOWN || dirty[slot])) {
			dirty[slot] = true;
			workArrived();
			if (grid.state[slot] != Grid.READY) {
				unseen.add(slot - slot % grid.height);
			}
		}
	}

	private void leavesChanged(int x, int z, boolean filled) {
		int first = grid.slot(x, grid.bottom, z);
		for (int i = 0; i < grid.height; i++) {
			var section = sections[first + i];
			if (!section.leaves && !section.building) {
				continue;
			}
			int y = grid.bottom + i;
			sectionChanged(x, y, z);
			if (!filled) {
				// Sides next to the solid leaves were left out
				for (var side : Direction.values()) {
					sectionChanged(x + side.getStepX(), y + side.getStepY(), z + side.getStepZ());
				}
			}
		}
	}

	private void moveColumn(int first, int x, int z) {
		for (int i = 0; i < grid.height; i++) {
			var section = sections[first + i];
			release(section);
			section.move(x, grid.bottom + i, z);
			dirty[first + i] = false;
		}
		// A new engine finds everything there already
		open(x, z, reach != null);
	}

	private void release(Section section) {
		if (section.building) {
			if (section.spare) {
				spareJobs--;
			} else {
				jobs--;
			}
			section.building = false;
		}
		if (section.total > 0 && !closed) {
			gpu.free(section);
			section.total = 0;
		}
		section.sortable = null;
		section.sortableMarks = null;
		sortable.remove(section);
		withBlockEntities.remove(section);
		section.blockEntities = Mesh.NO_BLOCK_ENTITIES;
		if (section.globalBlockEntities.length > 0) {
			renderer.updateGlobalBlockEntities(List.of(section.globalBlockEntities), List.of());
			section.globalBlockEntities = Mesh.NO_BLOCK_ENTITIES;
		}
	}

	// Every frame

	/** @param cull false for spectators inside of blocks, who see the caves around them */
	public void update(Vec3 position, Frustum frustum, boolean cull) {
		camera = position;
		view = frustum;
		long now = System.nanoTime();
		busyNanos = Math.min((now - lastUpdate) / BUSY_SHARE, MOST_NANOS);
		spareNanos = Math.clamp((now - lastUpdate) / SPARE_SHARE, LEAST_SPARE_NANOS, COPY_NANOS);
		lastUpdate = now;
		int x = SectionPos.posToSectionCoord(position.x);
		int y = SectionPos.posToSectionCoord(position.y);
		int z = SectionPos.posToSectionCoord(position.z);
		if (x != cameraX || z != cameraZ) {
			grid.center(x, z, this::moveColumn);
		}
		if (x != cameraX || z != cameraZ || leafDistance != Settings.get().leafDistance) {
			leafDistance = Settings.get().leafDistance;
			foliage.look(x, z, leafDistance, this::leavesChanged);
		}
		if (x != cameraX || y != cameraY || z != cameraZ || cull != this.cull) {
			cameraX = x;
			cameraY = y;
			cameraZ = z;
			this.cull = cull;
			searchAgain = true;
			searchNow |= !cull;
		}
		if (reach != null && !reach.holdsFor(position)) {
			searchAgain = true;
			searchNow = true;
		}
		edges.open(System.nanoTime(), (columnX, columnZ) -> open(columnX, columnZ, false));
		look();
		upload();
		search();
		if (listAgain && reach != null) {
			list();
		}
		schedule(frustum);
		sort();
	}

	private void list() {
		listAgain = false;
		unlisted.clear();
		gpu.choose(reach, grid.content, sections);
	}

	private boolean isAnyInView(ArrayList<Section> sections) {
		for (var section : sections) {
			if (gpu.isInView(section)) {
				return true;
			}
		}
		return false;
	}

	private void search() {
		if (search != null && (searchNow || search.isDone())) {
			use(search.join());
			search = null;
		}
		// Without any sight the first one would find everything, and the workers would build it
		if (!searchAgain || search != null || reach == null && looks > 0) {
			return;
		}
		int x = cameraX;
		int y = cameraY;
		int z = cameraZ;
		boolean cull = this.cull;
		search = CompletableFuture.supplyAsync(() -> finder.find(x, y, z, cull, passes != null, (cx, cz) -> ChunkTrackingView.isInViewDistance(x, z, grid.distance, cx, cz)), SEARCH);
		searchAgain = false;
		if (searchNow) {
			searchNow = false;
			use(search.join());
			search = null;
		}
	}

	private void use(Reach.Result result) {
		reach = result;
		workArrived();
		listAgain = true;
	}

	private void workArrived() {
		workLeft = true;
		finishedFrom = null;
		backlog.changed();
	}

	/** Workers find out which sides of unbuilt sections see each other. Otherwise the search could only advance by one section per build. */
	private void look() {
		Looked result;
		while ((result = looked.poll()) != null) {
			looks--;
			if (result.generation != sections[result.first].generation) {
				continue;
			}
			for (int i = 0; i < grid.height; i++) {
				int slot = result.first + i;
				if (grid.state[slot] != Grid.READY && (grid.state[slot] == Grid.UNKNOWN || grid.sight[slot] != result.sight[i])) {
					grid.sight[slot] = result.sight[i];
					grid.state[slot] = Grid.WAITING;
					workArrived();
					searchAgain = true;
				}
			}
		}
		for (int first : unseen) {
			var section = sections[first];
			var chunk = (LevelChunk) level.getChunkSource().getChunk(section.x, section.z, ChunkStatus.FULL, false);
			if (chunk == null) {
				// Gone again. The next time it arrives counts as the first
				for (int i = 0; i < grid.height; i++) {
					dirty[first + i] &= grid.state[first + i] != Grid.UNKNOWN;
				}
				continue;
			}
			looks++;
			int generation = section.generation;
			Workers.submitFirst(mesher -> {
				var sight = new long[grid.height];
				for (int i = 0; i < sight.length; i++) {
					sight[i] = Sight.through(chunk.getSection(i));
				}
				looked.add(new Looked(first, generation, sight));
			});
		}
		unseen.clear();
	}

	private void upload() {
		int done = 0;
		long end = System.nanoTime() + Math.max(UPLOAD_NANOS, busyNanos);
		Built next;
		while ((next = built.poll()) != null) {
			done++;
			accept(next);
			if (System.nanoTime() > end) {
				break;
			}
		}
		uploadSpares(end);
		// Enough for the workers until the next frame, however long that takes
		mostJobs = Math.clamp(3L * done, LEAST_JOBS, MOST_JOBS);
		Sorted order;
		while ((order = sorted.poll()) != null) {
			var section = order.section;
			if (order.generation == section.generation) {
				section.sorting = false;
				// A rebuild in the meantime brings its own order
				if (section.sortable == order.from) {
					gpu.replace(section.base + section.opaque, order.quads, order.marks);
				}
			}
		}
	}

	/** Those that came into view meanwhile first. */
	private void uploadSpares(long end) {
		while (!builtSpare.isEmpty()) {
			spares.add(builtSpare.poll());
		}
		if (spares.isEmpty()) {
			return;
		}
		for (var i = spares.iterator(); i.hasNext() && System.nanoTime() < end; ) {
			var next = i.next();
			if (view.isVisible(next.section.box)) {
				i.remove();
				accept(next);
			}
		}
		long spareEnd = System.nanoTime() + spareNanos;
		while (!spares.isEmpty()) {
			accept(spares.poll());
			if (System.nanoTime() > spareEnd) {
				break;
			}
		}
	}

	private void accept(Built next) {
		if (next.generation == next.section.generation) {
			accept(next.section, next.mesh);
		}
		next.mesh.free();
	}

	private void accept(Section section, Mesh mesh) {
		release(section);
		int slot = section.slot;
		byte content = (byte) ((mesh.opaque() > 0 ? Grid.HAS_OPAQUE : 0) | (mesh.total > mesh.opaque() ? Grid.HAS_TRANSLUCENT : 0));
		if (grid.sight[slot] != mesh.sight) {
			searchNow |= grid.state[slot] == Grid.READY && (mesh.sight & ~grid.sight[slot]) != 0;
			searchAgain = true;
			grid.sight[slot] = mesh.sight;
		}
		searchAgain |= !cull && grid.state[slot] != Grid.READY;
		if (grid.content[slot] != content) {
			grid.content[slot] = content;
			if (passes == null) {
				unlisted.add(section);
			} else {
				// Throws shadows into the picture from anywhere
				listAgain = true;
			}
		}
		grid.state[slot] = Grid.READY;
		section.leaves = mesh.leaves;
		section.total = mesh.total;
		section.opaque = mesh.opaque();
		if (mesh.total > 0) {
			gpu.store(section, mesh);
		}
		// Also for empty ones: the draw list may still contain the slot for a frame
		gpu.describe(section, mesh);
		if (mesh.sortable != null) {
			section.sortable = mesh.sortable;
			section.sortableMarks = mesh.sortableMarks;
			sortable.add(section);
		}
		section.blockEntities = mesh.blockEntities;
		if (mesh.blockEntities.length > 0) {
			withBlockEntities.add(section);
		}
		section.globalBlockEntities = mesh.globalBlockEntities;
		if (mesh.globalBlockEntities.length > 0) {
			renderer.updateGlobalBlockEntities(List.of(), List.of(mesh.globalBlockEntities));
		}
	}

	/** Gives the workers the nearest changed sections, those in view first. */
	private void schedule(Frustum frustum) {
		if (!workLeft || reach == null || jobs >= mostJobs) {
			return;
		}
		copies.nextFrame();
		var later = new ArrayList<Section>();
		int most = passes == null ? LEAST_JOBS - spareJobs : mostJobs;
		long end = System.nanoTime() + Math.max(COPY_NANOS, busyNanos);
		boolean isSeen = camera.equals(finishedFrom) && picture.equals(finished);
		missing = false;
		if (!isSeen || most > 0) {
			boolean complete = backlog.each(reach.all(), slot -> dirty[slot] && grid.state[slot] != Grid.UNKNOWN, slot -> {
				var section = sections[slot];
				if (!isSeen && frustum.isVisible(section.box)) {
					if (!section.building) {
						build(section, false);
					}
					missing |= dirty[slot];
					return !hasEnough(end);
				}
				if (!section.building && later.size() < most) {
					later.add(section);
				}
				return !isSeen || later.size() < most;
			});
			if (!isSeen) {
				if (!complete) {
					return;
				}
				finished.set(picture);
				finishedFrom = missing ? null : camera;
			}
		}
		long spareEnd = passes == null ? System.nanoTime() + spareNanos : end;
		for (var section : later) {
			// With a pack they throw shadows into the picture
			build(section, passes == null);
			if (passes == null ? System.nanoTime() > spareEnd : hasEnough(end)) {
				return;
			}
		}
		workLeft = backlog.size() > 0;
		if (!workLeft) {
			copies.clear();
		}
	}

	private boolean hasEnough(long end) {
		return jobs >= mostJobs || jobs >= LEAST_JOBS && System.nanoTime() > end;
	}

	private void build(Section section, boolean spare) {
		int slot = section.slot;
		var chunks = chunks(section.x, section.z);
		if (chunks == null || !level.getLightEngine().lightOnInSection(SectionPos.of(section.x, section.y, section.z))) {
			return;
		}
		dirty[slot] = false;
		if (isEmpty(chunks[4], section.x, section.y - grid.bottom, section.z)) {
			if (grid.state[slot] != Grid.READY || section.total > 0 || section.blockEntities.length + section.globalBlockEntities.length > 0) {
				accept(section, new Mesh());
			}
			return;
		}
		section.building = true;
		section.spare = spare;
		if (spare) {
			spareJobs++;
		} else {
			jobs++;
		}
		builds++;
		var region = new Region(level, style, section.x, section.y, section.z, chunks, filled(section.x, section.z), copies);
		int generation = section.generation;
		int x = section.x;
		int y = section.y;
		int z = section.z;
		var from = camera;
		Workers.Job job = mesher -> {
			if (!closed) {
				var result = new Built(section, generation, mesh(mesher, region, x, y, z, from));
				if (closed) {
					result.mesh.free();
				} else {
					(spare ? builtSpare : built).add(result);
				}
			}
		};
		if (spare) {
			Workers.submitSpare(job);
		} else {
			Workers.submit(job);
		}
	}

	/** Holes of close leaves show what is behind them, so a close section sees its neighbours as they are. */
	private boolean[] filled(int x, int z) {
		var filled = new boolean[9];
		boolean here = foliage.isFilled(x, z);
		for (int i = 0; i < 9; i++) {
			filled[i] = here && foliage.isFilled(x + i % 3 - 1, z + i / 3 - 1);
		}
		return filled;
	}

	/** A failed section stays empty. Without any result it would count as unfinished forever. */
	private static Mesh mesh(Mesher mesher, Region region, int x, int y, int z, Vec3 from) {
		try {
			return mesher.build(region, x, y, z, from);
		} catch (RuntimeException failure) {
			LoggerFactory.getLogger("Damascium").error("Cannot build section {} {} {}", x, y, z, failure);
			return new Mesh();
		}
	}

	/** Reorders translucent quads after the camera moved: close ones with every block, the rest on entering a new section. */
	private void sort() {
		if (camera.distanceToSqr(sortedFor) < 1) {
			return;
		}
		boolean crossed = SectionPos.of(BlockPos.containing(camera)).asLong() != SectionPos.of(BlockPos.containing(sortedFor)).asLong();
		sortedFor = camera;
		for (var section : sortable) {
			if (section.sorting || !crossed && section.box.distanceToSqr(camera) > 32 * 32) {
				continue;
			}
			section.sorting = true;
			int generation = section.generation;
			int[] from = section.sortable;
			int[] marks = section.sortableMarks;
			float x = (float) (camera.x - (section.x << 4));
			float y = (float) (camera.y - (section.y << 4));
			float z = (float) (camera.z - (section.z << 4));
			Workers.submit(mesher -> {
				int[] to = new int[from.length];
				var order = Blending.sort(from, to, from.length / Quads.INTS, x, y, z);
				sorted.add(new Sorted(section, generation, from, to, Blending.sort(marks, order)));
			});
		}
	}

	public void draw(RenderType type, Matrix4f view, Matrix4f projection, double x, double y, double z) {
		if (reach == null) {
			return;
		}
		var position = new Vec3(x, y, z);
		int layer = Layer.of(type);
		if (passes != null && passes.isShadow()) {
			gpu.drawShadow(layer, view, projection, position, picture);
			return;
		}
		if (layer == Layer.SOLID) {
			if (seenHoles != holes) {
				seenHoles = holes;
				gpu.texturesChanged();
			}
			gpu.look(view, projection, position);
			if (unlisted.size() > MOST_UNLISTED || isAnyInView(unlisted)) {
				list();
			}
			gpu.drawOpaque(view, projection, position);
		} else if (layer == Layer.CUTOUT) {
			gpu.drawLeftovers(view, projection, position);
		} else if (layer >= Layer.OPAQUE) {
			gpu.drawBlended(type, layer, view, projection, position);
		}
	}

	/** @return false if Minecraft has to draw them */
	public boolean drawClouds(Matrix4f view, Matrix4f projection, Vec3 camera, float height, double ticks, Vec3 color, CloudStatus status) {
		return !Mesher.MINECRAFTS_WAY && clouds.draw(view, projection, camera, height, ticks, color, status);
	}

	public void blockEntities(Frustum frustum, Consumer<BlockEntity> consumer) {
		if (reach == null) {
			return;
		}
		for (var section : withBlockEntities) {
			if (reach.contains(section.slot) && frustum.isVisible(section.box)) {
				for (var blockEntity : section.blockEntities) {
					consumer.accept(blockEntity);
				}
			}
		}
	}

	// Questions from Minecraft

	public boolean isReady(BlockPos pos) {
		int slot = grid.slot(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
		return slot >= 0 && grid.state[slot] == Grid.READY;
	}

	/** Like Minecraft means it: nothing in view is missing. Behind the camera the workers may still be busy. */
	public boolean isViewComplete() {
		if (reach == null || looks > 0 || !unseen.isEmpty() || search != null || searchAgain || !edges.isEmpty()) {
			return false;
		}
		for (int slot : reach.all()) {
			if ((dirty[slot] || sections[slot].building) && grid.state[slot] != Grid.UNKNOWN && view.isVisible(sections[slot].box)) {
				return false;
			}
		}
		return true;
	}

	public boolean isIdle() {
		return reach != null && looks == 0 && unseen.isEmpty() && search == null && !searchAgain && !workLeft && jobs + spareJobs == 0 && edges.isEmpty();
	}

	public int drawnSections() {
		return gpu.opaqueCount;
	}

	public int slots() {
		return grid.slots();
	}

	public String statistics() {
		return String.format("Damascium C: %d/%d D: %d, %s, jobs %d, %d built, %,d quads, %d MB", drawnSections(), slots(), grid.distance, isIdle() ? "idle" : "busy", jobs + spareJobs, builds, gpu.quads(), gpu.bytes() >> 20);
	}
}
