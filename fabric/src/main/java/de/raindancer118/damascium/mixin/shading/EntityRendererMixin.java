package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.shading.Frame;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/** Tells the shader pack which letters are a name, many packs draw those brighter. */
@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
	@WrapMethod(method = "renderNameTag")
	private void damascium$nameTag(Entity entity, Component name, PoseStack pose, MultiBufferSource buffers, int light, float partialTick,
			Operation<Void> original) {
		int before = Frame.nameTag();
		original.call(entity, name, pose, buffers, light, partialTick);
		Frame.restore(before);
	}
}
