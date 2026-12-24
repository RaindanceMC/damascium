package de.raindancer118.damascium.duel.check.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.duel.check.Checks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Which chunks live in a tick, and in which order. */
@Mixin(value = ServerChunkCache.class, priority = 2000)
abstract class TurnsCheck {
	@Shadow
	@Final
	public ChunkMap chunkMap;
	@Shadow
	@Final
	ServerLevel level;
	@Unique
	private List<ChunkPos> damascium_duel$expected;
	@Unique
	private final List<ChunkPos> damascium_duel$turns = new ArrayList<>();

	@WrapOperation(
			method = "tickChunks",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/Util;shuffle(Ljava/util/List;Lnet/minecraft/util/RandomSource;)V"))
	private void damascium_duel$shuffleAll(List<ServerChunkCache.ChunkAndHolder> chunks, RandomSource random, Operation<Void> original) {
		var all = new ArrayList<>(chunks);
		var twin = new LegacyRandomSource(0);
		twin.seed.set(((LegacyRandomSource) random).seed.get());
		original.call(chunks, random);
		Util.shuffle(all, twin);
		Checks.same("state after shuffling", twin.seed.get() == ((LegacyRandomSource) random).seed.get(), () -> all.size() + " chunks");
		damascium_duel$expected = all.stream().map(chunk -> chunk.chunk().getPos())
				.filter(chunk -> level.isNaturalSpawningAllowed(chunk) && !chunkMap.getPlayersCloseForSpawning(chunk).isEmpty()).toList();
		damascium_duel$turns.clear();
	}

	@WrapOperation(
			method = "tickChunks",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunk;incrementInhabitedTime(J)V"))
	private void damascium_duel$turn(LevelChunk chunk, long time, Operation<Void> original) {
		damascium_duel$turns.add(chunk.getPos());
		original.call(chunk, time);
	}

	@Inject(method = "tickChunks", at = @At("RETURN"))
	private void damascium_duel$compare(CallbackInfo ci) {
		if (damascium_duel$expected != null) {
			var expected = damascium_duel$expected;
			Checks.same("chunks that live", expected.equals(damascium_duel$turns),
					() -> expected.size() + " instead of " + damascium_duel$turns.size());
			damascium_duel$expected = null;
		}
	}
}
