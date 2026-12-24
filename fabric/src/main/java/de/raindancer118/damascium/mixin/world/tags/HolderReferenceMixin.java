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

@Mixin(Holder.Reference.class)
abstract class HolderReferenceMixin<T> {
	@Unique
	private long[] damascium$marks;

	@Inject(method = "bindTags", at = @At("RETURN"))
	private void damascium$mark(Collection<TagKey<T>> tags, CallbackInfo ci) {
		damascium$marks = TagBits.of(tags);
	}

	@Inject(method = "is(Lnet/minecraft/tags/TagKey;)Z", at = @At("HEAD"), cancellable = true)
	private void damascium$isMarked(TagKey<T> tag, CallbackInfoReturnable<Boolean> cir) {
		var marks = damascium$marks;
		int number = TagBits.number(tag);
		if (marks != null && number != 0) {
			cir.setReturnValue(TagBits.contain(marks, number));
		}
	}
}
