package de.raindancer118.damascium.mixin.world.entity;

import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Answers at once that nobody is in a team if there are no teams. Animals in a crowd ask for the team of everyone they touch. */
@Mixin(Scoreboard.class)
abstract class ScoreboardMixin {
	@Shadow
	@Final
	private Object2ObjectMap<String, PlayerTeam> teamsByPlayer;

	@Inject(method = "getPlayersTeam", at = @At("HEAD"), cancellable = true)
	private void damascium$skipWithoutTeams(String name, CallbackInfoReturnable<PlayerTeam> cir) {
		if (teamsByPlayer.isEmpty()) {
			cir.setReturnValue(null);
		}
	}
}
