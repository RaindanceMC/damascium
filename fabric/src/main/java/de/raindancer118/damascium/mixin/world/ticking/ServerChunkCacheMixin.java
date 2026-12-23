package de.raindancer118.damascium.mixin.world.ticking;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.Roster;
import de.raindancer118.damascium.world.Ticking;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Those that tick are known, so nobody has to look for them among all the others. */
@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
	@Shadow
	@Final
	public ChunkMap chunkMap;

	@Unique
	@SuppressWarnings("unchecked")
	private Roster<ChunkHolder, ServerChunkCache.ChunkAndHolder> damascium$roster() {
		return ((Roster.Keeper<ChunkHolder, ServerChunkCache.ChunkAndHolder>) chunkMap).damascium$roster();
	}

	@WrapOperation(method = "tickChunks", at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Lists;newArrayListWithCapacity(I)Ljava/util/ArrayList;"))
	private ArrayList<ServerChunkCache.ChunkAndHolder> damascium$call(int size, Operation<ArrayList<ServerChunkCache.ChunkAndHolder>> empty) {
		return Ticking.IS_KNOWN ? damascium$roster().call() : empty.call(size);
	}

	@WrapOperation(method = "tickChunks", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;getChunks()Ljava/lang/Iterable;"))
	private Iterable<ChunkHolder> damascium$nobodyIsMissing(ChunkMap chunks, Operation<Iterable<ChunkHolder>> all) {
		return Ticking.IS_KNOWN ? List.of() : all.call(chunks);
	}

	/** Most have nothing to say. */
	@WrapOperation(method = "tickChunks", at = @At(value = "INVOKE", target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V"))
	private void damascium$onlyNews(List<ServerChunkCache.ChunkAndHolder> chunks, Consumer<ServerChunkCache.ChunkAndHolder> broadcast, Operation<Void> everybody) {
		if (Ticking.ARE_NEWS_KNOWN) {
			damascium$roster().forNews(chunk -> {
				((Roster.Member) chunk.holder()).damascium$isOld();
				broadcast.accept(chunk);
			});
		} else {
			everybody.call(chunks, broadcast);
		}
	}
}
