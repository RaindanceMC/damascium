package de.raindancer118.damascium.mixin.world.ticking;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Makes a {@code ChunkAndHolder}. An access widener is not enough for the constructor of a record, at least not where NeoForge does not
 * compile Minecraft again.
 */
@Mixin(ServerChunkCache.ChunkAndHolder.class)
public interface ChunkAndHolderAccessor {
	@Invoker("<init>")
	static ServerChunkCache.ChunkAndHolder damascium$pair(LevelChunk chunk, ChunkHolder holder) {
		throw new AssertionError();
	}
}
