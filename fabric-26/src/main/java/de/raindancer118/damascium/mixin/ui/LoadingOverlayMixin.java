package de.raindancer118.damascium.mixin.ui;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.ui.LoadingView;
import de.raindancer118.damascium.ui.ShaderOverlay;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws {@link LoadingView} instead of {@link LoadingOverlay}, which waits and fades for longer than it has to. What has to happen at the
 * end of loading happens here as well.
 */
@Mixin(LoadingOverlay.class)
abstract class LoadingOverlayMixin {
	/** So much of the way that is left the bar goes per second, while loading and afterwards. */
	@Unique
	private static final float damascium$SPEED = 8;
	@Unique
	private static final float damascium$FINAL_SPEED = 14;
	/** After a long frame the bar does not jump. */
	@Unique
	private static final float damascium$MAX_STEP_SECONDS = 0.1F;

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
	/** Nanoseconds, or 0 as long as the game still loads. */
	@Unique
	private long damascium$finishedAt;
	/** Nanoseconds of the last frame, or 0 before the first one. */
	@Unique
	private long damascium$lastFrame;

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void damascium$render(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (!Settings.get().loadingScreen) {
			return;
		}
		ci.cancel();
		long now = System.nanoTime();
		boolean isFinished = damascium$finishedAt != 0;
		float progress = damascium$moveBar(now, isFinished);
		float faded = isFinished ? (now - damascium$finishedAt) / 1e9F / LoadingView.FADE_SECONDS : 0;
		if (faded > 0) {
			LoadingView.drawNextScreen(graphics);
		}
		damascium$view.draw(graphics, progress, Math.clamp(1 - faded, 0, 1));
		if (faded >= 1 || isFinished && ShaderOverlay.isNeeded()) {
			minecraft.gui.setOverlay(null);
		}
		if (!isFinished && reload.isDone()) {
			damascium$finishLoading(graphics);
		}
	}

	/** Both would finish on their own, and later than we do. NeoForge has an overlay that draws itself and still needs them to finish. */
	@Inject(method = {"update", "tick"}, at = @At("HEAD"), cancellable = true)
	private void damascium$noOtherEnd(CallbackInfo ci) {
		if (Settings.get().loadingScreen && ((Object) this).getClass() == LoadingOverlay.class) {
			ci.cancel();
		}
	}

	/** @return how much of the bar is full. It follows the real progress smoothly, and the last bit is not worth waiting for */
	@Unique
	private float damascium$moveBar(long now, boolean isFinished) {
		float seconds = damascium$lastFrame == 0 ? 0 : Math.min(damascium$MAX_STEP_SECONDS, (now - damascium$lastFrame) / 1e9F);
		damascium$lastFrame = now;
		float goal = isFinished ? 1 : reload.getActualProgress();
		float speed = isFinished ? damascium$FINAL_SPEED : damascium$SPEED;
		currentProgress += (goal - currentProgress) * (1 - (float) Math.exp(-seconds * speed));
		return goal > 0.999F && currentProgress > 0.97F ? 1 : currentProgress;
	}

	/** Tells the game how it went and prepares the screen behind this one. */
	@Unique
	private void damascium$finishLoading(GuiGraphicsExtractor graphics) {
		damascium$finishedAt = System.nanoTime();
		try {
			reload.checkExceptions();
			onFinish.accept(Optional.empty());
		} catch (Throwable failure) {
			onFinish.accept(Optional.of(failure));
		}
		var next = minecraft.gui.screen();
		if (next != null) {
			next.init(graphics.guiWidth(), graphics.guiHeight());
		}
	}
}
