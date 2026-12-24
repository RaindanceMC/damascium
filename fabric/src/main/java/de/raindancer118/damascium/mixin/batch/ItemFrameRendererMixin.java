package de.raindancer118.damascium.mixin.batch;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import de.raindancer118.damascium.batch.ItemFrames;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Repeats item frames and what is in them from tape, see {@link ItemFrames}. */
@Mixin(ItemFrameRenderer.class)
abstract class ItemFrameRendererMixin {
	@WrapOperation(
			method = "render(Lnet/minecraft/world/entity/decoration/ItemFrame;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;renderModel(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/resources/model/BakedModel;FFFII)V"))
	private void damascium$repeatFrame(ModelBlockRenderer renderer, PoseStack.Pose pose, VertexConsumer to, BlockState state,
			BakedModel model, float red, float green, float blue, int light, int overlay, Operation<Void> render,
			@Local(argsOnly = true) ItemFrame frame, @Local(argsOnly = true) MultiBufferSource buffers) {
		if (!ItemFrames.draw((ItemFrames.Holder) frame, 0, model, null, false, light, null, pose, buffers,
				(here, tape) -> render.call(renderer, here.last(), tape.getBuffer(Sheets.solidBlockSheet()), state, model, red, green, blue,
						light, overlay))) {
			render.call(renderer, pose, to, state, model, red, green, blue, light, overlay);
		}
	}

	@WrapOperation(
			method = "render(Lnet/minecraft/world/entity/decoration/ItemFrame;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderStatic(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;IILcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;I)V"))
	private void damascium$repeatItem(ItemRenderer renderer, ItemStack stack, ItemDisplayContext context, int light, int overlay,
			PoseStack pose, MultiBufferSource buffers, Level level, int seed, Operation<Void> render,
			@Local(argsOnly = true) ItemFrame frame) {
		boolean shines = stack.hasFoil();
		// Minecraft works out the shine of these two from the whole pose, so it changes with the place
		if (shines && (stack.is(ItemTags.COMPASSES) || stack.is(Items.CLOCK))
				|| !ItemFrames.draw((ItemFrames.Holder) frame, 1, renderer.getModel(stack, level, null, seed), stack.getItem(), shines,
						light, tint -> ((ItemRendererAccessor) renderer).damascium$colors().getColor(stack, tint), pose.last(), buffers,
						(here, tape) -> render.call(renderer, stack, context, light, overlay, here, tape, level, seed))) {
			render.call(renderer, stack, context, light, overlay, pose, buffers, level, seed);
		}
	}
}
