package de.raindancer118.damascium.mixin.memory;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.memory.Baking;
import de.raindancer118.damascium.memory.QuadPool;
import net.minecraft.client.resources.model.ModelBakery;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ModelBakery.class)
abstract class ModelBakeryMixin {
	@WrapMethod(method = "bakeModels")
	private void damascium$sharing(ModelBakery.TextureGetter textures, Operation<Void> original) {
		Baking.with(new QuadPool(), () -> original.call(textures));
	}
}
