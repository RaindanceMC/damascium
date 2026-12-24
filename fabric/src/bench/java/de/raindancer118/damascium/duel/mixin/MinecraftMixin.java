package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.Duel;
import de.raindancer118.damascium.duel.GpuTimer;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The clock of {@link Duel}: ticks, work of the processor and whole frames. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Unique
	private long duel$tickStart;
	@Unique
	private long duel$frameStart;

	@Inject(method = "tick", at = @At("HEAD"))
	private void duel$tickBegin(CallbackInfo ci) {
		duel$tickStart = System.nanoTime();
	}

	@Inject(method = "tick", at = @At("RETURN"))
	private void duel$tickEnd(CallbackInfo ci) {
		Duel.clientTick(System.nanoTime() - duel$tickStart);
	}

	@Inject(method = "runTick", at = @At("HEAD"))
	private void duel$frameBegin(boolean render, CallbackInfo ci) {
		duel$frameStart = System.nanoTime();
	}

	/** Everything up to the buffer swap is CPU work, the swap itself waits for the GPU. */
	@Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;updateDisplay()V"))
	private void duel$frameSubmitted(boolean render, CallbackInfo ci) {
		Duel.cpuFrame(System.nanoTime() - duel$frameStart);
		GpuTimer.beforeSwap();
	}

	@Inject(method = "runTick", at = @At("RETURN"))
	private void duel$frame(boolean render, CallbackInfo ci) {
		Duel.afterFrame();
	}
}
