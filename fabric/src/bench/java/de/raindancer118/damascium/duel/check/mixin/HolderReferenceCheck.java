package de.raindancer118.damascium.duel.check.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.duel.check.Compare;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Whether something has a tag. */
@Mixin(value = Holder.Reference.class, priority = 2000)
abstract class HolderReferenceCheck<T> {
	@Shadow
	private Set<TagKey<T>> tags;

	/** Around the whole method. An injection at its returns would not see those of the shortcut. */
	@WrapMethod(method = "is(Lnet/minecraft/tags/TagKey;)Z")
	private boolean duel$tagged(TagKey<T> tag, Operation<Boolean> is) {
		boolean found = is.call(tag);
		Compare.tag(tags, tag, found);
		return found;
	}
}
