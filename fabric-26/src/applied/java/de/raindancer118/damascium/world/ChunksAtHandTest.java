package de.raindancer118.damascium.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import de.raindancer118.damascium.Bare;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** This server can only look chunks up. Whoever wants a ticket from it runs into something that is not there. */
class ChunksAtHandTest {
	/** Knows only one structure. */
	private static final class Chunk extends LevelChunk {
		Map<Structure, LongSet> references;
		StructureStart start;

		private Chunk() {
			super(null, null);
		}

		@Override
		public Map<Structure, LongSet> getAllReferences() {
			return references;
		}

		@Override
		public StructureStart getStartForStructure(Structure structure) {
			return start;
		}
	}

	private final long key = ChunkPos.pack(3, 4);
	private final Chunk chunk = Bare.make(Chunk.class);
	private final Long2ObjectLinkedOpenHashMap<ChunkHolder> visible = new Long2ObjectLinkedOpenHashMap<>();
	private final ServerChunkCache cache = Bare.make(ServerChunkCache.class);

	ChunksAtHandTest() throws ReflectiveOperationException {
		var map = Bare.make(ChunkMap.class);
		Bare.put(map, ChunkMap.class, "visibleChunkMap", visible);
		Bare.put(cache, ServerChunkCache.class, ChunkMap.class, map);
		Bare.put(cache, ServerChunkCache.class, Thread.class, Thread.currentThread());
		Bare.put(cache, ServerChunkCache.class, RecentChunks.class, new RecentChunks());
	}

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** @param status how far the chunk is */
	private void give(int level, ChunkStatus status) {
		var holder = new ChunkHolder(new ChunkPos(3, 4), level, Chunks.HEIGHT, null, null, null);
		var futures = new AtomicReferenceArray<CompletableFuture<ChunkResult<LevelChunk>>>(ChunkStatus.getStatusList().size());
		futures.set(status.getIndex(), CompletableFuture.completedFuture(ChunkResult.of(chunk)));
		Bare.put(holder, GenerationChunkHolder.class, AtomicReferenceArray.class, futures);
		Bare.put(holder, GenerationChunkHolder.class, ChunkStatus.class, ChunkStatus.FULL);
		visible.put(key, holder);
	}

	private LevelChunk ticking() {
		return ((ChunksAtHand) cache).damascium$getTicking(key);
	}

	@Test
	void onlyFinishedOnesWhereBlocksTick() {
		assertNull(ticking());
		give(33, ChunkStatus.FULL);
		assertNull(ticking());
		give(32, ChunkStatus.FEATURES);
		assertNull(ticking());
		give(32, ChunkStatus.FULL);
		assertSame(chunk, ticking());
	}

	@Test
	void needNoTicket() {
		give(31, ChunkStatus.FULL);
		assertSame(chunk, cache.getChunk(3, 4, ChunkStatus.FULL, true));
	}

	@Test
	void answerForStructures() {
		give(32, ChunkStatus.FULL);
		var server = Bare.make(DedicatedServer.class);
		Bare.put(server, MinecraftServer.class, Thread.class, Thread.currentThread());
		var level = Bare.make(ServerLevel.class);
		Bare.put(level, ServerLevel.class, MinecraftServer.class, server);
		Bare.put(level, ServerLevel.class, ServerChunkCache.class, cache);
		Bare.put(level, Level.class, Holder.class, Holder.direct(Bare.make(DimensionType.class)));
		var structure = Bare.make(JigsawStructure.class);
		chunk.references = Map.of(structure, LongSet.of(key));
		chunk.start = new StructureStart(structure, new ChunkPos(3, 4), 0,
				new PiecesContainer(List.of(new StructurePiecesTest.Piece(new BoundingBox(0, 0, 0, 1, 1, 1)))));
		var manager = new StructureManager(level, null, null);
		assertSame(chunk.references, manager.getAllStructuresAt(new BlockPos(3 * 16 + 5, 70, 4 * 16 + 9)));
		var starts = new ArrayList<StructureStart>();
		manager.fillStartsForStructure(structure, new LongOpenHashSet(new long[] {key}), starts::add);
		assertEquals(List.of(chunk.start), starts);
	}
}
