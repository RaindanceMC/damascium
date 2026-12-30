package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.FarPainter;
import de.raindancer118.damascium.engine.FarPainter.Layer;
import de.raindancer118.damascium.engine.FarTerrain;
import de.raindancer118.damascium.engine.NearSections;
import de.raindancer118.damascium.engine.VideoMemory;
import de.raindancer118.damascium.horizon.TileTree.State;
import de.raindancer118.damascium.shading.TerrainPasses;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.stream.LongStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The world beyond the render distance, as far as anybody has seen it. There is one for each world that the player enters. Only for the
 * render thread. See docs/proof/horizon.md.
 */
public final class Horizon {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final int CHUNK = ChunkScan.SIDE;
	private static final int MOST_OF_MINECRAFT = 32 * CHUNK;
	/** So long after a chunk has come, its light is usually there, too. */
	private static final long LIGHT_NANOS = 2_000_000_000L;
	/**
	 * So many tiles are on their way at the same time, by {@link Settings#horizonPace}. More of them would still come after the player has
	 * gone elsewhere.
	 */
	private static final int[] MOST_ON_THEIR_WAY = {4, 16, 48};
	/** For each picture, the part of its time in which tiles go to the graphics card. */
	private static final double[] SHARE_FOR_NEW = {0.02, 0.05, 0.2};
	/** So long at least, or it would take forever with hundreds of pictures a second, and never longer than one can feel. */
	private static final long LEAST_FOR_NEW = 50_000;
	private static final long MOST_FOR_NEW = 4_000_000;
	/** After so many blocks it is time to look which tiles are fine enough. */
	private static final double STEP = 8;
	/** How far into the render distance tiles are kept ready, for chunks that go. */
	private static final int READY_BLOCKS = 3 * CHUNK;
	/** So far somebody with rockets climbs in a second. */
	private static final int CLIMB_BLOCKS = 32;
	/** If more tiles are missing, coarse ones come first. */
	private static final int MANY = 64;
	/** Nobody flies so far until these are replaced. */
	private static final int STAND_IN_BLOCKS = 256;
	private static final long TIDY_NANOS = 1_000_000_000L;
	/** What is so far beyond the end does not wait for the player to turn back. */
	private static final int BEHIND_BLOCKS = 256;
	private static final long LAST_WAIT_MILLIS = 10_000;

	/** Messages from the server come on other threads. */
	private static volatile Horizon current;
	private static FarPainter painter;
	/** The last one may still store something until then. */
	private static CountDownLatch lastEnd;

	private final ClientLevel level;
	private final Registry<Biome> biomes;
	private final ChunkBlocks.World world;
	private final int reach = reach();
	/** Null for a world that is not on this computer. */
	private final RealChunks real;
	private final TileKeeper keeper;
	private final TileBuilder builder;
	/** Null if the server does not know far terrain. Otherwise everything comes from there, as soon as it answers. */
	private final RemoteTiles remote;
	/** Tiles that are not the same any more. */
	private final ConcurrentLinkedQueue<Long> changed = new ConcurrentLinkedQueue<>();
	private final TileMeshes meshes;
	private final TileTree tree = new TileTree(new TileTree.Tiles() {
		@Override
		public State state(long tile) {
			return Horizon.this.state(tile);
		}

		@Override
		public boolean isInParts(long tile) {
			return Horizon.this.isInParts(tile);
		}
	});

	private final Arrivals fresh = new Arrivals(LIGHT_NANOS);
	/** Chunks in which something has changed since somebody has looked through them. */
	private final LongOpenHashSet touched = new LongOpenHashSet();

