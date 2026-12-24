package de.raindancer118.damascium.mixin.ground;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.ground.ParallelSurface;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Mixin;

/** Moves surface and caves of a chunk to the threads for background work, where {@link ParallelSurface} allows it. */
@Mixin(ChunkStatusTasks.class)
abstract class ChunkStatusTasksMixin {
	@WrapMethod(method = {"generateSurface", "generateCarvers"})
	private static CompletableFuture<ChunkAccess> damascium$aside(WorldGenContext world, ChunkStep step,
			StaticCache2D<GenerationChunkHolder> around, ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> original) {
		return ParallelSurface.isPossible(world, chunk)
				? CompletableFuture.supplyAsync(() -> original.call(world, step, around, chunk), Util.backgroundExecutor())
						.thenCompose(Function.identity())
				: original.call(world, step, around, chunk);
	}
}
