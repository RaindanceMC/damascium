package de.raindancer118.damascium.mixin.horizon;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.horizon.Horizon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Chunks have a place in a square that moves along with the player. After a long way, or with a shorter render distance, some of them are
 * out of it at once, and Minecraft does not unload those.
 */
@Mixin(ClientChunkCache.class)
abstract class ClientChunkCacheMixin {
	@Shadow
	@Final
	ClientLevel level;

	@WrapMethod(method = "updateViewCenter")
	private void damascium$centerMoves(int x, int z, Operation<Void> move) {
		damascium$forget(() -> move.call(x, z));
	}

	@WrapMethod(method = "updateViewRadius")
	private void damascium$radiusChanges(int chunks, Operation<Void> change) {
		damascium$forget(() -> change.call(chunks));
	}

	private void damascium$forget(Runnable some) {
		var horizon = level == Minecraft.getInstance().level ? Horizon.current() : null;
		if (horizon == null) {
			some.run();
		} else {
			horizon.forget(some);
		}
	}
}
