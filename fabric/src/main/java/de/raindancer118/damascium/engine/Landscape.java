package de.raindancer118.damascium.engine;

import com.google.common.util.concurrent.Uninterruptibles;
import de.raindancer118.damascium.Preset;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.platform.View;
import it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.slf4j.LoggerFactory;

/**
 * The sections around the camera. Notices what changes in the world, finds with {@link Reach} what is worth looking at, and has the
 * workers build it. The same for all versions of Minecraft, {@link Engine} adds the rest.
 */
abstract class Landscape {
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
	/** More of it as long as there are holes behind a camera that stays around. Whoever turns around would see them. */
	private static final int CATCH_UP_SHARE = 4;
	private static final long LEAST_CATCH_UP_NANOS = 250_000;
	private static final int CATCH_UP_THREADS = Math.max(1, Workers.THREADS - 1);
	private static final int LEAST_JOBS = Workers.THREADS * 4;
	private static final int MOST_JOBS = 1024;
	private static final int MOST_UNLISTED = 512;
	/** Up to which square of a distance Minecraft calls a section nearby. */
	private static final int NEARBY = 768;
	private static final Mesh EMPTY = new Mesh();
	private static final ExecutorService SEARCH = Executors.newSingleThreadExecutor(job -> {
		var thread = new Thread(job, "Damascium search");
		thread.setDaemon(true);
		return thread;
	});

	private record Built(Section section, int build, Mesh mesh, Vec3 from) {}

	private record Sorted(Section section, int[] from, int[] quads, int[] marks) {}

	private record Looked(int column, int visit, long[] sight) {}

	final ClientLevel level;
	final Grid grid;
	private final Reach finder;
	private final MeshStyle style;
	final Matrix4f picture = new Matrix4f();
	private final FrustumIntersection inPicture = new FrustumIntersection();
	/** By slot, null for those without anything to know about. */
	final Section[] sections;
	/** Per column how often it got another place, so late results for the old one are recognized. */
	private final int[] visits;
	/** Whether sections beside the picture are as urgent as those in it, because they throw shadows into it. */
	private final boolean everywhere;
	/** What the last search was told about the light */
	private Rays.Light light;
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
	private final BorderColumns edges = new BorderColumns();
	private final ReferenceLinkedOpenHashSet<Section> withBlockEntities = new ReferenceLinkedOpenHashSet<>();
	private final ReferenceLinkedOpenHashSet<Section> sortable = new ReferenceLinkedOpenHashSet<>();
	Reach.Result reach;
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
	/** Whether something was stored since the last {@link #rest} */
	private boolean stored;
	private final SectionCopies copies = new SectionCopies();
	/** The view that nothing in the backlog was in. Until something changes, only what nobody looks at is left of it. */
	private final Matrix4f finished = new Matrix4f();
	private Vec3 finishedFrom;
	/** Per slot what {@link #isInPicture} said in the last bit, and in the others for which picture. */
	private final int[] told;
	/** The same for each column as a whole. If it is out of the picture, all in it are. */
	private final int[] toldOfColumns;
	private final Matrix4f toldFor = new Matrix4f();
	private Vec3 toldFrom;
	private int pictures;
	/** Something in view has to wait, for a worker or for its neighbours. */
	private boolean missing;
	private PrioritizeChunkUpdates hurry = PrioritizeChunkUpdates.NONE;
	/** Slots, only if somebody wants to know. */
	private final IntOpenHashSet changedByPlayer = new IntOpenHashSet();
	/** For the render thread, and only if it has to build something itself. */
	private Mesher own;
	/** Sections in view on their way through the workers, with a shader pack all of them. */
	private int jobs;
	private int spareJobs;
	private int builds;
	private int looks;
	private int mostJobs = LEAST_JOBS;
	private int mostSpareJobs = LEAST_JOBS;
	private final TravelDetector pace = new TravelDetector(System.nanoTime());
	/** Something that nobody looks at has never been built. */
	private boolean holes;
	Vec3 camera = Vec3.ZERO;
	private Frustum view;
	private Vec3 sortedFor = Vec3.ZERO;
	/** Some quads came in an order for a camera that is elsewhere by now. */
	private boolean sortAgain;
	private int sorts;
	private int cameraX = Integer.MIN_VALUE;
	private int cameraY;
	private int cameraZ;
	private boolean cull = true;
	private volatile boolean closed;

