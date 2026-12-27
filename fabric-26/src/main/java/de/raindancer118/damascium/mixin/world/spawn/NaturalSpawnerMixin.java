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

/**
 * Skips positions where no mob can spawn with {@link SpawnDraws}, and asks the cheaper of two questions about the others first.
 */
@Mixin(NaturalSpawner.class)
abstract class NaturalSpawnerMixin {
	@Inject(method = "spawnForChunk", at = @At("HEAD"))
	private static void damascium$beginChunk(CallbackInfo ci, @Local(argsOnly = true) NaturalSpawner.SpawnState state) {
		((SpawnDraws.Holder) state).damascium$spawnDraws().beginChunk();
	}

	@WrapOperation(
			method = "spawnForChunk",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/NaturalSpawner;spawnCategoryForChunk(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/LevelChunk;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V"))
	private static void damascium$skipQuietPlaces(MobCategory category, ServerLevel level, LevelChunk chunk,
			NaturalSpawner.SpawnPredicate filter, NaturalSpawner.AfterSpawnCallback callback, Operation<Void> spawn,
			@Local(argsOnly = true) NaturalSpawner.SpawnState state) {
		if (!SpawnDraws.skipIfQuiet(((SpawnDraws.Holder) state).damascium$spawnDraws(), chunk, level.getRandom())) {
			spawn.call(category, level, chunk, filter, callback);
		}
	}

	/** Most positions are in the air, which is easier to see than which mobs belong there. Lemma "first the ground". */
	@WrapOperation(
			method = "isValidSpawnPostitionForType",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/NaturalSpawner;canSpawnMobAt(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/world/level/biome/MobSpawnSettings$SpawnerData;Lnet/minecraft/core/BlockPos;)Z"))
	private static boolean damascium$checkPositionFirst(ServerLevel level, StructureManager structures, ChunkGenerator generator,
			MobCategory category, MobSpawnSettings.SpawnerData mob, BlockPos pos, Operation<Boolean> canSpawnMobAt) {
		return SpawnPlacements.isSpawnPositionOk(mob.type(), level, pos)
				&& canSpawnMobAt.call(level, structures, generator, category, mob, pos);
	}
}
