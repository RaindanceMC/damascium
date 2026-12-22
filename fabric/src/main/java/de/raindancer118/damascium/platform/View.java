package de.raindancer118.damascium.platform;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.Function;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.chunk.LevelChunk;

/** What models may ask about the section they are built for, besides Minecraft's own questions. Created on the render thread, read by a worker. */
public abstract class View implements BlockAndTintGetter {
	/** @param chunks the chunk itself and its eight neighbours, by row */
	protected View(ClientLevel level, int x, int y, int z, LevelChunk[] chunks) {
	}

	/** @return true if a mod draws something in this section that belongs to no block */
	public static boolean hasExtras(ClientLevel level, int x, int y, int z) {
		return false;
	}

	/** Draws what belongs to no block. */
	public void drawExtras(Function<RenderType, VertexConsumer> layers) {
	}
}
