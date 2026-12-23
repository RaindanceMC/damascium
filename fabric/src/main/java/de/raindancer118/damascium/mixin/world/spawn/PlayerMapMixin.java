package de.raindancer118.damascium.mixin.world.spawn;

import de.raindancer118.damascium.world.Close;
import net.minecraft.server.level.PlayerMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerMap.class)
abstract class PlayerMapMixin implements Close.Players {
	@Unique
	private final Close damascium$close = new Close();

	@Override
	public Close damascium$close() {
		return damascium$close;
	}

	@Inject(method = "addPlayer", at = @At("RETURN"))
	private void damascium$come(ServerPlayer player, boolean isIgnored, CallbackInfo ci) {
		damascium$close.come(player);
	}

	@Inject(method = "removePlayer", at = @At("RETURN"))
	private void damascium$go(ServerPlayer player, CallbackInfo ci) {
		damascium$close.go(player);
	}
}
