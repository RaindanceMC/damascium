package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Armor counts as the item that it is. Wings with the picture of a cape on them have a number of their own. */
@Mixin(EquipmentLayerRenderer.class)
abstract class EquipmentLayerRendererMixin {
	private static final String RENDER = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)I";

	@Inject(method = RENDER, at = @At("HEAD"))
	private void damascium$begin(CallbackInfoReturnable<?> ci, @Local(argsOnly = true) EquipmentClientInfo.LayerType type,
			@Local(argsOnly = true) ItemStack item, @Local(argsOnly = true) Identifier skin) {
		if (type == EquipmentClientInfo.LayerType.WINGS) {
			Frame.wear(skin != null ? "minecraft:elytra_with_cape" : "minecraft:elytra");
		} else {
			Frame.armor(item);
		}
	}

	/** Trims come last. */
	@ModifyExpressionValue(
			method = RENDER,
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/item/ItemStack;get(Lnet/minecraft/core/component/DataComponentType;)Ljava/lang/Object;"))
	private Object damascium$trim(Object trim) {
		if (trim instanceof ArmorTrim armor) {
			Frame.trim(armor);
		}
		return trim;
	}

	@Inject(method = RENDER, at = @At("RETURN"))
	private void damascium$end(CallbackInfoReturnable<?> ci) {
		Frame.noItem();
	}
}
