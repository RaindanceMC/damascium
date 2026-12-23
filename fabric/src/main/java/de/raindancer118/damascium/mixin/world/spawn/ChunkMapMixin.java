package de.raindancer118.damascium.mixin.world.spawn;

import de.raindancer118.damascium.world.Close;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.PlayerMap;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkMap.class)
abstract class ChunkMapMixin implements Close.Players {
	@Shadow
	@Final
	private PlayerMap playerMap;

	@Override
	public Close damascium$close() {
		return ((Close.Players) (Object) playerMap).damascium$close();
	}

	@Inject(method = "anyPlayerCloseEnoughForSpawning", at = @At("HEAD"), cancellable = true)
	private void damascium$firstTheDistance(ChunkPos chunk, CallbackInfoReturnable<Boolean> cir) {
		if (!damascium$close().isAnybody(chunk)) {
			cir.setReturnValue(false);
		}
	}
}
