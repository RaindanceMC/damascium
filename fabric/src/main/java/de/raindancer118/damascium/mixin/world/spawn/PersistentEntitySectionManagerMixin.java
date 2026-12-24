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

/** Mobs look for a place around the same spot several times, and nearly always in the same chunk next to it. */
@Mixin(PersistentEntitySectionManager.class)
abstract class PersistentEntitySectionManagerMixin {
	/** The name of a chunk leaves the lowest bits empty. */
	@Unique
	private static final long damascium$NOWHERE = 2;

	/** The name of a chunk with the answer as its lowest bit. Both in one number, so another thread cannot come in between. */
	@Unique
	private long damascium$last = damascium$NOWHERE;

	@WrapMethod(method = "canPositionTick(Lnet/minecraft/core/BlockPos;)Z")
	private boolean damascium$remember(BlockPos pos, Operation<Boolean> ask) {
		long name = SectionPos.getZeroNode(SectionPos.asLong(pos));
		long last = damascium$last;
		if ((last & ~1) != name) {
			damascium$last = last = name | (ask.call(pos) ? 1 : 0);
		}
		return (last & 1) != 0;
	}

	@Inject(
			method = "updateChunkStatus(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/entity/Visibility;)V",
			at = @At("HEAD"))
	private void damascium$forget(ChunkPos chunk, Visibility visibility, CallbackInfo ci) {
		damascium$last = damascium$NOWHERE;
	}
}
