package de.raindancer118.damascium.mixin.world.spawn;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.level.entity.Visibility;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Remembers the last answer whether entities tick in a chunk. Mobs look for a place around the same spot several times, nearly always in
 * the same chunk. Lemma "again the same chunk" of docs/proof/world.md.
 */
@Mixin(PersistentEntitySectionManager.class)
abstract class PersistentEntitySectionManagerMixin {
	/** Belongs to no chunk, because the key of a chunk leaves the lowest bits empty. */
	@Unique
	private static final long damascium$NO_CHUNK = 2;

	/** The key of a chunk with the answer as its lowest bit. Both in one number, so that another thread cannot come in between. */
	@Unique
	private long damascium$lastAnswer = damascium$NO_CHUNK;

	@WrapMethod(method = "canPositionTick(Lnet/minecraft/core/BlockPos;)Z")
	private boolean damascium$remember(BlockPos pos, Operation<Boolean> canPositionTick) {
		long key = SectionPos.getZeroNode(SectionPos.asLong(pos));
		long answer = damascium$lastAnswer;
		if ((answer & ~1) != key) {
			answer = key | (canPositionTick.call(pos) ? 1 : 0);
			damascium$lastAnswer = answer;
		}
		return (answer & 1) != 0;
	}

	@Inject(
			method = "updateChunkStatus(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/entity/Visibility;)V",
			at = @At("HEAD"))
	private void damascium$forget(ChunkPos chunk, Visibility visibility, CallbackInfo ci) {
		damascium$lastAnswer = damascium$NO_CHUNK;
	}
}
