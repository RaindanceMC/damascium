package de.raindancer118.damascium.mixin.world.spawn;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LocalMobCapCalculator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Remembers the players near the last chunk. All categories of mobs ask for the same one, one after the other. */
@Mixin(LocalMobCapCalculator.class)
abstract class LocalMobCapCalculatorMixin {
	@Unique
	private ChunkPos damascium$lastChunk;
	@Unique
	private List<ServerPlayer> damascium$lastPlayers;

	@WrapMethod(method = "getPlayersNear")
	private List<ServerPlayer> damascium$remember(ChunkPos chunk, Operation<List<ServerPlayer>> find) {
		if (!chunk.equals(damascium$lastChunk)) {
			damascium$lastPlayers = find.call(chunk);
			damascium$lastChunk = chunk;
		}
		return damascium$lastPlayers;
	}
}
