package de.raindancer118.damascium.mixin.start;

import de.raindancer118.damascium.start.BackgroundWork;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Minecraft looks for the biomes around all 128 strongholds whenever a world opens. That keeps every processor busy for a second, while the
 * world waits for its chunks. Only new chunks want to know where they are.
 */
@Mixin(ChunkGeneratorStructureState.class)
abstract class StructureStateMixin {
	@Unique
	private BackgroundWork damascium$later;

	@ModifyArg(
			method = "generateRingPositions",
			at = @At(
					value = "INVOKE",
					target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
	private Executor damascium$later(Executor workers) {
		if (damascium$later == null) {
			damascium$later = new BackgroundWork("Damascium strongholds", Duration.ofSeconds(10), workers);
		}
		return damascium$later;
	}

	@Inject(
			method = "getRingPositionsFor",
			at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;join()Ljava/lang/Object;"))
	private void damascium$now(ConcentricRingsStructurePlacement placement, CallbackInfoReturnable<List<ChunkPos>> cir) {
		if (damascium$later != null) {
			damascium$later.hurry();
		}
	}
}