	private Vec3 selectedFor;
	private double selectedCell;
	private long selectedAt;
	private long now;
	/** Nanoseconds from the last picture to this one. */
	private long picture;
	private long lastTidied;
	private final Frugality frugality = new Frugality(System.nanoTime());
	private int nearBlocks;
	private final Surroundings surroundings = new Surroundings();
	/** Tiles that end nearer than so many blocks are left out, because the chunks there are drawn. 0 if some of those are missing. */
	private double insideBlocks;
	/** The chunks are drawn up to there as well, but some packs let far terrain shine through. */
	private double shownBlocks;
	/** What is drawn from its blocks. Less with a shader pack, and that is found again for another chunk or another version. */
	private NearSections near = NearSections.NONE;
	/** All that is drawn from its blocks. */
	private NearSections ready = NearSections.NONE;
	/** All that throws a shadow from its blocks, or null until somebody asks for that. */
	private NearSections shadowing;
	private float shadowReach;
	private int nearVersion = -1;
	private ChunkPos nearFor;
	private int nearHeight;
	private boolean nearForPack;
	private final SharedRing ring = new SharedRing();
	private ChunkPos ringFor;
	private boolean isRingCovered;
	/** What is drawn, near ones first, and where each one is. */
	private final List<TileMeshes.Entry> drawn = new ArrayList<>();
	private final LongArrayList drawnTiles = new LongArrayList();
	/** Where nothing was to see until something has changed there. */
	private final LongArrayList emptyTiles = new LongArrayList();
	/** Those that stand in for finer ones, but were built for a place further away. */
	private final LongArrayList undivided = new LongArrayList();
	/** All tiles that made a difference. The coarse ones come first if a server is asked for them. */
	private final LongArrayList lookedAt = new LongArrayList();
	/** Whether any of these tiles may still have to be built. */
	private boolean isAnyMissing;

	private Horizon(ClientLevel level) {
		this.level = level;
		biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
		world = ChunkBlocks.World.of(level);
		var folder = folder(level);
		var store = new TileStore(folder, "horizon", level.dimension(), biomes, Minecraft.getInstance().getFixerUpper());
		var player = Minecraft.getInstance().player;
		var place = player == null ? new ChunkPos(level.getSharedSpawnPos()) : player.chunkPosition();
		var realLevel = real(level);
		real = realLevel == null ? null : new RealChunks(realLevel, world);
		var substances = substances(level);
		keeper = new TileKeeper(store, real == null ? null : StoredWorld.of(realLevel, folder, world),
				real == null || !Settings.get().explores ? null : new Explorer(real, reach), place, substances, world.hasSky(),
				sea(level), this::tileChanged, lastEnd);
		lastEnd = keeper.end();
		var unseen = real == null ? null : UnseenLand.of(realLevel, world).orElse(null);
		builder = new TileBuilder(keeper, unseen == null ? null : new Sketch(unseen, keeper.helpers()), substances, world.hasSky(),
				sea(level));
		remote = real == null && RemoteTiles.arePossible(level.connection.serverBrand()) ? remote() : null;
		meshes = new TileMeshes(FarTerrain.get());
	}

	private RemoteTiles remote() {
		// Minecraft itself only has it once there is a player, and the first world comes before that
		var connection = level.connection;
		return new RemoteTiles(question -> connection.send(new ServerboundCustomPayloadPacket(question)), level.dimension().location(),
				biomes, keeper);
	}

	static int sea(ClientLevel level) {
		int floor = level.getMinBuildHeight();
		// The only sign of a flat world that a client gets
		return Caves.sea(level.dimensionType().hasSkyLight(), level.getLevelData().getHorizonHeight(level) <= floor, floor);
	}

	private static FarPainter painter() {
		if (painter == null) {
			painter = new FarPainter();
		}
		return painter;
	}

	/** @return null if nothing is drawn beyond the render distance */
	public static Horizon current() {
		return current;
	}

	/** Whether there is one in every world that has a sky. Minecraft cannot draw it, so it goes together with our renderer. */
	public static boolean isOn() {
		return Settings.get().horizon > 0 && Settings.get().renderer && isPossible();
	}

	public static boolean isPossible() {
		return !GameAround.ARE_SHADOWED && FarPainter.isPossible();
	}

	/** @return how many blocks away the last tile may begin */
	public static int reach() {
		return Settings.get().horizon * CHUNK;
	}

	/** @return how far Minecraft would see at most, in blocks. Its sky ends there */
	public static int reachOfSky() {
		return Math.min(reach(), MOST_OF_MINECRAFT);
	}

	/** @return whether the picture that is drawn right now goes on where the chunks end, and nobody but us knows */
	public static boolean isInPlaceOfChunks() {
		// Where Minecraft draws the terrain itself, for example because of a resource pack, nothing is drawn beyond it
		return current != null && Engine.current() != null && (!isForPack() || TerrainPasses.current().takesHorizonForNear())
				&& GameAround.areInMainPicture();
	}

	/** @return whether the picture that is drawn right now is that of a shader pack that has fog of its own for far terrain */
	public static boolean isInFogOfPack() {
		return current != null && isKnownToPack() && GameAround.areInMainPicture();
	}

