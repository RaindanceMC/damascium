package de.raindancer118.damascium.mixin.world.tags;

import de.raindancer118.damascium.world.TagBits;
import java.util.Collection;
import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Answers whether a block or item has a tag from one bit, see {@link TagBits}. */
@Mixin(Holder.Reference.class)
abstract class HolderReferenceMixin<T> {
	/** Null if one of the tags has no number. */
	@Unique
	private long[] damascium$tagBits;

	@Inject(method = "bindTags", at = @At("RETURN"))
	private void damascium$computeTagBits(Collection<TagKey<T>> tags, CallbackInfo ci) {
		damascium$tagBits = TagBits.of(tags);
	}

	@Inject(method = "is(Lnet/minecraft/tags/TagKey;)Z", at = @At("HEAD"), cancellable = true)
	private void damascium$testTagBit(TagKey<T> tag, CallbackInfoReturnable<Boolean> cir) {
		var bits = damascium$tagBits;
		int number = TagBits.number(tag);
		if (bits != null && number != 0) {
			cir.setReturnValue(TagBits.contains(bits, number));
		}
	}
}