	Landscape(ClientLevel level, Grid grid, MeshStyle style, boolean everywhere) {
		this.level = level;
		this.grid = grid;
		this.style = style;
		this.everywhere = everywhere;
		finder = new Reach(grid);
		sections = new Section[grid.slots()];
		visits = new int[grid.slots() / grid.height];
		dirty = new boolean[grid.slots()];
		told = new int[dirty.length];
		toldOfColumns = new int[dirty.length / grid.height];
		foliage = new Foliage(grid);
	}

	// What is up to the version of Minecraft and the graphics card

	/** The section got a new mesh, which may be empty. The old one is gone already. */
	abstract void store(Section section, Mesh mesh);

	/** Nothing of the section gets drawn any more. */
	abstract void free(Section section);

	/** Nobody will ask for it again. */
	void leave(Section section) {}

	/** The translucent quads of a section in another order. */
	abstract void replace(Section section, int[] quads, int[] marks);

	/** @return one number per translucent quad that has to follow it into another order, or null */
	abstract int[] marks(Section section);

	/** @return what throws shadows right now, null without shadows and if everything counts for them */
	abstract Rays.Light light();

	/** @return whether the map of the light is being drawn right now */
	abstract boolean isShadow();

	/** From now on these sections are drawn, if they are in view. */
	abstract void choose(Reach.Result reach, byte[] content);

	/** @return whether the section touches the picture that gets drawn right now */
	abstract boolean isInView(Section section);

	/**
	 * @param chunks the one of the section and its neighbours by row, some may be null.
	 * @param first whether nothing is shown there so far
	 */
	abstract boolean isBuildable(LevelChunk[] chunks, boolean first);

	abstract boolean isLit(Section section);

	/** Whether translucent quads have to be drawn far to near. */
	boolean sorts() {
		return true;
	}

	/** Whether what stands in the section can be seen yet. */
	boolean isShown(Section section) {
		return true;
	}

	/** The blocks of the section get read, whatever changes from now on is not in the next mesh. */
	void reading(Section section) {}

	/** The section looks like it did at the last {@link #reading} now. */
	void shown(Section section) {}

	public void close() {
		closed = true;
		for (var section : sections) {
			if (section != null) {
				release(section);
			}
		}
		spares.forEach(late -> late.mesh.free());
		freeLate();
	}

	/** Meshes that came after the end. */
	private void freeLate() {
		for (var queue : List.of(built, builtSpare)) {
			Built late;
			while ((late = queue.poll()) != null) {
				late.mesh.free();
			}
		}
	}

	/** Before anything of a frame is drawn: what the player will see of it. */
	public void look(Matrix4f view, Matrix4f projection) {
		inPicture.set(projection.mul(view, picture), false);
	}

	/**
	 * @return false if walls hide the box for sure, from the camera or from the light if that is looking. Whether it is in view is another
	 * question. See docs/PROOF.md, lemma 9
	 */
	public boolean mayShow(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		if (reach == null || maxX - minX > 64 || maxY - minY > 64 || maxZ - minZ > 64) {
			return true;
		}
		int toX = SectionPos.posToSectionCoord(maxX);
		int toY = SectionPos.posToSectionCoord(maxY);
		int toZ = SectionPos.posToSectionCoord(maxZ);
		boolean isShadow = isShadow();
		for (int y = SectionPos.posToSectionCoord(minY); y <= toY; y++) {
			for (int z = SectionPos.posToSectionCoord(minZ); z <= toZ; z++) {
				for (int x = SectionPos.posToSectionCoord(minX); x <= toX; x++) {
					int slot = grid.slot(x, y, z);
					if (slot < 0 || grid.state[slot] == Grid.UNKNOWN || (isShadow ? mayThrowShadow(slot) : reach.isVisible(slot))) {
						return true;
					}
				}
			}
		}
		return false;
	}

	private boolean mayThrowShadow(int slot) {
		// Nobody asked about sections without any faces
		return reach.light() == null ? reach.contains(slot)
				: reach.throwsShadow(slot) || grid.content[slot] == 0 && grid.state[slot] == Grid.READY;
	}