	/** The world of the player is another one now, or null. */
	public static void enter(ClientLevel level) {
		GameAround.change();
		if (current != null) {
			current.leave();
			current = null;
		}
		if (level != null && isOn() && isWanted(level) && GameAround.haveRoom()) {
			current = new Horizon(level);
		}
	}

	/** Where there is a ceiling, fog hides everything far away. */
	private static boolean isWanted(ClientLevel level) {
		return !level.dimensionType().hasCeiling() && (real(level) != null || GameAround.world(level) != null);
	}

	/** The settings have changed, or the world has got its name. */
	public static void restart() {
		var minecraft = Minecraft.getInstance();
		enter(minecraft.level);
		if (current != null && minecraft.player != null) {
			current.findLoaded(minecraft.player.chunkPosition(), minecraft.options.getEffectiveRenderDistance() + 1);
		}
	}

	private void findLoaded(ChunkPos center, int distance) {
		ChunkPos.rangeClosed(center, distance).filter(pos -> level.getChunkSource().hasChunk(pos.x, pos.z))
				.forEach(pos -> chunkLoaded(pos.x, pos.z));
	}

	/** The game ends. */
	public static void finish() {
		enter(null);
		GameAround.finish(LAST_WAIT_MILLIS);
		awaitLast();
	}

	/** Until then the last world may still get files. */
	public static void awaitLast() {
		if (lastEnd != null) {
			TileKeeper.await(lastEnd, LAST_WAIT_MILLIS);
		}
	}

	static Path folder(ClientLevel level) {
		var real = real(level);
		if (real != null) {
			return StoredWorld.folder(real);
		}
		// Behind one address there may be several worlds with the same dimensions
		var folder = Minecraft.getInstance().gameDirectory.toPath().resolve("damascium/horizon")
				.resolve(address(level) + "-" + GameAround.world(level));
		return StoredWorld.folder(folder, level);
	}

	/**
	 * Minecraft only knows its current server once there is a player, and that comes after the first world.
	 * @return that of the server, as it can be in the name of a file
	 */
	static String address(ClientLevel level) {
		var server = level.connection.getServerData();
		return server == null ? "server" : server.ip.replaceAll("[^A-Za-z0-9._-]", "_");
	}

	/** @return the world itself if it is on this computer, or null */
	private static ServerLevel real(ClientLevel level) {
		var server = Minecraft.getInstance().getSingleplayerServer();
		return server == null ? null : server.getLevel(level.dimension());
	}

	static Substances substances(ClientLevel level) {
		var shades = new float[Direction.values().length];
		for (var side : Direction.values()) {
			shades[side.get3DDataValue()] = GameAround.brightness(level, side);
		}
		return new Substances(level.registryAccess().registryOrThrow(Registries.BIOME), shades,
				Minecraft.getInstance().options.ambientOcclusion().get());
	}

	// What happens in the world

	/** Textures, the shader pack or the render distance have changed. */
	public void looksChanged() {
		var substances = substances(level);
		keeper.change(substances);
		builder.change(substances);
		meshes.allChanged();
		selectedFor = null;
	}

	public void chunkLoaded(int x, int z) {
		if (GameAround.isLandscape(level, x, z)) {
			fresh.add(ChunkPos.asLong(x, z), System.nanoTime());
		}
	}

	public void blockChanged(int chunkX, int chunkZ) {
		if (GameAround.isLandscape(level, chunkX, chunkZ)) {
			touched.add(ChunkPos.asLong(chunkX, chunkZ));
		}
	}

	/** Has to be called while its light is still there. */
	public void chunkLeft(LevelChunk chunk) {
		var pos = chunk.getPos();
		if (!(fresh.remove(pos.toLong()) | touched.remove(pos.toLong()))) {
			return;
		}
		if (isLit(pos.toLong())) {
			scan(chunk);
		} else {
			findOut(pos);
		}
	}

	/** @param some makes the world forget chunks without a word */
	public void forget(Runnable some) {
		var changes = LongStream.concat(fresh.chunks().longStream(), touched.longStream()).mapToObj(this::chunk).filter(Objects::nonNull)
				.toList();
		some.run();
		changes.stream().filter(chunk -> chunk(chunk.getPos().toLong()) == null).forEach(this::chunkLeft);
	}

