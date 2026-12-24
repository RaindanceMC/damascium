package de.raindancer118.damascium.engine;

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
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;
import net.minecraft.client.PrioritizeChunkUpdates;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.slf4j.LoggerFactory;

/**
 * The sections around the camera, and what still has to be done about them.
 *
 * <p>Once per frame {@link #update} follows the camera, takes over what the {@link Workers} have finished, and gives them the next
 * sections. {@link Reach} finds out in the background which sections are worth building and drawing at all: those that can be seen from the
 * camera through open sides of other sections, and with a shader pack those that may throw a shadow into the picture.
 *
 * <p>This class is the same for all versions of Minecraft and knows nothing about the graphics card. {@link Engine} adds both. Except for
 * the jobs of the workers everything happens on the render thread.
 */
abstract class Landscape implements TranslucentSorter.Store {
	/** Workers that may build what nobody looks at, while the camera stays around and there are holes behind it. */
	private static final int CATCH_UP_THREADS = Math.max(1, Workers.THREADS - 1);
	private static final int LEAST_JOBS = Workers.THREADS * 4;
	private static final int MOST_JOBS = 1024;
	private static final int MOST_UNLISTED = 512;
	/** Squared distance in blocks up to which Minecraft calls a section nearby. */
	private static final int NEARBY = 768;
	/** Objects larger than this are always drawn, asking about every section in them would take longer. */
	private static final int LARGE_BLOCKS = 64;
	private static final Mesh EMPTY = new Mesh();

	/** @param build see {@link Section#build} */
	private record Built(Section section, int build, Mesh mesh, Vec3 from) {}

	final ClientLevel level;
	final Grid grid;
	/** By slot, null for those without anything to know about. */
	final Section[] sections;
	private final MeshStyle style;
	/** Whether sections beside the picture are as urgent as those in it, because they throw shadows into it. */
	private final boolean everywhere;

	// The camera

	Vec3 camera = Vec3.ZERO;
	private Frustum frustum;
	/** View and projection of the next frame. */
	final Matrix4f picture = new Matrix4f();
	private final FrustumIntersection inPicture = new FrustumIntersection();
	private int cameraX = Integer.MIN_VALUE;
	private int cameraY;
	private int cameraZ;
	private boolean cull = true;
	private final TravelDetector travel = new TravelDetector(System.nanoTime());
	private final TimeBudget budget = new TimeBudget(System.nanoTime());

	// Changes in the world

	/** Per slot whether the section has to be built. */
	private final boolean[] dirty;
	/** Slots, only if the player wants to see such changes at once. */
	private final IntOpenHashSet changedByPlayer = new IntOpenHashSet();
	private PrioritizeChunkUpdates priority = PrioritizeChunkUpdates.NONE;
	private final BorderColumns borders = new BorderColumns();
	private final Foliage foliage;
	private int leafDistance = Preset.EVERYWHERE;
	private final SectionCopies copies = new SectionCopies();

	// What can be seen

	private final SightScout scout;
	private final VisibilitySearch search;
	/** What the last search found, null before the first one. */
	Reach.Result reach;
	/** Sections in reach got their first quads or lost the last ones. */
	private boolean listAgain;
	/** The same, but nobody has to know before they come into view. */
	private final ArrayList<Section> unlisted = new ArrayList<>();

	// The workers

	private final Backlog backlog = new Backlog();
	private boolean workLeft = true;
	private final FrustumCache inFrustum;
	/** The view that nothing in the backlog was in. Until something changes, only what nobody looks at is left of it. */
	private final Matrix4f builtPicture = new Matrix4f();
	private Vec3 builtFrom;
	/** Something in view has to wait, for a worker or for its neighbours. */
	private boolean isWaitedFor;
	/** Something that nobody looks at has never been built. */
	private boolean hasHoles;
	/** Sections in view on their way through the workers, with a shader pack all of them. */
	private int jobs;
	private int mostJobs = LEAST_JOBS;
	private int spareJobs;
	private int mostSpareJobs = LEAST_JOBS;
	private int builds;
	private final ConcurrentLinkedQueue<Built> built = new ConcurrentLinkedQueue<>();
	private final ConcurrentLinkedQueue<Built> builtSpare = new ConcurrentLinkedQueue<>();
	/** Those of them that wait for a quiet moment. */
	private final ArrayDeque<Built> spares = new ArrayDeque<>();
	/** For the render thread, and only if it has to build something itself. */
	private Mesher ownMesher;
	private volatile boolean closed;

	// What is there

