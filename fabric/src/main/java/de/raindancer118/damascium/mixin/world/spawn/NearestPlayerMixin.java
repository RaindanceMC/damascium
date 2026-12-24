package de.raindancer118.damascium.mixin.world.spawn;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.world.NearestPlayers;
import de.raindancer118.damascium.world.PlayerProximity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.NaturalSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Searches for the player next to each of up to twelve positions with {@link NearestPlayers}. Nobody moves until a mob spawns. Theorem 24
 * of docs/proof/world.md.
 */
@Mixin(NaturalSpawner.class)
abstract class NearestPlayerMixin {
	@Unique
	private static final String damascium$SPAWN = "spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V";

	@Unique
	private static NearestPlayers<Player> damascium$nearestPlayers(ServerLevel level) {
		return ((PlayerProximity.Players) level.getChunkSource().chunkMap).damascium$proximity().nearest;
	}

	@Inject(method = damascium$SPAWN, at = @At("HEAD"))
	private static void damascium$invalidateBefore(CallbackInfo ci, @Local(argsOnly = true) ServerLevel level) {
		damascium$nearestPlayers(level).invalidate();
	}

	@WrapOperation(
			method = damascium$SPAWN,
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/server/level/ServerLevel;getNearestPlayer(DDDDZ)Lnet/minecraft/world/entity/player/Player;"))
	private static Player damascium$findNearest(ServerLevel level, double x, double y, double z, double maxDistance,
			boolean ignoresCreative, Operation<Player> getNearestPlayer) {
		return PlayerProximity.isSearchUnchanged()
				? damascium$nearestPlayers(level).find(level.players(), EntitySelector.NO_SPECTATORS, x, y, z)
				: getNearestPlayer.call(level, x, y, z, maxDistance, ignoresCreative);
	}

	/** From here on code of the mob runs, which may move players. */
	@Inject(method = "getMobForSpawn", at = @At("HEAD"))
	private static void damascium$invalidateOnSpawn(ServerLevel level, EntityType<?> type, CallbackInfoReturnable<Mob> cir) {
		damascium$nearestPlayers(level).invalidate();
	}
}
