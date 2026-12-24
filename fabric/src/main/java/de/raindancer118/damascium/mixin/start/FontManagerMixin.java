package de.raindancer118.damascium.mixin.start;

import com.google.common.collect.Lists;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.font.GlyphProvider;
import de.raindancer118.damascium.start.FontSelection;
import it.unimi.dsi.fastutil.ints.IntCollection;
import it.unimi.dsi.fastutil.ints.IntSet;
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

/**
 * Prepares a {@link FontSelection} for each font on the threads that load it, and leaves out a search that finds nothing for tables.
 */
@Mixin(FontManager.class)
abstract class FontManagerMixin {
	@Shadow
	private static Set<FontOption> getFontOptions(Options options) {
		throw new AssertionError();
	}

	/** Minecraft asks for each letter once so that slow providers have it ready. Tables have nothing to get ready. */
	@WrapOperation(
			method = "finalizeProviderLoading",
			at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/ints/IntSet;addAll(Lit/unimi/dsi/fastutil/ints/IntCollection;)Z"))
	private boolean damascium$onlySlowOnes(IntSet letters, IntCollection more, Operation<Boolean> original,
			List<GlyphProvider.Conditional> providers) {
		return !FontSelection.areTables(providers) && original.call(letters, more);
	}

	/** Runs on the threads that load, once all letters of this font are there. */
	@Inject(method = "finalizeProviderLoading", at = @At("RETURN"))
	private void damascium$selectAhead(List<GlyphProvider.Conditional> providers, GlyphProvider.Conditional fallback, CallbackInfo ci) {
		FontSelection.prepare((FontSelection.Selector) new FontSet(null, FontManager.MISSING_FONT), Lists.reverse(providers),
				getFontOptions(Minecraft.getInstance().options));
	}

	@Inject(method = "apply", at = @At("RETURN"))
	private void damascium$forget(CallbackInfo ci) {
		FontSelection.clear();
	}
}
