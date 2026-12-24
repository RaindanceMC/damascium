package de.raindancer118.damascium.mixin.world.spawn;

import de.raindancer118.damascium.world.PlayerProximity;
import net.minecraft.server.level.PlayerMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps the players of {@link PlayerProximity} the same as those of Minecraft's map. */
@Mixin(PlayerMap.class)
abstract class PlayerMapMixin implements PlayerProximity.Players {
	@Unique
	private final PlayerProximity damascium$proximity = new PlayerProximity();

	@Override
	public PlayerProximity damascium$proximity() {
		return damascium$proximity;
	}

	@Inject(method = "addPlayer", at = @At("RETURN"))
	private void damascium$addPlayer(ServerPlayer player, boolean isIgnored, CallbackInfo ci) {
		damascium$proximity.add(player);
	}

	@Inject(method = "removePlayer", at = @At("RETURN"))
	private void damascium$removePlayer(ServerPlayer player, CallbackInfo ci) {
		damascium$proximity.remove(player);
	}
}
