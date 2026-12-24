package de.raindancer118.damascium.mixin.horizon;

import de.raindancer118.damascium.horizon.Horizon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link Horizon} what happens in the world. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	/** Others may show another world. */
	@Unique
	private boolean damascium$isPlayers() {
		return (Object) this == minecraft.levelRenderer;
	}

	@Inject(method = "setLevel", at = @At("HEAD"))
	private void damascium$enter(ClientLevel level, CallbackInfo ci) {
		if (damascium$isPlayers()) {
			Horizon.enter(level);
		}
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void damascium$finish(CallbackInfo ci) {
		if (damascium$isPlayers()) {
			Horizon.finish();
		}
	}

	@Inject(method = "allChanged", at = @At("HEAD"))
	private void damascium$looksChanged(CallbackInfo ci) {
		if (damascium$isPlayers() && Horizon.current() != null) {
			Horizon.current().looksChanged();
		}
	}

	@Inject(method = "onChunkLoaded", at = @At("HEAD"))
	private void damascium$chunkLoaded(ChunkPos pos, CallbackInfo ci) {
		if (damascium$isPlayers() && Horizon.current() != null) {
			Horizon.current().chunkLoaded(pos.x, pos.z);
		}
	}

	@Inject(method = "blockChanged", at = @At("HEAD"))
	private void damascium$blockChanged(BlockGetter level, BlockPos pos, BlockState before, BlockState after, int flags, CallbackInfo ci) {
		if (damascium$isPlayers() && Horizon.current() != null) {
			Horizon.current().blockChanged(pos.getX() >> 4, pos.getZ() >> 4);
		}
	}
}
