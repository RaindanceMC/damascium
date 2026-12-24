package de.raindancer118.damascium.horizon;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.Engine;
import de.raindancer118.damascium.engine.FarPainter;
import de.raindancer118.damascium.engine.FarTerrain;
import de.raindancer118.damascium.horizon.TileTree.State;
import de.raindancer118.damascium.platform.Platform;
import de.raindancer118.damascium.shading.TerrainPasses;
import it.unimi.dsi.fastutil.longs.Long2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The world beyond the render distance, as far as anybody has seen it. There is one for each world that the player enters. Only for the
 * render thread. See docs/proof/horizon.md.
 */
public final class Horizon {
	private static final int CHUNK = ChunkScan.SIDE;
	/** So long after a chunk has come, its light should be there, too. */
	private static final long LIGHT_NANOS = 2_000_000_000L;
	/** So many tiles are on their way at the same time. More of them would still come after the player has gone elsewhere. */
	private static final int MOST_ON_THEIR_WAY = 16;
	/** For each picture. */
	private static final int MOST_NEW = 2;
	/** After so many blocks it is time to look which tiles are fine enough. */
	private static final double STEP = 8;
	/** How far into the render distance tiles are kept ready, for chunks that go. */
	private static final int READY_BLOCKS = 3 * CHUNK;
	private static final long TIDY_NANOS = 1_000_000_000L;
	private static final long LAST_WAIT_MILLIS = 10_000;

	/** Distant Horizons draws the same land. */
	private static final boolean IS_SHADOWED = Platform.isLoaded("distanthorizons");

	/** Messages from the server come on other threads. */
	private static volatile Horizon current;
	private static FarPainter painter;
	/** May still store something. */
	private static TileKeeper last;

	private final ClientLevel level;
	private final Registry<Biome> biomes;
	private final ChunkBlocks.World world;
	private final int reach = reach();
	private final TileKeeper keeper;
	private final TileBuilder builder;
	/** Null if the server does not know far terrain. Otherwise everything comes from there. */
	private final RemoteTiles remote;
	/** Tiles that are not the same any more. */
	private final ConcurrentLinkedQueue<Long> changed = new ConcurrentLinkedQueue<>();
	private final TileMeshes meshes;
	private final TileTree tree = new TileTree(this::state);

	/** Chunks that have come, and when. */
	private final Long2LongLinkedOpenHashMap fresh = new Long2LongLinkedOpenHashMap();
	/** Chunks in which something has changed since somebody has looked through them. */
	private final LongOpenHashSet touched = new LongOpenHashSet();

	private Vec3 selectedFor;
	private double selectedCell;
	private long now;
	private long lastTidied;
	private int nearBlocks;
	private int nearVersion = -1;
	/** In which chunk the camera was, and whether a pack was there. */
	private long nearFor;
	private boolean nearForPack;
	private long[] nearChunks = {};
	private int nearSide;
	/** What is drawn, near ones first, and where each one is. */
	private final List<TileMeshes.Entry> drawn = new ArrayList<>();
	private final LongArrayList drawnTiles = new LongArrayList();
	/** Where nothing was to see until something has changed there. */
	private final LongArrayList emptyTiles = new LongArrayList();
	/** All tiles that made a difference, the coarse ones first. */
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
		var real = real(level);
		var substances = substances(level);
		keeper = new TileKeeper(store, real == null ? null : StoredWorld.of(real, folder, world),
				real == null || !Settings.get().explores ? null : new Explorer(real, world, reach), place, substances, world.hasSky(),
				changed::add, last);
		last = keeper;
		builder = new TileBuilder(keeper, substances, world.hasSky());
		var connection = Minecraft.getInstance().getConnection();
		remote = real == null && RemoteTiles.arePossible(connection) ? new RemoteTiles(connection, level, biomes, keeper) : null;
		meshes = new TileMeshes(FarTerrain.get());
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

	/** Whether there is one in every world that has a sky. */
	public static boolean isOn() {
		return Settings.get().horizon > 0 && isPossible();
	}

	public static boolean isPossible() {
		return !IS_SHADOWED && FarPainter.isPossible();
	}

	/** @return how many blocks away the last tile may begin */
	public static int reach() {
		return Settings.get().horizon * CHUNK;
	}

	/** The world of the player is another one now, or null. */
	public static void enter(ClientLevel level) {
		if (IS_SHADOWED) {
			Takeover.stop();
		}
		if (current != null) {
			current.leave();
			current = null;
		}
		// Where there is a ceiling, fog hides everything far away
		if (level != null && isOn() && !level.dimensionType().hasCeiling()) {
			current = new Horizon(level);
		}
	}

