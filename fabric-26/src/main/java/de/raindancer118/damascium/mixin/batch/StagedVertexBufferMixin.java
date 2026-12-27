package de.raindancer118.damascium.mixin.batch;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexSorting;
import de.raindancer118.damascium.batch.BackToFront;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.StagedVertexBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Sorts the quads of everything translucent but the terrain with {@link BackToFront}. */
@Mixin(StagedVertexBuffer.class)
abstract class StagedVertexBufferMixin {
	@WrapOperation(
			method = "uploadDrawsToBuffers",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/vertex/MeshData$SortState;writeSortedIndexBuffer(Ljava/nio/ByteBuffer;Lcom/mojang/blaze3d/vertex/VertexSorting;)V"))
	private void damascium$sort(MeshData.SortState state, ByteBuffer to, VertexSorting sorting, Operation<Void> minecrafts) {
		if (!BackToFront.sort(state, to, sorting)) {
			minecrafts.call(state, to, sorting);
		}
	}
}
