package de.raindancer118.damascium.mixin.preview;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The steps of a frame, which the preview takes without those for the interface. */
@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
	@Invoker("extractWindow")
	void damascium$extractWindow();

	@Invoker("extractOptions")
	void damascium$extractOptions();

	@Invoker("extractCamera")
	void damascium$extractCamera(DeltaTracker delta, float partialTicks, float partialTicksOfPlayer);
}
