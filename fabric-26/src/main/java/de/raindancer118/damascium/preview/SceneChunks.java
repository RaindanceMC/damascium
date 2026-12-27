package de.raindancer118.damascium.preview;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.lighting.LevelLightEngine;

/** The chunks of a {@link SceneLevel}, from any distance. */
final class SceneChunks extends ClientChunkCache {
	private final Map<Long, LevelChunk> chunks = new ConcurrentHashMap<>();
	/** Minecraft's own renderer wants to know what is new. Null while the parent is being made. */
	private LongOpenHashSet arrived = new LongOpenHashSet();
	private LongOpenHashSet empty = new LongOpenHashSet();
	private LongOpenHashSet arrivedBefore = new LongOpenHashSet();
	private LongOpenHashSet emptyBefore = new LongOpenHashSet();
	final SceneLight light = new SceneLight(this);
	private final int lowest;

	SceneChunks(SceneLevel level) {
		super(level, 2);
		lowest = level.getMinSectionY();
	}

	@Override
	public LevelChunk getChunk(int x, int z, ChunkStatus status, boolean orEmpty) {
		var chunk = chunks.get(ChunkPos.pack(x, z));
		return chunk != null || !orEmpty ? chunk : super.getChunk(x, z, status, true);
	}

	boolean has(int x, int z) {
		return chunks.containsKey(ChunkPos.pack(x, z));
	}

	@Override
	public LevelLightEngine getLightEngine() {
		// Asked while the parent is not done yet
		return light == null ? super.getLightEngine() : light;
	}

	void add(LevelChunk chunk) {
		var pos = chunk.getPos();
		chunks.put(pos.pack(), chunk);
		arrived.add(pos.pack());
		for (int i = 0; i < chunk.getSections().length; i++) {
			if (chunk.getSections()[i].hasOnlyAir()) {
				empty.add(SectionPos.asLong(pos.x(), lowest + i, pos.z()));
			}
		}
	}

	@Override
	public LongOpenHashSet addedLoadedChunks() {
		return arrived;
	}

	@Override
	public LongOpenHashSet addedEmptySections() {
		return empty;
	}

	/** What is new until now is still read in this picture. */
	@Override
	public void flipUpdateTrackingSets() {
		var chunksOfNext = arrivedBefore;
		arrivedBefore = arrived;
		arrived = chunksOfNext;
		arrived.clear();
		var airOfNext = emptyBefore;
		emptyBefore = empty;
		empty = airOfNext;
		empty.clear();
	}

	@Override
	public void onLightUpdate(LightLayer layer, SectionPos pos) {}

	@Override
	public int getLoadedChunksCount() {
		return chunks.size();
	}
}
