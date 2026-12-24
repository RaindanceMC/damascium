package de.raindancer118.damascium.mixin.ui;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.ui.TitleView;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws {@link TitleView} instead of {@link TitleScreen}, whose buttons keep their work, and adds the one that leads back to the last
 * place.
 */
@Mixin(TitleScreen.class)
abstract class TitleScreenMixin extends Screen {
	@Unique
	private TitleView damascium$view;

	private TitleScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"))
	private void damascium$init(CallbackInfo ci) {
		damascium$view = Settings.get().titleScreen && !minecraft.isDemo() ? new TitleView((TitleScreen) (Object) this) : null;
		if (damascium$view != null && damascium$view.extraButton() != null) {
			addRenderableWidget(damascium$view.extraButton());
		}
	}

	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	private void damascium$render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		if (damascium$view != null) {
			damascium$view.draw(graphics, mouseX, mouseY, partialTick);
			ci.cancel();
		}
	}
}
