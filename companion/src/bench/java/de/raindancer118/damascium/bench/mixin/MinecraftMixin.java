package de.raindancer118.damascium.bench.mixin;

import de.raindancer118.damascium.bench.Bench;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Measures the work of the processor per tick and per frame. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Unique
	private long bench$tickStart;
	@Unique
	private long bench$frameStart;

	@Inject(method = "tick", at = @At("HEAD"))
	private void bench$tickBegin(CallbackInfo ci) {
		bench$tickStart = System.nanoTime();
	}

	@Inject(method = "tick", at = @At("RETURN"))
	private void bench$tickEnd(CallbackInfo ci) {
		Bench.clientTick(System.nanoTime() - bench$tickStart);
	}

	@Inject(method = "runTick", at = @At("HEAD"))
	private void bench$frameBegin(boolean render, CallbackInfo ci) {
		bench$frameStart = System.nanoTime();
	}

	/** Everything up to the buffer swap is CPU work, the swap itself waits for the GPU. */
	@Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;updateDisplay()V"))
	private void bench$frameSubmitted(boolean render, CallbackInfo ci) {
		Bench.cpuFrame(System.nanoTime() - bench$frameStart);
	}

	@Inject(method = "runTick", at = @At("RETURN"))
	private void bench$frame(boolean render, CallbackInfo ci) {
		Bench.afterFrame();
	}
}
