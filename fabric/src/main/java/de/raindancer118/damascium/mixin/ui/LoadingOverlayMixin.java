package de.raindancer118.damascium.mixin.ui;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.ui.LoadingView;
import de.raindancer118.damascium.ui.ShaderOverlay;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LoadingOverlay.class)
abstract class LoadingOverlayMixin {
	@Unique
	private static final float FADE_SECONDS = 0.45F;
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	@Final
	private ReloadInstance reload;
	@Shadow
	@Final
	private Consumer<Optional<Throwable>> onFinish;
	@Shadow
	private float currentProgress;
	@Unique
	private final LoadingView damascium$view = new LoadingView();
	@Unique
	private long damascium$finished;
	@Unique
	private long damascium$last;

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void damascium$render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		if (reload.isDone() && !reload.done().isCompletedExceptionally() && ShaderOverlay.prepares()) {
			ci.cancel();
			currentProgress = 1;
			ShaderOverlay.draw(damascium$view, graphics);
			return;
		}
		if (!Settings.get().loadingScreen) {
			return;
		}
		ci.cancel();
		long now = System.nanoTime();
		float seconds = damascium$last == 0 ? 0 : Math.min(0.1F, (now - damascium$last) / 1e9F);
		damascium$last = now;
		boolean done = damascium$finished != 0;
		float goal = done ? 1 : reload.getActualProgress();
		currentProgress += (goal - currentProgress) * (1 - (float) Math.exp(-seconds * (done ? 14 : 8)));
		float faded = done ? (now - damascium$finished) / 1e9F / FADE_SECONDS : 0;
		if (faded > 0 && minecraft.screen != null) {
			minecraft.screen.render(graphics, 0, 0, partialTick);
			graphics.flush();
		}
		damascium$view.draw(graphics, goal > 0.999F && currentProgress > 0.97F ? 1 : currentProgress, Math.clamp(1 - faded, 0, 1));
		if (faded >= 1) {
			minecraft.setOverlay(null);
		}
		if (!done && reload.isDone()) {
			damascium$finished = System.nanoTime();
			try {
				reload.checkExceptions();
				onFinish.accept(Optional.empty());
			} catch (Throwable failure) {
				onFinish.accept(Optional.of(failure));
			}
			if (minecraft.screen != null) {
				minecraft.screen.init(minecraft, graphics.guiWidth(), graphics.guiHeight());
			}
		}
	}
}
