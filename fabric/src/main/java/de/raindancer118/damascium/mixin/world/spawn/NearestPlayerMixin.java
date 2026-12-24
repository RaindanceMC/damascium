package de.raindancer118.damascium.mixin.world.spawn;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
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

/** Up to twelve places, one after the other, and nobody moves meanwhile. docs/proof/world.md, theorem 24. */
@Mixin(NaturalSpawner.class)
abstract class NearestPlayerMixin {
	@Unique
	private static final String damascium$SPAWN = "spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V";

	@Unique
	private static PlayerProximity damascium$close(ServerLevel level) {
		return ((PlayerProximity.Players) level.getChunkSource().chunkMap).damascium$close();
	}

	@Inject(method = damascium$SPAWN, at = @At("HEAD"))
	private static void damascium$begin(CallbackInfo ci, @Local(argsOnly = true) ServerLevel level) {
		damascium$close(level).nearest.forget();
	}

	@WrapOperation(
			method = damascium$SPAWN,
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/server/level/ServerLevel;getNearestPlayer(DDDDZ)Lnet/minecraft/world/entity/player/Player;"))
	private static Player damascium$nearest(ServerLevel level, double x, double y, double z, double far, boolean isPicky,
			Operation<Player> find) {
		return PlayerProximity.isMinecraftsNearest()
				? damascium$close(level).nearest.find(level.players(), EntitySelector.NO_SPECTATORS, x, y, z)
				: find.call(level, x, y, z, far, isPicky);
	}

	/** From here on others have their turn. */
	@Inject(method = "getMobForSpawn", at = @At("HEAD"))
	private static void damascium$somebodyAppears(ServerLevel level, EntityType<?> type, CallbackInfoReturnable<Mob> cir) {
		damascium$close(level).nearest.forget();
	}
}
