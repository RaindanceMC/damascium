package de.raindancer118.damascium.mixin.ground;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.ground.Neighborhoods;
import de.raindancer118.damascium.ground.ParallelFeatures;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Moves what stands on the ground of a chunk to the threads for background work, where {@link ParallelFeatures} allows it. */
@Mixin(ChunkStep.class)
abstract class ChunkStepMixin {
	@Shadow
	@Final
	private ChunkStatus targetStatus;

	/** The whole step, because the chunk only counts as decorated or ready for light once that is written down behind it. */
	@WrapMethod(method = "apply")
	private CompletableFuture<ChunkAccess> damascium$apart(WorldGenContext world, StaticCache2D<GenerationChunkHolder> around,
			ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> original) {
		if (!ParallelFeatures.isFor(world, targetStatus, chunk)
				|| !(world.level().getChunkSource().chunkMap instanceof Neighborhoods.Keeper keeper)) {
			return original.call(world, around, chunk);
		}
		var holder = around.get(chunk.getPos().x, chunk.getPos().z);
		return keeper.damascium$neighborhoods().run(chunk.getPos(), ParallelFeatures.reach(targetStatus), holder::getQueueLevel,
				() -> original.call(world, around, chunk));
	}
}
