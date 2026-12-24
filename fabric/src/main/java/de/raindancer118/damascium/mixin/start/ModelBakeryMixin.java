package de.raindancer118.damascium.mixin.start;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.raindancer118.damascium.start.ModelOven;
import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Resolves each model only once and bakes on all cores, see {@link ModelOven}. Theorem 6 of docs/proof/start.md.
 *
 * <p>27,000 block states share a few thousand models, but Minecraft looks for the parts and parents of a model once per state. Both only
 * fill in what is still missing, so the second time for the same model nothing is left to do.
 */
@Mixin(ModelBakery.class)
abstract class ModelBakeryMixin {
	@Shadow
	@Final
	private Map<ResourceLocation, UnbakedModel> unbakedCache;
	@Shadow
	@Final
	private Map<ModelResourceLocation, BakedModel> bakedTopLevelModels;
	@Unique
	private Set<UnbakedModel> damascium$loaded = new ReferenceOpenHashSet<>();

	@WrapOperation(
			method = "registerModelAndLoadDependencies",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/resources/model/UnbakedModel;getDependencies()Ljava/util/Collection;"))
	private Collection<ResourceLocation> damascium$onlyOnce(UnbakedModel model, Operation<Collection<ResourceLocation>> original) {
		return damascium$loaded == null || damascium$loaded.add(model) ? original.call(model) : List.of();
	}

	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/util/Collection;forEach(Ljava/util/function/Consumer;)V"))
	private void damascium$parentsOnlyOnce(Collection<UnbakedModel> models, Consumer<UnbakedModel> resolve, Operation<Void> original) {
		damascium$loaded = null;
		// In the same order, because it decides where a circle of parents is cut
		original.call(new ReferenceLinkedOpenHashSet<>(models), resolve);
	}

	@WrapOperation(method = "bakeModels", at = @At(value = "INVOKE", target = "Ljava/util/Map;forEach(Ljava/util/function/BiConsumer;)V"))
	private void damascium$onAllCores(Map<ModelResourceLocation, UnbakedModel> models, BiConsumer<ModelResourceLocation, UnbakedModel> bake,
			Operation<Void> original, ModelBakery.TextureGetter textures) {
		var baked = ModelOven.isSafe() ? ModelOven.bake(models, unbakedCache, textures) : Map.<UnbakedModel, BakedModel>of();
		original.call(models, (BiConsumer<ModelResourceLocation, UnbakedModel>) (name, model) -> {
			var done = baked.get(model);
			if (done == null) {
				bake.accept(name, model);
			} else {
				bakedTopLevelModels.put(name, done);
			}
		});
	}
}
