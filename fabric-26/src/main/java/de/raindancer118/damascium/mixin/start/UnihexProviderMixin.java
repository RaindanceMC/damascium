package de.raindancer118.damascium.mixin.start;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.font.UnbakedGlyph;
import de.raindancer118.damascium.memory.CompactGlyphs;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.font.CodepointMap;
import net.minecraft.client.gui.font.providers.UnihexProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps the letters of the Unicode font as {@link CompactGlyphs} once they are read. */
@Mixin(UnihexProvider.class)
abstract class UnihexProviderMixin {
	@Shadow
	@Final
	@Mutable
	private CodepointMap<UnihexProvider.Glyph> glyphs;
	@Unique
	private CompactGlyphs damascium$glyphs;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void damascium$pack(CallbackInfo ci) {
		damascium$glyphs = CompactGlyphs.of(glyphs);
		if (damascium$glyphs != null) {
			glyphs = null;
		}
	}

	@WrapMethod(method = "getGlyph")
	private UnbakedGlyph damascium$unpack(int letter, Operation<UnbakedGlyph> original) {
		return damascium$glyphs != null ? damascium$glyphs.get(letter) : original.call(letter);
	}

	@WrapMethod(method = "getSupportedGlyphs")
	private IntSet damascium$letters(Operation<IntSet> original) {
		return damascium$glyphs != null ? damascium$glyphs.codePoints() : original.call();
	}
}
