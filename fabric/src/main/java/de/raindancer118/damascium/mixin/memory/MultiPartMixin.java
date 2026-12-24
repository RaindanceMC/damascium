package de.raindancer118.damascium.mixin.memory;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.multipart.MultiPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Bakes a model of several parts only once. All states of a block have the same one, and the baked model picks the parts by state itself.
 * Minecraft bakes it again for every state, for a wall 324 times.
 */
@Mixin(MultiPart.class)
abstract class MultiPartMixin {
	@Unique
	private BakedModel damascium$baked;
	@Unique
	private ModelState damascium$bakedFor;

	@WrapMethod(method = "bake")
	private BakedModel damascium$bakeOnce(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state,
			Operation<BakedModel> original) {
		if (damascium$baked == null || damascium$bakedFor != state) {
			damascium$baked = original.call(baker, sprites, state);
			damascium$bakedFor = state;
		}
		return damascium$baked;
	}
}
