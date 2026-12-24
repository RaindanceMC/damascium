package de.raindancer118.damascium.platform;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.fabric.api.blockview.v2.RenderDataBlockEntity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * What models may ask about the section they are built for, besides Minecraft's own questions. Created on the render thread, read by a
 * worker.
 */
public abstract class View implements BlockAndTintGetter {
	/** Whether block entities may have render data at all. If not, nobody has to {@link #ask} for it. */
	public static final boolean ASKS = Platform.isLoaded("fabric-block-view-api-v2");
	private final ClientLevel level;
	private final int x;
	private final int z;
	private final Map<BlockPos, Object>[] renderData;

	/**
	 * @param chunks the chunk itself and its eight neighbours, by row
	 * @param renderData what {@link #ask} returned for each of these chunks, null if nothing
	 */
	protected View(ClientLevel level, int x, int y, int z, LevelChunk[] chunks, Map<BlockPos, Object>[] renderData) {
		this.level = level;
		this.x = x;
		this.z = z;
		this.renderData = renderData;
	}

	/** @return what each block entity has to tell its model. Only on the render thread, because they expect no other one */
	public static Map<BlockPos, Object> ask(Map<BlockPos, BlockEntity> blockEntities) {
		var renderData = new HashMap<BlockPos, Object>();
		blockEntities.forEach((pos, blockEntity) -> {
			var data = ((RenderDataBlockEntity) blockEntity).getRenderData();
			if (data != null) {
				renderData.put(pos, data);
			}
		});
		return renderData;
	}

	/** @return true if a mod draws something in this section that belongs to no block */
	public static boolean hasExtras(ClientLevel level, int x, int y, int z) {
		return false;
	}

	/** Draws what belongs to no block. */
	public void drawExtras(Function<RenderType, VertexConsumer> layers) {}

	// Fabric API adds these three questions to every view, with answers that only fit an empty world
	public Object getBlockEntityRenderData(BlockPos pos) {
		int column = (pos.getX() >> 4) - x + 1;
		int row = (pos.getZ() >> 4) - z + 1;
		if (renderData == null || column < 0 || column > 2 || row < 0 || row > 2 || renderData[row * 3 + column] == null) {
			return null;
		}
		return renderData[row * 3 + column].get(pos);
	}

	public boolean hasBiomes() {
		return true;
	}

	public Holder<Biome> getBiomeFabric(BlockPos pos) {
		return level.getBiome(pos);
	}
}