	private LevelChunk chunk(long pos) {
		return level.getChunkSource().getChunkNow(ChunkPos.getX(pos), ChunkPos.getZ(pos));
	}

	/** For a chunk that has left too early. Only the world itself still knows what is there. */
	private void findOut(ChunkPos pos) {
		if (real != null) {
			real.get(pos, chunk -> keeper.scan(chunk), () -> {});
		}
	}

	/** Until then everything in there is black. */
	private boolean isLit(long pos) {
		return GameAround.areLit(level, new ChunkPos(pos));
	}

	private void scan(LevelChunk chunk) {
		if (remote == null || !remote.hasAnswered()) {
			keeper.scan(ChunkBlocks.of(chunk, level, world));
		}
	}

	/** On the thread of the keeper. */
	private void tileChanged(long tile) {
		changed.add(tile);
		if (remote != null) {
			remote.changed(tile);
		}
	}

	/** The server has sent a tile. On any thread. */
	public static void take(TileMessage.Answer answer) {
		var horizon = current;
		if (horizon != null && horizon.remote != null) {
			horizon.remote.take(answer);
		}
	}

	private void scan(long pos) {
		var chunk = chunk(pos);
		if (chunk != null) {
			scan(chunk);
		} else {
			findOut(new ChunkPos(pos));
		}
	}

	private void scanFresh() {
		// What is gone would wait for its light forever
		fresh.take(now, pos -> isLit(pos) || !level.getChunkSource().hasChunk(ChunkPos.getX(pos), ChunkPos.getZ(pos)), pos -> {
			touched.remove(pos);
			scan(pos);
		});
	}

	private void leave() {
		touched.addAll(fresh.chunks());
		touched.longStream().filter(this::isLit).forEach(this::scan);
		keeper.close();
		builder.close();
		meshes.clear();
		FarTerrain.get().edge.remove();
	}

	// What is drawn

	/** Before each picture. */
	public void update(Engine engine, Vec3 camera) {
		long last = now;
		now = System.nanoTime();
		picture = now - last;
		scanFresh();
		boolean isNew = takeFinished();
		findNear(engine, camera);
		double cell = cellDistance();
		if (isNew || cell != selectedCell || selectedFor == null || selectedFor.distanceToSqr(camera) > STEP * STEP) {
			selectedFor = camera;
			selectedCell = cell;
			selectedAt = now;
			select(camera);
			ringFor = null;
		}
		shareRing(engine, camera);
		ask();
		if (remote != null) {
			remote.ask(lookedAt, now);
		}
		if (now - lastTidied > TIDY_NANOS) {
			lastTidied = now;
			if (frugality.look(now, VideoMemory.left(), FarTerrain.get().bytes())) {
				LOG.info("Distant land is {} times as coarse as in the settings now, for the sake of other programs on the graphics card",
						String.format(Locale.ROOT, "%.1f", frugality.factor()));
			}
			boolean isFrugal = frugality.factor() > 1;
			meshes.tidy(now, selectedAt, tile -> isFrugal || distance(tile) > reach + BEHIND_BLOCKS);
		}
	}

	private boolean takeFinished() {
		boolean isNew = false;
		for (Long tile; (tile = changed.poll()) != null;) {
			isNew |= meshes.changed(tile);
		}
		long end = now + Math.clamp((long) (picture * SHARE_FOR_NEW[Settings.get().horizonPace]), LEAST_FOR_NEW, MOST_FOR_NEW);
		do {
			var built = builder.next();
			if (built == null) {
				break;
			}
			meshes.take(built);
			isNew = true;
		} while (System.nanoTime() < end);
		return isNew;
	}

