package de.raindancer118.damascium.mixin.world.ticking;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import de.raindancer118.damascium.world.LivingChunks;
import de.raindancer118.damascium.world.PlayerProximity;
import de.raindancer118.damascium.world.TickingChunks;
import de.raindancer118.damascium.world.TickingRules;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Goes through {@link TickingChunks} and {@link LivingChunks} instead of all chunks that are loaded. */
@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
	@Shadow
	@Final
	public ChunkMap chunkMap;
	@Shadow
	@Final
	private DistanceManager distanceManager;
	@Unique
	private final LivingChunks damascium$livingChunks = new LivingChunks();

	@Unique
	@SuppressWarnings("unchecked")
	private TickingChunks<ChunkHolder, ServerChunkCache.ChunkAndHolder> damascium$tickingChunks() {
		return ((TickingChunks.Keeper<ChunkHolder, ServerChunkCache.ChunkAndHolder>) chunkMap).damascium$tickingChunks();
	}

	@WrapOperation(
			method = "tickChunks",
			at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Lists;newArrayListWithCapacity(I)Ljava/util/ArrayList;"))
	private ArrayList<ServerChunkCache.ChunkAndHolder> damascium$call(int size,
			Operation<ArrayList<ServerChunkCache.ChunkAndHolder>> empty) {
		return TickingRules.IS_LIST_RELIABLE ? damascium$tickingChunks().list() : empty.call(size);
	}

	@WrapOperation(
			method = "tickChunks",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;getChunks()Ljava/lang/Iterable;"))
	private Iterable<ChunkHolder> damascium$nobodyIsMissing(ChunkMap chunks, Operation<Iterable<ChunkHolder>> all) {
		return TickingRules.IS_LIST_RELIABLE ? List.of() : all.call(chunks);
	}

	/** After this, Minecraft goes through a list with only the chunks that live. */
	@WrapOperation(
			method = "tickChunks",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/Util;shuffle(Ljava/util/List;Lnet/minecraft/util/RandomSource;)V"))
	private void damascium$shuffleLiving(List<ServerChunkCache.ChunkAndHolder> chunks, RandomSource random, Operation<Void> shuffle,
			@Local LocalRef<List<ServerChunkCache.ChunkAndHolder>> list) {
		if (TickingRules.IS_LIST_RELIABLE && !((LivingChunks.Forcing) distanceManager).damascium$hasForcedChunks()) {
			var proximity = ((PlayerProximity.Players) chunkMap).damascium$proximity();
			var living = damascium$livingChunks.shuffleLiving(chunks, damascium$tickingChunks(), proximity, random);
			if (living != null) {
				list.set(living);
				return;
			}
		}
		damascium$tickingChunks().invalidate();
		shuffle.call(chunks, random);
	}

	/** Most chunks have no changes that the players have to hear of. */
	@WrapOperation(method = "tickChunks", at = @At(value = "INVOKE", target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V"))
	private void damascium$onlyNews(List<ServerChunkCache.ChunkAndHolder> chunks, Consumer<ServerChunkCache.ChunkAndHolder> broadcast,
			Operation<Void> forEach) {
		if (TickingRules.ARE_CHANGES_RELIABLE) {
			damascium$tickingChunks().forEachChanged(chunk -> {
				((TickingChunks.Member) chunk.holder()).damascium$clearChanged();
				broadcast.accept(chunk);
			});
		} else {
			forEach.call(chunks, broadcast);
		}
	}
}
