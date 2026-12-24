package de.raindancer118.damascium.platform;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectFunction;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent.AdditionalSectionRenderer;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.world.AuxiliaryLightManager;
import org.slf4j.LoggerFactory;

/**
 * What models may ask about the section they are built for, besides Minecraft's own questions. Created on the render thread, read by a
 * worker.
 */
public abstract class View implements BlockAndTintGetter {
	/** Whether block entities have render data to {@link #ask} for. On NeoForge they use {@link ModelData} instead. */
	public static final boolean ASKS = false;
	/** Whose failure was reported already. They would fail again in every section. */
	private static final Set<Class<?>> BROKEN = ConcurrentHashMap.newKeySet();
	private final ClientLevel level;
	private final LevelChunk[] chunks;
	/** What block entities tell their models, collected on the render thread because they expect no other one. */
	private final Long2ObjectFunction<ModelData> modelData;
	private final List<AdditionalSectionRenderer> extras;
	/** The view of Minecraft that mods expect, null without extras because it copies all blocks once more. */
	private final RenderChunkRegion forExtras;

	/**
	 * @param chunks the chunk itself and its eight neighbours, by row
	 * @param renderData always null here
	 */
	protected View(ClientLevel level, int x, int y, int z, LevelChunk[] chunks, Map<BlockPos, Object>[] renderData) {
		this.level = level;
		this.chunks = chunks;
		modelData = level.getModelDataManager().snapshotSectionRegion(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
		extras = extras(level, x, y, z);
		forExtras = extras.isEmpty() ? null : new RenderRegionCache().createRegion(level, SectionPos.of(x, y, z), false);
	}

	public static Map<BlockPos, Object> ask(Map<BlockPos, BlockEntity> blockEntities) {
		return Map.of();
	}

	private static List<AdditionalSectionRenderer> extras(ClientLevel level, int x, int y, int z) {
		return ClientHooks.gatherAdditionalRenderers(new BlockPos(x << 4, y << 4, z << 4), level);
	}

	/** @return true if a mod draws something in this section that belongs to no block */
	public static boolean hasExtras(ClientLevel level, int x, int y, int z) {
		return !extras(level, x, y, z).isEmpty();
	}

	/** Draws what belongs to no block. What fails stays invisible, the blocks around it do not. */
	public void drawExtras(Function<RenderType, VertexConsumer> layers) {
		for (var extra : extras) {
			try {
				ClientHooks.addAdditionalGeometry(List.of(extra), layers, forExtras, new PoseStack());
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
		int x = pos.x - chunks[4].getPos().x + 1;
		int z = pos.z - chunks[4].getPos().z + 1;
		return x < 0 || x > 2 || z < 0 || z > 2 || chunks[z * 3 + x] == null ? null : chunks[z * 3 + x].getAuxLightManager(pos);
	}

	@Override
	public float getShade(float normalX, float normalY, float normalZ, boolean shade) {
		return level.getShade(normalX, normalY, normalZ, shade);
	}
}
