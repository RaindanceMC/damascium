package de.raindancer118.damascium.platform;

import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

/** What models may ask about the section they are built for, besides Minecraft's own questions. Nothing so far. */
public abstract class View implements BlockAndTintGetter {
	/** Whether it is worth to {@link #ask}. */
	public static final boolean ASKS = false;

	private final ClientLevel level;

	protected View(ClientLevel level, int x, int y, int z, LevelChunk[] chunks, Map<BlockPos, Object>[] told) {
		this.level = level;
	}

	@Override
	public float getShade(Direction side, boolean shaded) {
		return level.getShade(side, shaded);
	}

	/** How bright this side of all blocks is. */
	protected float brightness(Direction side) {
		return level.getShade(side, true);
	}

	/** @return whether there is something to draw in a section without blocks. Nothing adds that here so far */
	public static boolean hasExtras(ClientLevel level, int x, int y, int z) {
		return false;
	}

	/** Block entities tell only the render thread what their models need to know. */
	public static Map<BlockPos, Object> ask(Map<BlockPos, BlockEntity> blockEntities) {
		return Map.of();
	}
}
