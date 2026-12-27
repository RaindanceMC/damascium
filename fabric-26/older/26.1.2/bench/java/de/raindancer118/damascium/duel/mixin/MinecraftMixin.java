package de.raindancer118.damascium.duel.mixin;

import de.raindancer118.damascium.duel.Duel;
import de.raindancer118.damascium.duel.Studio;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The clock of {@link Duel}: ticks, work of the processor and whole frames. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	static {
		if (Studio.FOLDER != null) {
			// Minecraft then checks everything that is given to the graphics card
			SharedConstants.IS_RUNNING_IN_IDE = true;
		}
	}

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
	private void duel$frameBegin(boolean advance, CallbackInfo ci) {
		duel$frameStart = System.nanoTime();
	}

	/** Submitting and presenting wait for the graphics card. */
	@Inject(
			method = {"renderFrame", "runTick"},
			at = {
				@At(
						value = "INVOKE",
						target = "Lcom/mojang/blaze3d/systems/RenderSystem;flipFrame(Lcom/mojang/blaze3d/TracyFrameCapture;)V"),
				@At(
						value = "INVOKE",
						target = "Lcom/mojang/blaze3d/platform/Window;updateDisplay(Lcom/mojang/blaze3d/TracyFrameCapture;)V")})
	private void duel$frameSubmitted(boolean advance, CallbackInfo ci) {
		Duel.cpuFrame(System.nanoTime() - duel$frameStart);
	}

	@Inject(method = "runTick", at = @At("RETURN"))
	private void duel$frame(boolean advance, CallbackInfo ci) {
		Duel.afterFrame();
	}
}
