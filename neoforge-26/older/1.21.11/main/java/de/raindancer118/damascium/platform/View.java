package de.raindancer118.damascium.platform;

import it.unimi.dsi.fastutil.longs.Long2ObjectFunction;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent.AdditionalSectionRenderer;
import net.neoforged.neoforge.common.world.AuxiliaryLightManager;
import net.neoforged.neoforge.model.data.ModelData;
import org.slf4j.LoggerFactory;

/**
 * What models may ask about the section they are built for, besides Minecraft's own questions. Created on the render thread, read by a
 * worker.
 */
public abstract class View implements BlockAndTintGetter {
	/** Whether it is worth to {@link #ask}. NeoForge has {@link ModelData} for that. */
	public static final boolean ASKS = false;
	/** Whose failure was reported already. They would fail again in every section. */
	private static final Set<Class<?>> BROKEN = ConcurrentHashMap.newKeySet();

	private final ClientLevel level;
	private final LevelChunk[] chunks;
	/** What block entities tell their models, collected on the render thread because they expect no other one. */
	private final Long2ObjectFunction<ModelData> modelData;
	private final List<AdditionalSectionRenderer> extras;
	/** The view of Minecraft that mods expect, null without extras because it copies all blocks once more. */
	private final RenderSectionRegion forExtras;

	/** @param chunks the chunk itself and its eight neighbours, by row */
	protected View(ClientLevel level, int x, int y, int z, LevelChunk[] chunks, Map<BlockPos, Object>[] told) {
		this.level = level;
		this.chunks = chunks;
		modelData = level.getModelDataManager().snapshotSectionRegion(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
		extras = extras(level, x, y, z);
		forExtras = extras.isEmpty() ? null : new RenderRegionCache().createRegion(level, SectionPos.asLong(x, y, z));
	}

	@Override
	public float getShade(Direction side, boolean shaded) {
		return level.getShade(side, shaded);
	}

	@Override
	public float getShade(float x, float y, float z, boolean shaded) {
		return level.getShade(x, y, z, shaded);
	}

	/** How bright this side of all blocks is. */
	protected float brightness(Direction side) {
		return level.getShade(side, true);
	}

	private static List<AdditionalSectionRenderer> extras(ClientLevel level, int x, int y, int z) {
		return ClientHooks.gatherAdditionalRenderers(new BlockPos(x << 4, y << 4, z << 4), level);
	}

	/** @return true if a mod draws something in this section that belongs to no block */
	public static boolean hasExtras(ClientLevel level, int x, int y, int z) {
		return !extras(level, x, y, z).isEmpty();
	}

	/** Draws what belongs to no block. What fails stays invisible, the blocks around it do not. */
	public void drawExtras(BiConsumer<AdditionalSectionRenderer, RenderSectionRegion> drawer) {
		for (var extra : extras) {
			try {
				drawer.accept(extra, forExtras);
			} catch (RuntimeException | LinkageError failure) {
				if (BROKEN.add(extra.getClass())) {
					LoggerFactory.getLogger("Damascium").error("{} cannot draw at {}", extra, forExtras, failure);
				}
			}
		}
	}

	@Override
	public ModelData getModelData(BlockPos pos) {
		return modelData.get(pos.asLong());
	}

	@Override
	public AuxiliaryLightManager getAuxLightManager(ChunkPos pos) {
		int x = pos.x() - chunks[4].getPos().x() + 1;
		int z = pos.z() - chunks[4].getPos().z() + 1;
		return x < 0 || x > 2 || z < 0 || z > 2 || chunks[z * 3 + x] == null ? null : chunks[z * 3 + x].getAuxLightManager(pos);
	}

	/** Block entities say what their models need to know in another way here. */
	public static Map<BlockPos, Object> ask(Map<BlockPos, BlockEntity> blockEntities) {
		return Map.of();
	}
}