	private final TranslucentSorter sorter = new TranslucentSorter(this);
	private final ReferenceLinkedOpenHashSet<Section> withBlockEntities = new ReferenceLinkedOpenHashSet<>();
	/** Whether something was stored since the last {@link #becameIdle}. */
	private boolean hasStored;

	Landscape(ClientLevel level, Grid grid, MeshStyle style, boolean everywhere) {
		this.level = level;
		this.grid = grid;
		this.style = style;
		this.everywhere = everywhere;
		sections = new Section[grid.slots()];
		dirty = new boolean[grid.slots()];
		scout = new SightScout(level, grid);
		search = new VisibilitySearch(grid, everywhere);
		inFrustum = new FrustumCache(grid);
		foliage = new Foliage(grid);
	}

	// What depends on the version of Minecraft and on the graphics card

	/** The section got a new mesh, which may be empty. The old one is gone already. */
	abstract void store(Section section, Mesh mesh);

	/** Nothing of the section gets drawn any more. */
	abstract void free(Section section);

	/** There is nothing left to know about the section. */
	void removed(Section section) {}

	/** @return what throws shadows right now, null without shadows and if everything counts for them */
	abstract ShadowLight light();

	/** @return whether the shadow map is being drawn right now */
	abstract boolean isShadow();

	/** From now on these sections are drawn, if they are in view. */
	abstract void list(Reach.Result reach, byte[] content);

	/** @return whether the section touches the picture that gets drawn right now */
	abstract boolean isInView(Section section);

	/**
	 * @param chunks the one of the section and its neighbours by row, some may be null
	 * @param first whether nothing is shown there so far
	 */
	abstract boolean isBuildable(LevelChunk[] chunks, boolean first);

	abstract boolean isLit(Section section);

	/** Everything is built for now. */
	void becameIdle() {}

	/** @return whether translucent quads have to be drawn far to near */
	boolean needsSorting() {
		return true;
	}

	/** @return whether what stands in the section can be seen yet */
	boolean isShown(Section section) {
		return true;
	}

	/** The blocks of the section get copied now. Whatever changes after this is not in the next mesh. */
	void beforeCopy(Section section) {}

	/** The section looks like it did at the last {@link #beforeCopy} from now on. */
	void nowShown(Section section) {}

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

	// Changes in the world

	public void chunkLoaded(int x, int z) {
		for (int dz = -1; dz <= 1; dz++) {
			for (int dx = -1; dx <= 1; dx++) {
				openColumn(x + dx, z + dz, true);
			}
		}
	}

