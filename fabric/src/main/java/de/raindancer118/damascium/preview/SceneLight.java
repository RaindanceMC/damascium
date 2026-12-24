package de.raindancer118.damascium.preview;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.lighting.LevelLightEngine;

/** The light that {@link Scene} has calculated. Nothing here ever changes it. */
final class SceneLight extends LevelLightEngine {
	private static final DataLayer DARK = new DataLayer(0);
	private static final DataLayer BRIGHT = new DataLayer(15);

	private final Map<Long, DataLayer> sky = new ConcurrentHashMap<>();
	private final Map<Long, DataLayer> lamps = new ConcurrentHashMap<>();
	private final LayerLightEventListener skyLight = new Layer(sky, BRIGHT);
	private final LayerLightEventListener lampLight = new Layer(lamps, DARK);

	private record Layer(Map<Long, DataLayer> known, DataLayer otherwise) implements LayerLightEventListener {
		@Override
		public DataLayer getDataLayerData(SectionPos pos) {
			return known.getOrDefault(pos.asLong(), otherwise);
		}

		@Override
		public int getLightValue(BlockPos pos) {
			return getDataLayerData(SectionPos.of(pos)).get(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
		}

		@Override
		public void checkBlock(BlockPos pos) {
		}

		@Override
		public boolean hasLightWork() {
			return false;
		}

		@Override
		public int runLightUpdates() {
			return 0;
		}

		@Override
		public void updateSectionStatus(SectionPos pos, boolean isEmpty) {
		}

		@Override
		public void setLightEnabled(ChunkPos pos, boolean isEnabled) {
		}

		@Override
		public void propagateLightSources(ChunkPos pos) {
		}
	}

	private interface Asked {
		int at(int x, int y, int z);
	}

	SceneLight(LightChunkGetter chunks) {
		super(chunks, false, false);
	}

	void add(Scene.Column column, int sections, int bottom) {
		for (int i = 0; i < sections; i++) {
			long place = SectionPos.asLong(column.x, bottom + i, column.z);
			int from = bottom + i << 4;
			if (column.isSolid(i)) {
				sky.put(place, DARK);
			} else if (column.isLit(i) || column.isInCamp(i)) {
				sky.put(place, layer((x, y, z) -> column.sky(x, from + y, z)));
			}
			if (column.isInCamp(i)) {
				lamps.put(place, layer((x, y, z) -> column.lamps(x, from + y, z)));
			}
		}
	}

	private static DataLayer layer(Asked light) {
		var layer = new DataLayer();
		for (int i = 0; i < 4096; i++) {
			layer.set(i & 15, i >> 8, i >> 4 & 15, light.at(i & 15, i >> 8, i >> 4 & 15));
		}
		return layer;
	}

	@Override
	public LayerLightEventListener getLayerListener(LightLayer layer) {
		return layer == LightLayer.SKY ? skyLight : lampLight;
	}

	@Override
	public int getRawBrightness(BlockPos pos, int darker) {
		return Math.max(skyLight.getLightValue(pos) - darker, lampLight.getLightValue(pos));
	}

	@Override
	public boolean lightOnInSection(SectionPos pos) {
		return true;
	}
}
