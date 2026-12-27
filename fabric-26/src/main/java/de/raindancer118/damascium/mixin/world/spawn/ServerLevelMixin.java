package de.raindancer118.damascium.mixin.world.spawn;

import de.raindancer118.damascium.world.NearestPlayers;
import de.raindancer118.damascium.world.SpawningLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Every world has its own players. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin implements SpawningLevel {
	@Unique
	private final NearestPlayers<Player> damascium$nearestPlayers = new NearestPlayers<>();

	@Override
	public NearestPlayers<Player> damascium$nearestPlayers() {
		return damascium$nearestPlayers;
	}
}