	/**
	 * Makes a column known once its neighbours are loaded. Before that its borders would be built wrong.
	 * @param patient whether diagonal neighbours that are missing may still come
	 */
	private void openColumn(int x, int z, boolean patient) {
		int first = grid.slot(x, grid.bottom, z);
		if (first < 0 || !isAnyUnknown(first)) {
			return;
		}
		var chunks = chunks(x, z);
		if (!isBuildable(chunks, true)) {
			return;
		}
		if (patient && !BorderColumns.isComplete(i -> chunks[i] != null)) {
			borders.add(x, z, System.nanoTime());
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
				scout.add(slot);
			}
		}
		workArrived();
		search.changed();
	}

	/** @return true for a column that never was there, and for one that left again before anybody looked into it */
	private boolean isAnyUnknown(int first) {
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

	/** @param byPlayer whether the player did it, see {@link #prioritize} */
	public void sectionChanged(int x, int y, int z, boolean byPlayer) {
		copies.changed(SectionPos.asLong(x, y, z));
		int slot = grid.slot(x, y, z);
		if (slot < 0 || isUnknown(slot)) {
			return;
		}
		dirty[slot] = true;
		if (byPlayer && priority != PrioritizeChunkUpdates.NONE) {
			changedByPlayer.add(slot);
		}
		workArrived();
		if (grid.state[slot] != Grid.READY) {
			scout.add(slot);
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

	private void workArrived() {
		workLeft = true;
		builtFrom = null;
		backlog.changed();
	}

	// Sections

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
		removed(section);
	}

	/** The slots of a column that is out of reach now belong to one on the other side of the camera. */
	private void moveColumn(int first, int x, int z) {
		scout.columnMoved(first);
		for (int slot = first; slot < first + grid.height; slot++) {
			var section = sections[slot];
			if (section != null) {
				release(section);
				remove(section);
			}
			dirty[slot] = false;
			changedByPlayer.remove(slot);
		}
		// A new engine finds everything there already
		openColumn(x, z, reach != null);
	}

	/** Whatever a worker is still building for the section comes too late. */
	private void abandonBuild(Section section) {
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
		abandonBuild(section);
		if (section.total > 0 && !closed) {
			free(section);
		}
		section.take(EMPTY);
		sorter.remove(section);
		withBlockEntities.remove(section);
	}

	// Every frame

	/** Tells before anything of a frame is drawn what the player will see of it. */
	public void look(Matrix4f view, Matrix4f projection) {
		inPicture.set(projection.mul(view, picture), false);
	}

	/** @param priority which changes have to be in the picture at once, like Minecraft's option means it */
	public void prioritize(PrioritizeChunkUpdates priority) {
		this.priority = priority;
	}

	/** @param cull false for spectators inside of blocks, who see the caves around them */
	public void update(Vec3 position, Frustum frustum, boolean cull) {
		camera = position;
		this.frustum = frustum;
		long now = System.nanoTime();
		boolean catchUp = hasHoles && !travel.isTravelling(now);
		budget.beginFrame(now, catchUp);
		Workers.allowSpare(catchUp ? CATCH_UP_THREADS : 1);
		followCamera(cull, now);
		search.followLight(light());
		borders.open(now, (x, z) -> openColumn(x, z, false));
		scout();
		upload();
		buildAtOnce();
		search();
		if (listAgain && reach != null) {
			listSections();
		}
		schedule();
		if (needsSorting()) {
			sorter.follow(camera);
		}
		if (hasStored && !travel.isTravelling(now) && isIdle()) {
			hasStored = false;
			becameIdle();
		}
	}

	private void followCamera(boolean cull, long now) {
		int x = SectionPos.posToSectionCoord(camera.x);
		int y = SectionPos.posToSectionCoord(camera.y);
		int z = SectionPos.posToSectionCoord(camera.z);
		boolean isOtherColumn = x != cameraX || z != cameraZ;
		if (isOtherColumn) {
			travel.crossed(now);
			grid.center(x, z, this::moveColumn);
		}
		if (isOtherColumn || leafDistance != Settings.get().leafDistance) {
			leafDistance = Settings.get().leafDistance;
			foliage.look(x, z, leafDistance, this::leavesChanged);
		}
		if (isOtherColumn || y != cameraY || cull != this.cull) {
			cameraX = x;
			cameraY = y;
			cameraZ = z;
			this.cull = cull;
			search.lookFrom(x, y, z, cull);
		}
	}

	private void scout() {
		if (scout.takeReports()) {
			workArrived();
			search.changed();
		}
		scout.start(dirty);
	}

	// Which sections are worth building and drawing

	private void search() {
		// Without any sight the first search would find everything, and the workers would build it
		if (search.update(camera, !scout.isRunning())) {
			takeResult(search.result());
		}
	}

	private void takeResult(Reach.Result result) {
		reach = result;
		workArrived();
		listAgain = true;
	}

	private void listSections() {
		listAgain = false;
		unlisted.clear();
		list(reach, grid.content);
	}

	/** Lists new sections in view after all. Between {@link #update} and drawing the view may have changed. */
	void listNew() {
		if (unlisted.size() > MOST_UNLISTED || isAnyInView(unlisted)) {
			listSections();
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

	// From the workers

	private void upload() {
		int done = 0;
		long end = budget.uploadEnd();
		Built next;
		while ((next = built.poll()) != null) {
			done++;
			install(next);
			if (System.nanoTime() > end) {
				break;
			}
		}
		uploadSpares(end);
		// Enough for the workers until the next frame, however long that takes
		mostJobs = Math.clamp(3L * done, LEAST_JOBS, MOST_JOBS);
		sorter.takeSorted();
	}

	/** Takes over what nobody was looking at when it was built. Sections that came into view meanwhile go first. */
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
			if (frustum.isVisible(next.section.box)) {
				i.remove();
				install(next);
			}
		}
		long spareEnd = budget.spareEnd();
		while (!spares.isEmpty()) {
			install(spares.poll());
			if (System.nanoTime() > spareEnd) {
				break;
			}
		}
	}

	private void install(Built next) {
		if (next.build == next.section.build) {
			install(next.section, next.mesh, next.from);
		}
		next.mesh.free();
	}

	private void install(Section section, Mesh mesh, Vec3 from) {
		sorter.built(section, mesh, from, camera);
		release(section);
		int slot = section.slot;
		updateSight(slot, mesh.sight);
		updateContent(section, contentOf(mesh));
		grid.state[slot] = Grid.READY;
		section.take(mesh);
		store(section, mesh);
		hasStored = true;
		if (section.sortable != null) {
			sorter.add(section);
		}
		if (section.blockEntities.length > 0) {
			withBlockEntities.add(section);
		}
		nowShown(section);
		if (section.isEmpty()) {
			remove(section);
		}
	}

	private static byte contentOf(Mesh mesh) {
		return (byte) ((mesh.opaque() > 0 ? Grid.HAS_OPAQUE : 0) | (mesh.total > mesh.opaque() ? Grid.HAS_TRANSLUCENT : 0)
				| (mesh.total > 0 && DrawTable.leansOut(mesh.low, mesh.high) ? Grid.LEANS_OUT : 0));
	}

	private void updateSight(int slot, long sight) {
		boolean isReady = grid.state[slot] == Grid.READY;
		if (isReady && (sight & ~grid.sight[slot]) != 0) {
			search.changedInPicture();
		} else if (grid.sight[slot] != sight || !cull && !isReady) {
			search.changed();
		}
		grid.sight[slot] = sight;
	}

	private void updateContent(Section section, byte content) {
		int slot = section.slot;
		if ((content & Grid.LEANS_OUT) != 0 && reach != null && !reach.contains(slot)) {
			search.changed();
		}
		if (grid.content[slot] == content) {
			return;
		}
		if (search.followsLight() && grid.content[slot] == 0 && grid.state[slot] == Grid.READY) {
			// The light has only been followed to sections with faces
			search.changed();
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

	// To the workers

	/** Gives the workers the nearest changed sections, those in view first. */
	private void schedule() {
		if (!workLeft || reach == null || jobs >= mostJobs) {
			return;
		}
		copies.nextFrame();
		inFrustum.begin(camera, picture);
		int mostLater = everywhere ? mostJobs : mostSpareJobs - spareJobs;
		var later = new ArrayList<Section>();
		boolean isBuilt = camera.equals(builtFrom) && picture.equals(builtPicture);
		long end = budget.copyEnd();
		if ((!isBuilt || mostLater > 0) && !buildInView(isBuilt, later, mostLater, end)) {
			return;
		}
		if (!later.isEmpty()) {
			hasHoles = later.stream().anyMatch(section -> grid.state[section.slot] != Grid.READY);
		}
		long spareEnd = everywhere ? end : budget.spareEnd();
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

	/**
	 * @param isBuilt whether nothing in the backlog is in view, as the last look through it showed
	 * @param later gets the nearest sections that nobody looks at
	 * @return whether everything in view is on its way
	 */
	private boolean buildInView(boolean isBuilt, List<Section> later, int mostLater, long end) {
		isWaitedFor = false;
		boolean isComplete = backlog.each(reach.all(), slot -> dirty[slot] && grid.state[slot] != Grid.UNKNOWN, slot -> {
			if (!isBuilt && (inFrustum.contains(slot, frustum) || reach.throwsShadow(slot))) {
				if (!isBuilding(slot)) {
					build(section(slot), false);
				}
				isWaitedFor |= dirty[slot];
				return !hasEnough(end);
			}
			if (!isBuilding(slot) && later.size() < mostLater) {
				later.add(section(slot));
			}
			return !isBuilt || later.size() < mostLater;
		});
		if (isBuilt) {
			return true;
		}
		if (isComplete) {
			builtPicture.set(picture);
			builtFrom = isWaitedFor ? null : camera;
		}
		return isComplete;
	}

	private boolean hasEnough(long end) {
		return jobs >= mostJobs || jobs >= LEAST_JOBS && System.nanoTime() > end;
	}

	private void build(Section section, boolean spare) {
		var region = copy(section);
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
		var from = camera;
		Workers.Job job = mesher -> {
			if (!closed) {
				(spare ? builtSpare : built).add(new Built(section, build, mesh(mesher, region, section, from), from));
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

	/** Builds what Minecraft would not put off to a later frame either. See docs/PROOF.md, lemma 23. */
	private void buildAtOnce() {
		if (priority == PrioritizeChunkUpdates.NONE || !workLeft || reach == null) {
			return;
		}
		changedByPlayer.removeIf((int slot) -> !dirty[slot]);
		var urgent = new IntLinkedOpenHashSet(changedByPlayer);
		if (priority == PrioritizeChunkUpdates.NEARBY) {
			addNearby(urgent);
		}
		if (urgent.isEmpty()) {
			return;
		}
		copies.nextFrame();
		var chosen = new ArrayList<Section>();
		var regions = new ArrayList<Region>();
		for (int slot : urgent) {
			if (grid.state[slot] != Grid.UNKNOWN && reach.contains(slot) && frustum.isVisible(grid.box(slot))) {
				var section = section(slot);
				var region = copy(section);
				if (region != null) {
					chosen.add(section);
					regions.add(region);
				}
			}
		}
		if (chosen.isEmpty()) {
			return;
		}
		if (ownMesher == null) {
			ownMesher = Workers.mesher.get();
		}
		var from = camera;
		var meshes = new Mesh[chosen.size()];
		Workers.runNow(meshes.length, ownMesher, (mesher, i) -> meshes[i] = mesh(mesher, regions.get(i), chosen.get(i), from));
		for (int i = 0; i < meshes.length; i++) {
			install(chosen.get(i), meshes[i], from);
			meshes[i].free();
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
	 * Copies the blocks that the workers need to build the section.
	 * @return null if it cannot be built yet, or if there is nothing to build
	 */
	private Region copy(Section section) {
		int slot = section.slot;
		var chunks = chunks(section.x, section.z);
		boolean first = grid.state[slot] != Grid.READY;
		if (!isBuildable(chunks, first) || !isLit(section)) {
			return null;
		}
		abandonBuild(section);
		dirty[slot] = false;
		beforeCopy(section);
		// If something was there, it stays until the workers have what was behind it
		if ((first || section.isEmpty() && grid.sight[slot] == Grid.OPEN)
				&& isEmpty(chunks[4], section.x, section.y - grid.bottom, section.z)) {
			if (first) {
				install(section, EMPTY, camera);
			} else {
				nowShown(section);
				remove(section);
			}
			return null;
		}
		builds++;
		return new Region(level, style, section.x, section.y, section.z, chunks, filledLeaves(section.x, section.z), copies);
	}

	/** Holes of close leaves show what is behind them, so a close section sees its neighbours as they are. */
	private boolean[] filledLeaves(int x, int z) {
		var filled = new boolean[9];
		boolean here = foliage.isFilled(x, z);
		for (int i = 0; i < 9; i++) {
			filled[i] = here && foliage.isFilled(x + i % 3 - 1, z + i / 3 - 1);
		}
		return filled;
	}

	/** A failed section stays empty. Without any result it would count as unfinished forever, so this is for errors as well. */
	private static Mesh mesh(Mesher mesher, Region region, Section section, Vec3 from) {
		try {
			return mesher.build(region, section.x, section.y, section.z, from);
		} catch (Throwable failure) {
			LoggerFactory.getLogger("Damascium").error("Cannot build section {} {} {}", section.x, section.y, section.z, failure);
			return new Mesh();
		}
	}

	// Questions from Minecraft

	/**
	 * @return false if walls hide the box for sure, from the camera or from the light if the shadow map is being drawn. Whether it is in
	 * view is another question. See docs/PROOF.md, lemma 9
	 */
	public boolean mayShow(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
		if (reach == null || maxX - minX > LARGE_BLOCKS || maxY - minY > LARGE_BLOCKS || maxZ - minZ > LARGE_BLOCKS) {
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

	public boolean isReady(BlockPos pos) {
		int slot = grid.slot(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
		return slot >= 0 && grid.state[slot] == Grid.READY && (sections[slot] == null || isShown(sections[slot]));
	}

	/** Like Minecraft means it: nothing in view is missing. Behind the camera the workers may still be busy. */
	public boolean isViewComplete() {
		return borders.isEmpty() && isViewBuilt();
	}

	/** The same, but columns at the edge of the world do not count, where the last neighbours may still come. */
	public boolean isViewBuilt() {
		if (!scout.isIdle() || !search.isDone()) {
			return false;
		}
		for (int slot : reach.all()) {
			if ((dirty[slot] || isBuilding(slot)) && grid.state[slot] != Grid.UNKNOWN && frustum.isVisible(grid.box(slot))) {
				return false;
			}
		}
		return true;
	}

	/** @return whether nothing is left to do anywhere */
	public boolean isIdle() {
		return scout.isIdle() && search.isDone() && !workLeft && jobs + spareJobs + sorter.running() == 0 && borders.isEmpty();
	}

	public int slots() {
		return grid.slots();
	}

	/** @return a line for the debug screen */
	String progress() {
		return String.format("D: %d, %s, jobs %d, %d built", grid.distance, isIdle() ? "idle" : "busy", jobs + spareJobs, builds);
	}
}
