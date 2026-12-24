package de.raindancer118.damascium.mixin.world.unload;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.SingleRound;
import java.util.Queue;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Asks each chunk that nobody needs only once per tick whether it can go, see {@link SingleRound}. Theorem 11 of docs/proof/world.md.
 */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
	/** Null outside of a tick, because whoever closes the world has to wait until everything is saved. */
	@Unique
	private SingleRound damascium$round;

	@WrapOperation(
			method = "tick(Ljava/util/function/BooleanSupplier;)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/server/level/ChunkMap;processUnloads(Ljava/util/function/BooleanSupplier;)V"))
	private void damascium$unloadOnce(ChunkMap self, BooleanSupplier hasTime, Operation<Void> original) {
		damascium$round = new SingleRound();
		try {
			original.call(self, hasTime);
		} finally {
			damascium$round = null;
		}
	}

	@WrapOperation(method = "processUnloads", at = @At(value = "INVOKE", target = "Ljava/util/Queue;poll()Ljava/lang/Object;"))
	private Object damascium$poll(Queue<?> unloads, Operation<Object> original) {
		return damascium$round == null ? original.call(unloads) : damascium$round.poll(unloads);
	}
}
