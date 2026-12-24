package de.raindancer118.damascium.mixin.world.arrival;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.world.UnpackedChunk;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelChunk.class)
abstract class LevelChunkMixin implements UnpackedChunk.Unpacked {
	@Unique
	private boolean damascium$unpacked;

	@Override
	public boolean damascium$isUnpacked() {
		return damascium$unpacked;
	}

	@Override
	public void damascium$unpacked(boolean unpacked) {
		damascium$unpacked = unpacked;
	}

	@WrapOperation(
			method = "replaceWithPacketData",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/level/chunk/LevelChunkSection;read(Lnet/minecraft/network/FriendlyByteBuf;)V"))
	private void damascium$readOnce(LevelChunkSection section, FriendlyByteBuf buffer, Operation<Void> original) {
		if (!damascium$unpacked) {
			original.call(section, buffer);
		}
	}

	/** Later packets for the same chunk are read as usual. */
	@WrapOperation(
			method = "replaceWithPacketData",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunk;initializeLightSources()V"))
	private void damascium$lightOnce(LevelChunk chunk, Operation<Void> original) {
		if (damascium$unpacked) {
			damascium$unpacked = false;
		} else {
			original.call(chunk);
		}
	}
}