	private void findNear(Engine engine, Vec3 camera) {
		int chunks = Minecraft.getInstance().options.getEffectiveRenderDistance();
		nearBlocks = chunks * CHUNK;
		var place = new ChunkPos(BlockPos.containing(camera));
		if (!place.equals(nearFor)) {
			keeper.playerMoved(place);
		}
		boolean areHere = surroundings.areHere(now, place, Math.max(1, chunks - READY_BLOCKS / CHUNK),
				level.getChunkSource()::hasChunk);
		double shown = areHere ? shownBlocks(camera) : 0;
		double inside = areHere ? insideBlocks(camera, chunks) : 0;
		if (inside != insideBlocks || shown != shownBlocks) {
			insideBlocks = inside;
			shownBlocks = shown;
			selectedFor = null;
		}
		int height = SectionPos.blockToSectionCoord(camera.y);
		boolean hasPack = GameAround.havePack();
		if (engine.readyVersion() != nearVersion || !place.equals(nearFor) || height != nearHeight) {
			shadowing = null;
		}
		ready = engine.ready();
		if (!hasPack) {
			near = ready;
		} else if (engine.readyVersion() != nearVersion || !place.equals(nearFor) || height != nearHeight || !nearForPack) {
			// Packs let both kinds of terrain run into each other, or shift their picture by a part of a pixel. So something has to be
			// behind the last chunks. High above the ground some let even the chunks below the player go
			near = ready.within(place.x, height, place.z, SharedRing.nearOnly(chunks));
		}
		nearVersion = engine.readyVersion();
		nearFor = place;
		nearHeight = height;
		nearForPack = hasPack;
	}

	/** Less if a pack may let both kinds of terrain run into each other, and nothing from high above the ground. */
	private double insideBlocks(Vec3 camera, int chunks) {
		if (!isKnownToPack()) {
			return nearBlocks - READY_BLOCKS;
		}
		int reach = SharedRing.nearOnly(chunks) * CHUNK;
		// Whoever climbs any higher needs the tiles below, and they take a moment
		return Math.abs(camera.y - level.getSeaLevel()) <= reach - CLIMB_BLOCKS ? reach : 0;
	}

	/** Packs that know distant land end the blocks at the render distance in every direction, so also below the player. */
	private double shownBlocks(Vec3 camera) {
		// In steps, because the tiles are selected again for each of them
		double below = isKnownToPack() ? CHUNK * Math.ceil(Math.abs(camera.y - level.getSeaLevel()) / CHUNK) : 0;
		return Math.sqrt(Math.max(0, (double) nearBlocks * nearBlocks - below * below)) - READY_BLOCKS;
	}

	/** Mixes both kinds of terrain at the border, if both are there. Only packs make them look different. */
	private void shareRing(Engine engine, Vec3 camera) {
		if (!nearForPack || !isForPack() || !Settings.get().mixesBorder) {
			ring.move(false, Long.MAX_VALUE);
			FarTerrain.get().edge.remove();
			return;
		}
		if (!nearFor.equals(ringFor)) {
			ringFor = nearFor;
			ring.ask(nearFor.x, nearFor.z, nearBlocks / CHUNK);
			tellRing(tree.drawn);
			tellRing(tree.empty);
			isRingCovered = ring.isCovered();
		}
		double surface = level.getLevelData().getHorizonHeight(level) - 1 / 9.0;
		ring.move(isRingCovered && TerrainPasses.current()
				.fillsRing(SharedRing.firstEnd(nearBlocks), SharedRing.lastEnd(nearBlocks), surface), picture);
		if (ring.isShown()) {
			FarTerrain.get().edge.move(ring.begin(), ring.end(), surface);
		} else {
			FarTerrain.get().edge.remove();
		}
	}

	private void tellRing(LongArrayList tiles) {
		for (int i = 0; i < tiles.size(); i++) {
			long tile = tiles.getLong(i);
			// The blocks themselves look better than what stands in for something
			if (!tree.onlyStandsIn(tile)) {
				ring.tell(tile, meshes.use(tile, now).known);
			}
		}
	}

	/** Whether a shader pack draws it. */
	public static boolean isForPack() {
		return GameAround.areForPack();
	}

	/** Whether it does so with programs that are only for that. */
	private static boolean isKnownToPack() {
		return isForPack() && !TerrainPasses.current().takesHorizonForNear();
	}

	/** @return beyond how many blocks a cell may be two blocks wide, half of it */
	private double cellDistance() {
		var minecraft = Minecraft.getInstance();
		double angle = Math.toRadians(minecraft.options.fov().get());
		double pixels = GameAround.pictureHeight() / (2 * Math.tan(angle / 2));
		// No cell may be larger than a chunk where some of them are near
		return Math.max(TileTree.cellDistance(pixels, Settings.get().horizonError * frugality.factor()), nearBlocks / 32.0);
	}

