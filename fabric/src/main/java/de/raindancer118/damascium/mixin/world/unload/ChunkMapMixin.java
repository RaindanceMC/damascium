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
 * A chunk that shall go while its neighbors still need it lines up again, and Minecraft asks it again and again until the tick has no time
 * left. Meanwhile
 * nobody works on what the neighbors wait for. docs/proof/world.md, theorem 11.
 */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
	/** Null outside of a tick: whoever closes the world has to wait until everything is saved. */
	@Unique
	private SingleRound damascium$round;

	@WrapOperation(
			method = "tick(Ljava/util/function/BooleanSupplier;)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/server/level/ChunkMap;processUnloads(Ljava/util/function/BooleanSupplier;)V"))
	private void damascium$oneTurnPerTick(ChunkMap self, BooleanSupplier hasTime, Operation<Void> original) {
		damascium$round = new SingleRound();
		try {
			original.call(self, hasTime);
		} finally {
			damascium$round = null;
		}
	}

	@WrapOperation(method = "processUnloads", at = @At(value = "INVOKE", target = "Ljava/util/Queue;poll()Ljava/lang/Object;"))
	private Object damascium$next(Queue<?> unloads, Operation<Object> original) {
		return damascium$round == null ? original.call(unloads) : damascium$round.next(unloads);
	}
}
