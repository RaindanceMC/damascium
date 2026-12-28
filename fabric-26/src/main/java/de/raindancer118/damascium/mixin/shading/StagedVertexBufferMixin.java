package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.GameDraw;
import de.raindancer118.damascium.shading.Marked;
import de.raindancer118.damascium.shading.Submitted;
import de.raindancer118.damascium.shading.VertexMarks;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.StagedVertexBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps track of what belongs to whom while Minecraft puts all its vertices into one buffer. After the mixin that sorts them. */
@Mixin(value = StagedVertexBuffer.class, priority = 1100)
abstract class StagedVertexBufferMixin {
	private static final int CORNERS = 4;

	/** Shaders find the other corners of a quad by the number of the vertex, so no quad may begin in between. */
	@ModifyArg(
			method = "upload",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;roundToward(II)I", ordinal = 0),
			index = 1)
	private int damascium$wholeQuads(int bytesPerVertex) {
		return Frame.isDrawing() ? bytesPerVertex * CORNERS : bytesPerVertex;
	}

	@WrapOperation(
			method = "uploadDrawsToBuffers",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/vertex/MeshData$SortState;writeSortedIndexBuffer(Ljava/nio/ByteBuffer;Lcom/mojang/blaze3d/vertex/VertexSorting;)V"))
	private void damascium$follow(MeshData.SortState state, ByteBuffer to, VertexSorting sorting, Operation<Void> original,
			@Local StagedVertexBuffer.Draw draw) {
		if (!Frame.isDrawing()) {
			original.call(state, to, sorting);
			return;
		}
		var marked = (Marked) draw;
		marked.damascium$runs(Submitted.sort(marked.damascium$runs(), draw.indexCount, state.indexType(), to,
				sorted -> original.call(state, sorted, sorting)));
	}

	/** Other mods write whole items into it at once, past everything that looks at single vertices. */
	@ModifyReturnValue(method = "getVertexBuilder", at = @At("RETURN"))
	private VertexConsumer damascium$mark(VertexConsumer builder) {
		if (Frame.isDrawing() && builder instanceof VertexMarks.Target target) {
			target.damascium$mark();
		}
		return builder;
	}

	@Inject(method = "getExecuteInfo", at = @At("HEAD"))
	private void damascium$next(StagedVertexBuffer.Draw draw, CallbackInfoReturnable<?> ci) {
		GameDraw.next(draw);
	}
}