	/** @return false if a ball is outside of the picture or behind walls */
	public boolean mayShow(double x, double y, double z, float radius) {
		return inPicture.testSphere((float) (x - camera.x), (float) (y - camera.y), (float) (z - camera.z), radius + 0.05F)
				&& mayShow(x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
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
		if (first < 0 || !isWaiting(first)) {
			return;
		}
		var chunks = chunks(x, z);
		if (!isBuildable(chunks, true)) {
			return;
		}
		if (patient && !BorderColumns.isComplete(i -> chunks[i] != null)) {
			edges.add(x, z, System.nanoTime());
			return;
		}
		for (int i = 0; i < grid.height; i++) {
			int slot = first + i;
			if (!isUnknown(slot)) {
				continue;
			}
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

	/** @return true for a column that never was there, and for one that left again before anybody looked into it */
	private boolean isWaiting(int first) {
		for (int i = 0; i < grid.height; i++) {
			if (isUnknown(first + i)) {
				return true;
			}
		}
		return false;
	}

	private boolean isUnknown(int slot) {
		return grid.state[slot] == Grid.UNKNOWN && !dirty[slot];
	}

	private boolean isEmpty(LevelChunk chunk, int x, int index, int z) {
		return chunk.getSection(index).hasOnlyAir() && !View.hasExtras(level, x, grid.bottom + index, z);
	}

	/** @return the chunk and its neighbours by row, those that are missing are null */
	private LevelChunk[] chunks(int x, int z) {
		var chunks = new LevelChunk[9];
		var source = level.getChunkSource();
		for (int i = 0; i < 9; i++) {
			chunks[i] = source.getChunk(x + i % 3 - 1, z + i / 3 - 1, ChunkStatus.FULL, false);
		}
		return chunks;
	}

	private void sectionChanged(int x, int y, int z) {
		sectionChanged(x, y, z, false);
	}

	/** @param byPlayer whether the player did it, see {@link #hurry} */
	public void sectionChanged(int x, int y, int z, boolean byPlayer) {
		copies.changed(SectionPos.asLong(x, y, z));
		int slot = grid.slot(x, y, z);
		if (slot >= 0 && (grid.state[slot] != Grid.UNKNOWN || dirty[slot])) {
			dirty[slot] = true;
			if (byPlayer && hurry != PrioritizeChunkUpdates.NONE) {
				changedByPlayer.add(slot);
			}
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
			if (section == null || !section.leaves && !section.building) {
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

	private AABB box(int slot) {
		return Section.box(grid.x(slot), grid.y(slot), grid.z(slot));
	}

	private boolean isBuilding(int slot) {
		return sections[slot] != null && sections[slot].building;
	}

	private Section section(int slot) {
		var section = sections[slot];
		return section != null ? section : (sections[slot] = new Section(slot, grid.x(slot), grid.y(slot), grid.z(slot)));
	}

	private void remove(Section section) {
		sections[section.slot] = null;
		section.isGone = true;
		leave(section);
	}

	private void moveColumn(int first, int x, int z) {
		visits[first / grid.height]++;
		for (int i = 0; i < grid.height; i++) {
			var section = sections[first + i];
			if (section != null) {
				release(section);
				remove(section);
			}
			dirty[first + i] = false;
			changedByPlayer.remove(first + i);
		}
		// A new engine finds everything there already
		open(x, z, reach != null);
	}

	/** Whatever a worker is still building for the section comes too late. */
	private void abandon(Section section) {
		section.build++;
		if (section.building) {
			if (section.spare) {
				spareJobs--;
			} else {
				jobs--;
			}
			section.building = false;
		}
	}

	void release(Section section) {
		abandon(section);
		if (section.total > 0 && !closed) {
			free(section);
		}
		section.take(EMPTY);
		sortable.remove(section);
		withBlockEntities.remove(section);
	}

	// Every frame

	/** @param hurry which changes have to be in the picture at once, like Minecraft's option means it */
	public void hurry(PrioritizeChunkUpdates hurry) {
		this.hurry = hurry;
	}

	/** @param cull false for spectators inside of blocks, who see the caves around them */
	public void update(Vec3 position, Frustum frustum, boolean cull) {
		camera = position;
		view = frustum;
		long now = System.nanoTime();
		busyNanos = Math.min((now - lastUpdate) / BUSY_SHARE, MOST_NANOS);
		boolean catchUp = holes && !pace.isTravelling(now);
		spareNanos = Math.clamp((now - lastUpdate) / (catchUp ? CATCH_UP_SHARE : SPARE_SHARE),
				catchUp ? LEAST_CATCH_UP_NANOS : LEAST_SPARE_NANOS, COPY_NANOS);
		Workers.allowSpare(catchUp ? CATCH_UP_THREADS : 1);
		lastUpdate = now;
		int x = SectionPos.posToSectionCoord(position.x);
		int y = SectionPos.posToSectionCoord(position.y);
		int z = SectionPos.posToSectionCoord(position.z);
		if (x != cameraX || z != cameraZ) {
			pace.crossed(now);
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
		var lightNow = light();
		if (light == null ? lightNow != null : light.isOld(lightNow)) {
			light = lightNow;
			searchAgain = true;
			searchNow |= reach != null && reach.light() != null && !reach.light().holdsFor(lightNow);
		}
		edges.open(System.nanoTime(), (columnX, columnZ) -> open(columnX, columnZ, false));
		discover();
		upload();
		buildAtOnce();
		search();
		if (listAgain && reach != null) {
			list();
		}
		schedule(frustum);
		sort();
		if (stored && !pace.isTravelling(now) && isIdle()) {
			stored = false;
			rest();
		}
	}

	/** Everything is built for now. */
	void rest() {}

	private void list() {
		listAgain = false;
		unlisted.clear();
		choose(reach, grid.content);
	}

	/** Lists new sections in view after all. Between {@link #update} and drawing the view may have changed. */
	void listNew() {
		if (unlisted.size() > MOST_UNLISTED || isAnyInView(unlisted)) {
			list();
		}
	}

	private boolean isAnyInView(ArrayList<Section> sections) {
		for (var section : sections) {
			if (isInView(section)) {
				return true;
			}
		}
		return false;
	}

	private void search() {
		if (search != null && (searchNow || search.isDone())) {
			use(search.join());
			search = null;
			if (!reach.holdsFor(camera)) {
				// It was for where the camera has been in the meantime
				searchAgain = true;
				searchNow = true;
			}
		}
		// Without any sight the first one would find everything, and the workers would build it
		if (!searchAgain || search != null || reach == null && looks > 0) {
			return;
		}
		int x = cameraX;
		int y = cameraY;
		int z = cameraZ;
		boolean cull = this.cull;
		var light = this.light;
		search = CompletableFuture.supplyAsync(() -> finder.find(x, y, z, cull, everywhere, light,
				(cx, cz) -> ChunkTrackingView.isInViewDistance(x, z, grid.distance, cx, cz)), SEARCH);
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

	/**
	 * Workers find out which sides of unbuilt sections see each other. Otherwise the search could only advance by one section per build.
	 */
	private void discover() {
		Looked result;
		while ((result = looked.poll()) != null) {
			looks--;
			if (result.visit != visits[result.column]) {
				continue;
			}
			for (int i = 0; i < grid.height; i++) {
				int slot = result.column * grid.height + i;
				if (grid.state[slot] != Grid.READY && (grid.state[slot] == Grid.UNKNOWN || grid.sight[slot] != result.sight[i])) {
					grid.sight[slot] = result.sight[i];
					grid.state[slot] = Grid.WAITING;
					workArrived();
					searchAgain = true;
				}
			}
		}
		for (int first : unseen) {
			var chunk = (LevelChunk) level.getChunkSource().getChunk(grid.x(first), grid.z(first), ChunkStatus.FULL, false);
			if (chunk == null) {
				// Gone again. The next time it arrives counts as the first
				for (int i = 0; i < grid.height; i++) {
					dirty[first + i] &= grid.state[first + i] != Grid.UNKNOWN;
				}
				continue;
			}
			looks++;
			int column = first / grid.height;
			int visit = visits[column];
			Workers.submitFirst(mesher -> {
				var sight = new long[grid.height];
				for (int i = 0; i < sight.length; i++) {
					sight[i] = SectionSight.through(chunk.getSection(i));
				}
				looked.add(new Looked(column, visit, sight));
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
			sorts--;
			if (!section.isGone) {
				section.sorting = false;
				// A rebuild in the meantime brings its own order
				if (section.sortable == order.from) {
					replace(section, order.quads, order.marks);
				}
			}
		}
	}

	/** Those that came into view meanwhile first. */
	private void uploadSpares(long end) {
		int done = 0;
		while (!builtSpare.isEmpty()) {
			spares.add(builtSpare.poll());
			done++;
		}
		mostSpareJobs = Math.clamp(3L * done, LEAST_JOBS, MOST_JOBS);
		if (spares.isEmpty()) {
			return;
		}
		for (var i = spares.iterator(); i.hasNext() && System.nanoTime() < end;) {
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
		if (next.build == next.section.build) {
			next.section.sortedFor = next.from;
			sortAgain |= next.mesh.sortable != null && camera.distanceToSqr(next.from) >= 1;
			accept(next.section, next.mesh);
		}
		next.mesh.free();
	}

	private void accept(Section section, Mesh mesh) {
		release(section);
		int slot = section.slot;
		byte content = (byte) ((mesh.opaque() > 0 ? Grid.HAS_OPAQUE : 0) | (mesh.total > mesh.opaque() ? Grid.HAS_TRANSLUCENT : 0)
				| (mesh.total > 0 && InView.leansOut(mesh.low, mesh.high) ? Grid.LEANS_OUT : 0));
		if (grid.sight[slot] != mesh.sight) {
			searchNow |= grid.state[slot] == Grid.READY && (mesh.sight & ~grid.sight[slot]) != 0;
			searchAgain = true;
			grid.sight[slot] = mesh.sight;
		}
		searchAgain |= !cull && grid.state[slot] != Grid.READY;
		searchAgain |= (content & Grid.LEANS_OUT) != 0 && reach != null && !reach.contains(slot);
		if (grid.content[slot] != content) {
			if (light != null && grid.content[slot] == 0 && grid.state[slot] == Grid.READY) {
				// The light has only been followed to those with faces
				searchAgain = true;
				if (reach != null && reach.lit() != null) {
					reach.lit().add(slot);
				}
			}
			grid.content[slot] = content;
			if (everywhere || reach != null && reach.throwsShadow(slot)) {
				listAgain = true;
			} else {
				unlisted.add(section);
			}
		}
		grid.state[slot] = Grid.READY;
		section.take(mesh);
		store(section, mesh);
		stored = true;
		if (section.sortable != null) {
			sortable.add(section);
		}
		if (section.blockEntities.length > 0) {
			withBlockEntities.add(section);
		}
		shown(section);
		if (section.isEmpty()) {
			remove(section);
		}
	}

	/** Gives the workers the nearest changed sections, those in view first. */
	private void schedule(Frustum frustum) {
		if (!workLeft || reach == null || jobs >= mostJobs) {
			return;
		}
		copies.nextFrame();
		if (!camera.equals(toldFrom) || !picture.equals(toldFor)) {
			toldFrom = camera;
			toldFor.set(picture);
			pictures += 2;
		}
		var later = new ArrayList<Section>();
		int most = everywhere ? mostJobs : mostSpareJobs - spareJobs;
		long end = System.nanoTime() + Math.max(COPY_NANOS, busyNanos);
		boolean isSeen = camera.equals(finishedFrom) && picture.equals(finished);
		missing = false;
		if (!isSeen || most > 0) {
			boolean complete = backlog.each(reach.all(), slot -> dirty[slot] && grid.state[slot] != Grid.UNKNOWN, slot -> {
				if (!isSeen && (isInPicture(slot, frustum) || reach.throwsShadow(slot))) {
					if (!isBuilding(slot)) {
						build(section(slot), false);
					}
					missing |= dirty[slot];
					return !hasEnough(end);
				}
				if (!isBuilding(slot) && later.size() < most) {
					later.add(section(slot));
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
		if (!later.isEmpty()) {
			holes = later.stream().anyMatch(section -> grid.state[section.slot] != Grid.READY);
		}
		long spareEnd = everywhere ? end : System.nanoTime() + spareNanos;
		for (var section : later) {
			build(section, !everywhere);
			if (everywhere ? hasEnough(end) : System.nanoTime() > spareEnd) {
				return;
			}
		}
		workLeft = backlog.size() > 0;
		if (!workLeft) {
			copies.clear();
		}
	}

	/** Thousands are waiting while a world is new, and while the camera stands still each frame asks for the same ones. */
	private boolean isInPicture(int slot, Frustum frustum) {
		int column = slot / grid.height;
		if ((toldOfColumns[column] & -2) != pictures) {
			var box = box(slot);
			toldOfColumns[column] = pictures
					| (frustum.isVisible(box.setMinY(grid.bottom << 4).setMaxY(grid.bottom + grid.height << 4)) ? 1 : 0);
		}
		if ((toldOfColumns[column] & 1) != 0 && (told[slot] & -2) != pictures) {
			told[slot] = pictures | (frustum.isVisible(box(slot)) ? 1 : 0);
		}
		return (toldOfColumns[column] & told[slot] & 1) != 0;
	}

	private boolean hasEnough(long end) {
		return jobs >= mostJobs || jobs >= LEAST_JOBS && System.nanoTime() > end;
	}

	/** What Minecraft would not put off to a later frame either. See docs/PROOF.md, lemma 23 */
	private void buildAtOnce() {
		if (hurry == PrioritizeChunkUpdates.NONE || !workLeft || reach == null) {
			return;
		}
		changedByPlayer.removeIf((int slot) -> !dirty[slot]);
		var urgent = new IntLinkedOpenHashSet(changedByPlayer);
		if (hurry == PrioritizeChunkUpdates.NEARBY) {
			addNearby(urgent);
		}
		if (urgent.isEmpty()) {
			return;
		}
		copies.nextFrame();
		var chosen = new ArrayList<Section>();
		var regions = new ArrayList<Region>();
		for (int slot : urgent) {
			if (grid.state[slot] != Grid.UNKNOWN && reach.contains(slot) && view.isVisible(box(slot))) {
				var section = section(slot);
				var region = read(section);
				if (region != null) {
					chosen.add(section);
					regions.add(region);
				}
			}
		}
		int count = chosen.size();
		if (count == 0) {
			return;
		}
		if (own == null) {
			own = Workers.mesher.get();
		}
		var from = camera;
		var meshes = new Mesh[count];
		var next = new AtomicInteger();
		var left = new CountDownLatch(count);
		Workers.Job job = mesher -> {
			for (int i; (i = next.getAndIncrement()) < count;) {
				try {
					var section = chosen.get(i);
					meshes[i] = mesh(mesher, regions.get(i), section.x, section.y, section.z, from);
				} finally {
					left.countDown();
				}
			}
		};
		// Whoever has time helps, but nothing depends on them
		for (int i = 1; i < Math.min(count, Workers.THREADS + 1); i++) {
			Workers.submitFirst(job);
		}
		job.run(own);
		Uninterruptibles.awaitUninterruptibly(left);
		for (int i = 0; i < count; i++) {
			var mesh = meshes[i] == null ? new Mesh() : meshes[i];
			chosen.get(i).sortedFor = from;
			accept(chosen.get(i), mesh);
			mesh.free();
		}
	}

	private void addNearby(IntSet urgent) {
		var here = BlockPos.containing(camera);
		for (int y = cameraY - 2; y <= cameraY + 2; y++) {
			for (int z = cameraZ - 2; z <= cameraZ + 2; z++) {
				for (int x = cameraX - 2; x <= cameraX + 2; x++) {
					int slot = grid.slot(x, y, z);
					if (slot >= 0 && dirty[slot] && here.distToLowCornerSqr((x << 4) + 8, (y << 4) + 8, (z << 4) + 8) < NEARBY) {
						urgent.add(slot);
					}
				}
			}
		}
	}

	/**
	 * Takes what the workers need to build the section.
	 * @return null if it cannot be built yet, or if there is nothing to build
	 */
	private Region read(Section section) {
		int slot = section.slot;
		var chunks = chunks(section.x, section.z);
		if (!isBuildable(chunks, grid.state[slot] != Grid.READY) || !isLit(section)) {
			return null;
		}
		abandon(section);
		dirty[slot] = false;
		reading(section);
		boolean first = grid.state[slot] != Grid.READY;
		// If something was there, it stays until the workers have what was behind it
		if ((first || section.isEmpty() && grid.sight[slot] == Grid.OPEN)
				&& isEmpty(chunks[4], section.x, section.y - grid.bottom, section.z)) {
			if (first) {
				accept(section, EMPTY);
			} else {
				shown(section);
				remove(section);
			}
			return null;
		}
		builds++;
		return new Region(level, style, section.x, section.y, section.z, chunks, filled(section.x, section.z), copies);
	}

	private void build(Section section, boolean spare) {
		var region = read(section);
		if (region == null) {
			return;
		}
		section.building = true;
		section.spare = spare;
		if (spare) {
			spareJobs++;
		} else {
			jobs++;
		}
		int build = section.build;
		int x = section.x;
		int y = section.y;
		int z = section.z;
		var from = camera;
		Workers.Job job = mesher -> {
			if (!closed) {
				(spare ? builtSpare : built).add(new Built(section, build, mesh(mesher, region, x, y, z, from), from));
				if (closed) {
					freeLate();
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

	/** A failed section stays empty. Without any result it would count as unfinished forever, so this is for errors as well. */
	private static Mesh mesh(Mesher mesher, Region region, int x, int y, int z, Vec3 from) {
		try {
			return mesher.build(region, x, y, z, from);
		} catch (Throwable failure) {
			LoggerFactory.getLogger("Damascium").error("Cannot build section {} {} {}", x, y, z, failure);
			return new Mesh();
		}
	}

	/** Reorders translucent quads after the camera moved: close ones with every block, the rest on entering a new section. */
	private void sort() {
		if (!sorts() || !sortAgain && camera.distanceToSqr(sortedFor) < 1) {
			return;
		}
		sortAgain = false;
		sortedFor = camera;
		for (var section : sortable) {
			if (!isOutOfOrder(section)) {
				continue;
			}
			if (section.sorting) {
				sortAgain = true;
				continue;
			}
			sorts++;
			section.sortedFor = camera;
			section.sorting = true;
			int[] from = section.sortable;
			int[] marks = marks(section);
			float x = (float) (camera.x - (section.x << 4));
			float y = (float) (camera.y - (section.y << 4));
			float z = (float) (camera.z - (section.z << 4));
			Workers.submit(mesher -> {
				int[] to = new int[from.length];
				var order = TranslucentOrder.sort(from, to, from.length / Quads.INTS, x, y, z);
				sorted.add(new Sorted(section, from, to, TranslucentOrder.sort(marks, order)));
			});
		}
	}

	private boolean isOutOfOrder(Section section) {
		var from = section.sortedFor;
		return camera.distanceToSqr(from) >= 1 && (section.box.distanceToSqr(camera) <= 32 * 32
				|| SectionPos.posToSectionCoord(from.x) != SectionPos.posToSectionCoord(camera.x)
				|| SectionPos.posToSectionCoord(from.y) != SectionPos.posToSectionCoord(camera.y)
				|| SectionPos.posToSectionCoord(from.z) != SectionPos.posToSectionCoord(camera.z));
	}

	public void blockEntities(Frustum frustum, Consumer<BlockEntity> consumer) {
		if (reach == null) {
			return;
		}
		for (var section : withBlockEntities) {
			if (reach.isVisible(section.slot) && frustum.isVisible(section.box) && isShown(section)) {
				for (var blockEntity : section.blockEntities) {
					consumer.accept(blockEntity);
				}
			}
		}
	}

	// Questions from Minecraft

	public boolean isReady(BlockPos pos) {
		int slot = grid.slot(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
		return slot >= 0 && grid.state[slot] == Grid.READY && (sections[slot] == null || isShown(sections[slot]));
	}

	/** Like Minecraft means it: nothing in view is missing. Behind the camera the workers may still be busy. */
	public boolean isViewComplete() {
		return edges.isEmpty() && isViewBuilt();
	}

	/** The same, but columns at the edge of the world do not count, where the last neighbours may still come. */
	public boolean isViewBuilt() {
		if (reach == null || looks > 0 || !unseen.isEmpty() || search != null || searchAgain) {
			return false;
		}
		for (int slot : reach.all()) {
			if ((dirty[slot] || isBuilding(slot)) && grid.state[slot] != Grid.UNKNOWN && view.isVisible(box(slot))) {
				return false;
			}
		}
		return true;
	}

	public boolean isIdle() {
		return reach != null && looks == 0 && unseen.isEmpty() && search == null && !searchAgain && !workLeft
				&& jobs + spareJobs + sorts == 0 && edges.isEmpty();
	}

	public int slots() {
		return grid.slots();
	}

	String progress() {
		return String.format("D: %d, %s, jobs %d, %d built", grid.distance, isIdle() ? "idle" : "busy", jobs + spareJobs, builds);
	}
}