	/** The settings have changed. */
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
		if (IS_SHADOWED) {
			Takeover.finish(LAST_WAIT_MILLIS);
		}
		if (last != null) {
			last.join(LAST_WAIT_MILLIS);
		}
	}

	static Path folder(ClientLevel level) {
		var real = real(level);
		if (real != null) {
			return StoredWorld.folder(real);
		}
		var minecraft = Minecraft.getInstance();
		var data = minecraft.getCurrentServer();
		var name = data == null ? "server" : data.ip.replaceAll("[^A-Za-z0-9._-]", "_");
		// Behind one address there may be several worlds with the same dimensions
		var world = Long.toHexString(level.getBiomeManager().biomeZoomSeed);
		return StoredWorld.folder(minecraft.gameDirectory.toPath().resolve("damascium/horizon").resolve(name + "-" + world), level);
	}

	/** @return the world itself if it is on this computer, or null */
	private static ServerLevel real(ClientLevel level) {
		var server = Minecraft.getInstance().getSingleplayerServer();
		return server == null ? null : server.getLevel(level.dimension());
	}

	static Substances substances(ClientLevel level) {
		var shades = new float[Direction.values().length];
		for (var side : Direction.values()) {
			shades[side.get3DDataValue()] = level.getShade(side, !Engine.shadesItself());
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
		fresh.putAndMoveToLast(ChunkPos.asLong(x, z), System.nanoTime());
	}

	public void blockChanged(int chunkX, int chunkZ) {
		touched.add(ChunkPos.asLong(chunkX, chunkZ));
	}

	/** Has to be called while its light is still there. */
	public void chunkLeft(LevelChunk chunk) {
		long pos = chunk.getPos().toLong();
		boolean isFresh = fresh.containsKey(pos);
		fresh.remove(pos);
		if (touched.remove(pos) || isFresh) {
			scan(chunk);
		}
	}

	private void scan(LevelChunk chunk) {
		if (remote == null) {
			keeper.scan(ChunkBlocks.of(chunk, level, world));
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
		var chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(pos), ChunkPos.getZ(pos));
		if (chunk != null) {
			scan(chunk);
		}
	}

	private void scanFresh() {
		while (!fresh.isEmpty() && now - fresh.get(fresh.firstLongKey()) > LIGHT_NANOS) {
			long pos = fresh.firstLongKey();
			fresh.removeFirstLong();
			touched.remove(pos);
			scan(pos);
		}
	}

	private void leave() {
		touched.addAll(fresh.keySet());
		touched.forEach(this::scan);
		keeper.close();
		meshes.clear();
	}

	// What is drawn

	/** Before each picture. */
	public void update(Engine engine, Vec3 camera) {
		now = System.nanoTime();
		scanFresh();
		boolean isNew = takeFinished();
		findNear(engine, camera);
		double cell = cellDistance();
		if (isNew || cell != selectedCell || selectedFor == null || selectedFor.distanceToSqr(camera) > STEP * STEP) {
			selectedFor = camera;
			selectedCell = cell;
			select(camera);
		}
		ask();
		if (remote != null) {
			remote.ask(lookedAt, now);
		}
		if (now - lastTidied > TIDY_NANOS) {
			lastTidied = now;
			meshes.tidy(now);
		}
	}

	private boolean takeFinished() {
		boolean isNew = false;
		for (Long tile; (tile = changed.poll()) != null;) {
			isNew |= meshes.changed(tile);
		}
		for (int i = 0; i < MOST_NEW; i++) {
			var built = builder.next();
			if (built == null) {
				break;
			}
			meshes.take(built);
			isNew = true;
		}
		return isNew;
	}

	/** Finds the chunks that are drawn from their blocks. */
	private void findNear(Engine engine, Vec3 camera) {
		int chunks = Minecraft.getInstance().options.getEffectiveRenderDistance();
		nearBlocks = chunks * CHUNK;
		int side = Math.max(16, Integer.highestOneBit(2 * chunks + 2) << 1);
		var place = new ChunkPos(BlockPos.containing(camera));
		boolean hasPack = TerrainPasses.current() != null;
		if (engine.completeVersion() == nearVersion && side == nearSide && place.toLong() == nearFor && hasPack == nearForPack) {
			return;
		}
		nearVersion = engine.completeVersion();
		nearSide = side;
		nearFor = place.toLong();
		keeper.playerMoved(place);
		nearForPack = hasPack;
		nearChunks = new long[side * side / Long.SIZE];
		engine.markComplete(nearChunks, side);
		if (hasPack) {
			fade(place, chunks / 2);
		}
	}

	/** Packs let both kinds of terrain run into each other, so there has to be something behind the last chunks. */
	private void fade(ChunkPos center, int chunks) {
		for (int bit = 0; bit < nearSide * nearSide; bit++) {
			// Where the bit stands for a chunk around the camera
			int x = (bit % nearSide - center.x + nearSide / 2 & nearSide - 1) - nearSide / 2;
			int z = (bit / nearSide - center.z + nearSide / 2 & nearSide - 1) - nearSide / 2;
			if (x * x + z * z > chunks * chunks) {
				nearChunks[bit >> 6] &= ~(1L << bit);
			}
		}
	}

	/** @return beyond how many blocks a cell may be two blocks wide, half of it */
	private double cellDistance() {
		var minecraft = Minecraft.getInstance();
		double angle = Math.toRadians(minecraft.options.fov().get());
		double pixels = minecraft.getMainRenderTarget().height / (2 * Math.tan(angle / 2));
		// No cell may be larger than a chunk where some of them are near
		return Math.max(TileTree.cellDistance(pixels, Settings.get().horizonError), nearBlocks / 32.0);
	}

	private boolean staysInChunks(long tile) {
		int level = TileKey.level(tile);
		return level == 0 || selectedCell * (1 << level) < nearBlocks + CHUNK;
	}

	private State state(long tile) {
		var entry = meshes.use(tile, now);
		if (isInside(tile)) {
			return State.NOTHING;
		}
		lookedAt.add(tile);
		if (entry.hasToLookAgain()) {
			emptyTiles.add(tile);
		}
		return entry.state;
	}

	/** @return whether all of it is so near that no chunk of it will go soon */
	private boolean isInside(long tile) {
		int size = TileKey.blocks(TileKey.level(tile));
		double x = Math.max(Math.abs((double) TileKey.x(tile) * size - selectedFor.x),
				Math.abs((TileKey.x(tile) + 1.0) * size - selectedFor.x));
		double z = Math.max(Math.abs((double) TileKey.z(tile) * size - selectedFor.z),
				Math.abs((TileKey.z(tile) + 1.0) * size - selectedFor.z));
		return Math.sqrt(x * x + z * z) < nearBlocks - READY_BLOCKS;
	}

	private void select(Vec3 camera) {
		emptyTiles.clear();
		lookedAt.clear();
		tree.select(camera.x, camera.z, reach, selectedCell);
		drawnTiles.clear();
		drawnTiles.addAll(tree.drawn);
		drawnTiles.unstableSort((first, second) -> Double.compare(distance(first), distance(second)));
		drawn.clear();
		drawnTiles.forEach(tile -> drawn.add(meshes.use(tile, now)));
		tree.wanted.unstableSort((first, second) -> Double.compare(distance(first), distance(second)));
		isAnyMissing = true;
	}

	private double distance(long tile) {
		return TileKey.distance(tile, selectedFor.x, selectedFor.z);
	}

	/** What is missing comes first, then what has changed. */
	private void ask() {
		isAnyMissing = isAnyMissing && !(ask(tree.wanted) && ask(emptyTiles) && ask(drawnTiles));
	}

	/** @return whether somebody takes care of all of them now */
	private boolean ask(LongArrayList tiles) {
		int blend = Minecraft.getInstance().options.biomeBlendRadius().get();
		for (int i = 0; i < tiles.size(); i++) {
			if (meshes.onTheirWay() >= MOST_ON_THEIR_WAY) {
				return false;
			}
			long tile = tiles.getLong(i);
			if (meshes.ask(tile)) {
				builder.build(tile, staysInChunks(tile), blend);
			}
		}
		return true;
	}

	/** Without a shader pack, after the opaque terrain nearby. */
	public void draw(Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (!drawn.isEmpty()) {
			// Up to the corners of the last tiles
			float far = (float) Math.sqrt(2) * (reach + TileKey.blocks(TileTree.coarsest(reach, selectedCell)));
			painter().draw(this::list, view, projection, camera, far);
		}
	}

	/** Lists what a shader pack draws next. @return whether that is anything */
	public boolean listForPack(boolean isSolid) {
		list(FarTerrain.get(), isSolid);
		return !drawn.isEmpty();
	}

	/** Solid ones begin nearby, the others far away because they blend. */
	private void list(FarTerrain terrain, boolean isSolid) {
		terrain.leaveOut(nearChunks, nearSide);
		terrain.beginList();
		for (int i = 0; i < drawn.size(); i++) {
			int place = isSolid ? i : drawn.size() - 1 - i;
			var mesh = isSolid ? drawn.get(place).solid : drawn.get(place).clear;
			if (mesh != null) {
				long tile = drawnTiles.getLong(place);
				int size = TileKey.blocks(TileKey.level(tile));
				terrain.list(mesh, TileKey.x(tile) * size, level.getMinBuildHeight(), TileKey.z(tile) * size);
			}
		}
	}

	/** @return a part of a line for the debug screen */
	public String statistics() {
		return String.format("horizon %d tiles%s", drawn.size(), isComplete() ? "" : ", more to come");
	}

	private boolean isComplete() {
		return !isAnyMissing && meshes.onTheirWay() == 0 && fresh.isEmpty() && keeper.isResting() && changed.isEmpty();
	}
}
