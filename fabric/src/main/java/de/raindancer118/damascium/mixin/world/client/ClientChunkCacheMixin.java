package de.raindancer118.damascium.mixin.world.client;

import de.raindancer118.damascium.world.BiomeAmbience;
import de.raindancer118.damascium.world.SkyColors;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** All ways for biomes to get into a level and out of it. */
@Mixin(ClientChunkCache.class)
abstract class ClientChunkCacheMixin {
	@Shadow
	@Final
	ClientLevel level;

	@Shadow
	public abstract LevelChunk getChunk(int x, int z, ChunkStatus status, boolean orEmpty);

	@Inject(method = "replaceWithPacketData", at = @At("RETURN"))
	private void damascium$arrived(int x, int z, FriendlyByteBuf buffer, CompoundTag heightmaps,
			Consumer<ClientboundLevelChunkPacketData.BlockEntityTagOutput> blockEntities, CallbackInfoReturnable<LevelChunk> cir) {
		damascium$listen(x, z, cir.getReturnValue());
	}

	@Inject(method = "replaceBiomes", at = @At("RETURN"))
	private void damascium$changed(int x, int z, FriendlyByteBuf buffer, CallbackInfo ci) {
		damascium$listen(x, z, getChunk(x, z, ChunkStatus.FULL, false));
	}

	@Inject(method = "drop", at = @At("RETURN"))
	private void damascium$gone(ChunkPos pos, CallbackInfo ci) {
		((SkyColors.Holding) level).damascium$haze().change(pos.x, pos.z);
	}

	@Inject(method = {"updateViewCenter", "updateViewRadius"}, at = @At("RETURN"))
	private void damascium$moved(CallbackInfo ci) {
		((SkyColors.Holding) level).damascium$haze().change();
	}

	@Unique
	private void damascium$listen(int x, int z, LevelChunk chunk) {
		((SkyColors.Holding) level).damascium$haze().change(x, z);
		if (chunk != null) {
			((BiomeAmbience.Holding) level).damascium$ambience().arrive(chunk.getSections());
		}
	}
}
