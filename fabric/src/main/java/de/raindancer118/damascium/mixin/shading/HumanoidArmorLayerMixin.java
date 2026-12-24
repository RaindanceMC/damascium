package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.armortrim.ArmorTrim;
import org.spongepowered.asm.mixin.Mixin;

/** Armor counts as the item that it is. */
@Mixin(HumanoidArmorLayer.class)
abstract class HumanoidArmorLayerMixin {
	@WrapMethod(method = "renderArmorPiece")
	private void damascium$piece(PoseStack pose, MultiBufferSource buffers, LivingEntity entity, EquipmentSlot slot, int light,
			HumanoidModel<?> model, Operation<Void> original) {
		Frame.armor(entity.getItemBySlot(slot));
		original.call(pose, buffers, entity, slot, light, model);
		Frame.noItem();
	}

	@WrapMethod(method = "renderTrim")
	private void damascium$trim(Holder<ArmorMaterial> material, PoseStack pose, MultiBufferSource buffers, int light, ArmorTrim trim,
			HumanoidModel<?> model, boolean inner, Operation<Void> original) {
		int before = Frame.trim(trim);
		original.call(material, pose, buffers, light, trim, model, inner);
		Frame.noTrim(before);
	}
}
