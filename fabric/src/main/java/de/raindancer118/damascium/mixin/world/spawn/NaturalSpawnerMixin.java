package de.raindancer118.damascium.mixin.world.spawn;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.world.SpawnDraws;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NaturalSpawner.class)
abstract class NaturalSpawnerMixin {
	@Inject(method = "spawnForChunk", at = @At("HEAD"))
	private static void damascium$begin(CallbackInfo ci, @Local(argsOnly = true) NaturalSpawner.SpawnState state) {
		((SpawnDraws.Holder) state).damascium$draws().begin();
	}

	@WrapOperation(
			method = "spawnForChunk",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/NaturalSpawner;spawnCategoryForChunk(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V"))
	private static void damascium$skipQuietPlaces(MobCategory kind, ServerLevel level, LevelChunk chunk,
			NaturalSpawner.SpawnPredicate mayAppear, NaturalSpawner.AfterSpawnCallback appeared, Operation<Void> spawn,
			@Local(argsOnly = true) NaturalSpawner.SpawnState state) {
		if (!SpawnDraws.isQuiet(((SpawnDraws.Holder) state).damascium$draws(), chunk, level.getRandom())) {
			spawn.call(kind, level, chunk, mayAppear, appeared);
		}
	}

	/** Most places are in the air. That is easier to see than which mobs belong there. */
	@WrapOperation(
			method = "isValidSpawnPostitionForType",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/NaturalSpawner;canSpawnMobAt(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/world/level/biome/MobSpawnSettings$SpawnerData;Lnet/minecraft/core/BlockPos;)Z"))
	private static boolean damascium$firstTheGround(ServerLevel level, StructureManager structures, ChunkGenerator generator,
			MobCategory kind, MobSpawnSettings.SpawnerData mob, BlockPos pos, Operation<Boolean> belongsHere) {
		return SpawnPlacements.isSpawnPositionOk(mob.type, level, pos) && belongsHere.call(level, structures, generator, kind, mob, pos);
	}
}