	/** @return after how many cells its faces end, see {@link TileMesher#mesh} */
	private int longest(long tile) {
		int level = TileKey.level(tile);
		double end = selectedCell * (1 << level);
		// One that stands in for finer ones is nearer than it should be, and the player may still come closer
		if (level == 0 || end < nearBlocks + CHUNK || distance(tile) < Math.min(end, nearBlocks + STAND_IN_BLOCKS)) {
			return TileMesher.inSections(level);
		}
		return tree.onlyStandsIn(tile) ? TileKey.SIDE / Parts.ALONG : TileMesher.UNLIMITED;
	}

	private boolean isInParts(long tile) {
		boolean isInParts = meshes.use(tile, now).isInParts;
		if (!isInParts) {
			undivided.add(tile);
			meshes.askAgain(tile);
		}
		return isInParts;
	}

	private State state(long tile) {
		var entry = meshes.use(tile, now);
		if (isWithin(tile, insideBlocks)) {
			return State.HIDDEN;
		}
		lookedAt.add(tile);
		if (entry.hasToLookAgain()) {
			emptyTiles.add(tile);
		}
		return entry.state == State.MISSING && isWithin(tile, shownBlocks) ? State.SHOWN : entry.state;
	}

	/** @return whether all of it is so near that no chunk of it will go soon, and that they are there */
	private boolean isWithin(long tile, double blocks) {
		if (blocks <= 0) {
			return false;
		}
		int size = TileKey.blocks(TileKey.level(tile));
		double x = Math.max(Math.abs((double) TileKey.x(tile) * size - selectedFor.x),
				Math.abs((TileKey.x(tile) + 1.0) * size - selectedFor.x));
		double z = Math.max(Math.abs((double) TileKey.z(tile) * size - selectedFor.z),
				Math.abs((TileKey.z(tile) + 1.0) * size - selectedFor.z));
		return Math.sqrt(x * x + z * z) < blocks;
	}

	private void select(Vec3 camera) {
		emptyTiles.clear();
		lookedAt.clear();
		undivided.clear();
		tree.select(camera.x, camera.z, reach, selectedCell);
		if (remote != null) {
			lookedAt.sort((first, second) -> Integer.compare(TileKey.level(second), TileKey.level(first)));
		}
		drawnTiles.clear();
		drawnTiles.addAll(tree.drawn);
		drawnTiles.unstableSort((first, second) -> Double.compare(distance(first), distance(second)));
		drawn.clear();
		drawnTiles.forEach(tile -> drawn.add(meshes.use(tile, now)));
		tree.wanted.unstableSort((first, second) -> Double.compare(distance(first), distance(second)));
		tree.standIns.unstableSort((first, second) -> Double.compare(distance(first), distance(second)));
		isAnyMissing = true;
	}

	private double distance(long tile) {
		return TileKey.distance(tile, selectedFor.x, selectedFor.z);
	}

	/** What is missing comes first, then what has changed. */
	private void ask() {
		// After a few steps the finer ones are there before anybody misses them
		boolean isMuchMissing = tree.wanted.size() > MANY;
		isAnyMissing = isAnyMissing
				&& !(ask(undivided) && (!isMuchMissing || ask(tree.standIns)) && ask(tree.wanted) && ask(emptyTiles) && ask(drawnTiles));
	}

	/** @return whether somebody takes care of all of them now */
	private boolean ask(LongArrayList tiles) {
		int blend = Minecraft.getInstance().options.biomeBlendRadius().get();
		for (int i = 0; i < tiles.size(); i++) {
			if (meshes.onTheirWay() >= MOST_ON_THEIR_WAY[Settings.get().horizonPace]) {
				return false;
			}
			long tile = tiles.getLong(i);
			if (meshes.ask(tile)) {
				builder.build(tile, longest(tile), blend);
			}
		}
		return true;
	}

	/** After the opaque terrain nearby. If there is a shader pack that does not draw it, after all of its picture. */
	public void draw(Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (!drawn.isEmpty()) {
			// Up to the corners of the last tiles
			float far = (float) Math.sqrt(2) * (reach + TileKey.blocks(TileTree.root(reach, selectedCell)));
			painter().draw((terrain, layer, frustum) -> list(terrain, layer, frustum, camera, near), view, projection, camera, far);
		}
	}

	/** After the water nearby. */
	public void drawBorder(Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (!drawn.isEmpty()) {
			painter().drawBorder((terrain, layer, frustum) -> list(terrain, layer, frustum, camera, near), view, projection, camera);
		}
	}

