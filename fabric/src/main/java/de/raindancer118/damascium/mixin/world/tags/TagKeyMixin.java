package de.raindancer118.damascium.mixin.world.tags;

import de.raindancer118.damascium.world.TagBits;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TagKey.class)
abstract class TagKeyMixin implements TagBits.Numbered {
	@Unique
	private int damascium$number;

	@Override
	public int damascium$number() {
		return damascium$number;
	}

	@Override
	public void damascium$number(int number) {
		damascium$number = number;
	}

	@Inject(method = "create", at = @At("RETURN"))
	private static <T> void damascium$count(ResourceKey<? extends Registry<T>> registry, ResourceLocation name,
			CallbackInfoReturnable<TagKey<T>> cir) {
		var tag = (TagBits.Numbered) (Object) cir.getReturnValue();
		if (tag.damascium$number() == 0) {
			TagBits.count(tag);
		}
	}
}
