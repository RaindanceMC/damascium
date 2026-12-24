package de.raindancer118.damascium.duel.check.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.duel.check.Checks;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;

/** Whether somebody is close enough to a chunk for mobs. */
@Mixin(value = ChunkMap.class, priority = 2000)
abstract class PlayerRangeCheck {
	@WrapMethod(method = "anyPlayerCloseEnoughForSpawning")
	private boolean duel$anybody(ChunkPos chunk, Operation<Boolean> isAnybody) {
		boolean found = isAnybody.call(chunk);
		Checks.same("chunks with somebody close", found == !((ChunkMap) (Object) this).getPlayersCloseForSpawning(chunk).isEmpty(),
				chunk::toString);
		return found;
	}
}
