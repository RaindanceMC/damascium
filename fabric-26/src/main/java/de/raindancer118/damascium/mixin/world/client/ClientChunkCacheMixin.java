package de.raindancer118.damascium.mixin.world.client;

import com.llamalad7.mixinextras.sugar.Local;
import de.raindancer118.damascium.world.RainBiomes;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tells {@link RainBiomes} whenever biomes come into a level or go out of it. */
@Mixin(ClientChunkCache.class)
abstract class ClientChunkCacheMixin {
	@Shadow
	@Final
	private ClientLevel level;

	@Inject(method = "replaceWithPacketData", at = @At("RETURN"))
	private void damascium$chunkArrived(CallbackInfoReturnable<LevelChunk> cir, @Local(argsOnly = true, ordinal = 0) int x,
			@Local(argsOnly = true, ordinal = 1) int z) {
		((RainBiomes.Holding) level).damascium$rainBiomes().invalidateChunk(x, z);
	}

	@Inject(method = "replaceBiomes", at = @At("RETURN"))
	private void damascium$biomesReplaced(int x, int z, FriendlyByteBuf buffer, CallbackInfo ci) {
		((RainBiomes.Holding) level).damascium$rainBiomes().invalidateChunk(x, z);
	}

	@Inject(method = "drop", at = @At("RETURN"))
	private void damascium$chunkDropped(ChunkPos pos, CallbackInfo ci) {
		((RainBiomes.Holding) level).damascium$rainBiomes().invalidateChunk(pos.x(), pos.z());
	}

	@Inject(method = {"updateViewCenter", "updateViewRadius"}, at = @At("RETURN"))
	private void damascium$viewMoved(CallbackInfo ci) {
		((RainBiomes.Holding) level).damascium$rainBiomes().clear();
	}
}