	/**
	 * Lists what a shader pack draws next.
	 *
	 * @param frustum counted from the camera, or null for everything
	 * @param isShared whether the program finds out by itself which pixels show the blocks. Otherwise some faces are where these are, too
	 * @return whether that is anything
	 */
	public boolean listForPack(Layer layer, FrustumIntersection frustum, Vec3 camera, boolean isShared) {
		list(FarTerrain.get(), layer, frustum, camera, isShared ? ready : near);
		return !drawn.isEmpty();
	}

	/**
	 * Likewise for the map of shadows. The blocks throw their own ones there, no matter whether the pack shows them.
	 *
	 * @param reach how many blocks away they still do, less than 0 for all of them
	 */
	public boolean listForShadow(Layer layer, FrustumIntersection frustum, Vec3 camera, float reach) {
		// The first shadows of a world come before anything was selected
		if (drawn.isEmpty()) {
			return false;
		}
		if (shadowing == null || shadowReach != reach) {
			shadowReach = reach;
			// A section that ends within reach on each side. The camera may be anywhere in its own one
			int sections = (int) Math.floor(reach / CHUNK) - 1;
			shadowing = reach < 0 ? ready : ready.within(nearFor.x, nearHeight, nearFor.z, sections);
		}
		list(FarTerrain.get(), layer, frustum, camera, shadowing);
		return true;
	}

	/** Whether nothing of it is less than so many sections away from this place, because the blocks themselves are drawn there. */
	public boolean leavesOut(Vec3 place, int sections) {
		return near.surrounds(SectionPos.blockToSectionCoord(place.x), SectionPos.blockToSectionCoord(place.y),
				SectionPos.blockToSectionCoord(place.z), sections);
	}

	/** Solid ones begin nearby, clear ones far away because they blend. */
	private void list(FarTerrain terrain, Layer layer, FrustumIntersection frustum, Vec3 camera, NearSections near) {
		int plants = Settings.get().horizonPlants;
		double plantsEnd = plants == Settings.ALL_PLANTS ? Double.POSITIVE_INFINITY : plants * CHUNK;
		terrain.leaveOut(near);
		terrain.beginList();
		boolean isBackwards = layer == Layer.CLEAR || layer == Layer.BORDER;
		for (int i = 0; i < drawn.size(); i++) {
			int place = isBackwards ? drawn.size() - 1 - i : i;
			var entry = drawn.get(place);
			long tile = drawnTiles.getLong(place);
			if (frustum != null && !isInView(tile, frustum, camera)) {
				continue;
			}
			switch (layer) {
				case OPAQUE -> {
					list(terrain, entry.solid, tile);
					if (distance(tile) < plantsEnd) {
						list(terrain, entry.plants, tile);
					}
				}
				case SOLID -> list(terrain, entry.solid, tile);
				case CLEAR -> list(terrain, entry.clear, tile);
				case BORDER -> {
					if (distance(tile) < nearBlocks + 2 * CHUNK) {
						list(terrain, entry.clear, tile);
					}
				}
			}
		}
	}

	private void list(FarTerrain terrain, FarTerrain.Mesh mesh, long tile) {
		if (mesh != null) {
			int size = TileKey.blocks(TileKey.level(tile));
			terrain.list(mesh, TileKey.x(tile) * size, level.getMinBuildHeight(), TileKey.z(tile) * size, tree.finer(tile),
					size / Parts.ALONG);
		}
	}

	private boolean isInView(long tile, FrustumIntersection frustum, Vec3 camera) {
		int size = TileKey.blocks(TileKey.level(tile));
		float x = (float) (TileKey.x(tile) * (double) size - camera.x);
		float z = (float) (TileKey.z(tile) * (double) size - camera.z);
		return frustum.testAab(x, (float) (level.getMinBuildHeight() - camera.y), z, x + size,
				(float) (level.getMaxBuildHeight() - camera.y),
				z + size);
	}

	/** @return a part of a line for the debug screen */
	public String statistics() {
		int faces = drawn.stream().mapToInt(TileMeshes.Entry::faces).sum();
		return String.format("horizon %d tiles, %,d faces, %d MB%s%s", drawn.size(), faces, FarTerrain.get().bytes() >> 20,
				tree.isCovered() ? "" : ", with gaps",
				isComplete() ? "" : ", more to come");
	}

	private boolean isComplete() {
		return !isAnyMissing && meshes.onTheirWay() == 0 && fresh.isEmpty() && keeper.isResting() && changed.isEmpty();
	}
}
