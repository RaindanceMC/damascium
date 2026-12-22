package de.raindancer118.damascium.mixin.start;

import com.google.common.collect.Lists;
import com.mojang.blaze3d.font.GlyphProvider;
import de.raindancer118.damascium.start.Selection;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.font.FontManager;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FontManager.class)
abstract class FontManagerMixin {
	@Shadow
	private static Set<FontOption> getFontOptions(Options options) {
		throw new AssertionError();
	}

	/** Runs on the threads that load, once all letters of this font are there. */
	@Inject(method = "finalizeProviderLoading", at = @At("RETURN"))
	private void damascium$selectAhead(List<GlyphProvider.Conditional> providers, GlyphProvider.Conditional fallback, CallbackInfo ci) {
		Selection.prepare((Selection.Selector) new FontSet(null, FontManager.MISSING_FONT), Lists.reverse(providers), getFontOptions(Minecraft.getInstance().options));
	}

	@Inject(method = "apply", at = @At("RETURN"))
	private void damascium$forget(CallbackInfo ci) {
		Selection.forget();
	}
}
