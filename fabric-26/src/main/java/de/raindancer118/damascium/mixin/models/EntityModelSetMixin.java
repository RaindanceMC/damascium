package de.raindancer118.damascium.mixin.models;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import de.raindancer118.damascium.models.PackModels;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Puts the models of the packs into Minecraft's before anybody gets those. */
@Mixin(EntityModelSet.class)
abstract class EntityModelSetMixin {
	@ModifyReturnValue(method = "bakeLayer", at = @At("RETURN"))
	private ModelPart damascium$bake(ModelPart root, ModelLayerLocation layer) {
		return PackModels.active ? PackModels.bake(layer, root) : root;
	}
}
