package de.raindancer118.damascium.mixin.ui;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.ui.WorldView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.resources.language.I18n;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws {@link WorldView} instead of {@link LevelLoadingScreen}, with the chunks that this screen counts. */
@Mixin(LevelLoadingScreen.class)
abstract class LevelLoadingScreenMixin {
	@Shadow
	private LevelLoadTracker loadTracker;
	@Shadow
	private LevelLoadingScreen.Reason reason;

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void damascium$render(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (damascium$isOurs()) {
			var chunks = loadTracker.statusView();
			if (chunks == null) {
				WorldView.clearChunks();
			} else {
				WorldView.setChunks(chunks);
			}
			WorldView.draw(graphics, I18n.get("multiplayer.downloadingTerrain"));
			ci.cancel();
		}
	}

	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void damascium$noBackground(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		if (damascium$isOurs()) {
			ci.cancel();
		}
	}

	/** Portals keep their own picture. */
	@Unique
	private boolean damascium$isOurs() {
		return Settings.get().worldScreens && reason == LevelLoadingScreen.Reason.OTHER;
	}
}
