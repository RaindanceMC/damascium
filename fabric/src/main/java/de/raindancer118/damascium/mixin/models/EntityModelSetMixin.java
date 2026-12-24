package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reads the models of the packs whenever Minecraft makes its own anew, and puts them into Minecraft's before anybody gets those. */
@Mixin(EntityModelSet.class)
abstract class EntityModelSetMixin {
	@Inject(method = "onResourceManagerReload", at = @At("TAIL"))
	private void damascium$load(ResourceManager resources, CallbackInfo ci) {
		PackModels.load(resources);
	}

	@ModifyReturnValue(method = "bakeLayer", at = @At("RETURN"))
	private ModelPart damascium$bake(ModelPart root, ModelLayerLocation layer) {
		return PackModels.active ? PackModels.bake(layer, root) : root;
	}
}
