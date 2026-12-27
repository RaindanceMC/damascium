package de.raindancer118.damascium.mixin.batch;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexSorting;
import de.raindancer118.damascium.batch.BackToFront;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sorts the quads of everything translucent but the terrain with {@link BackToFront}. */
@Mixin(MeshData.SortState.class)
abstract class SortStateMixin {
	/** The workers that build sections sort by other distances, but only this thread may use our memory. */
	@Inject(method = "buildSortedIndexBuffer", at = @At("HEAD"), cancellable = true)
	private void damascium$sort(ByteBufferBuilder target, VertexSorting sorting, CallbackInfoReturnable<ByteBufferBuilder.Result> result) {
		if (BackToFront.knows(sorting) && RenderSystem.isOnRenderThread()) {
			var state = (MeshData.SortState) (Object) this;
			BackToFront.write(state, target.reserve(BackToFront.bytes(state)), sorting);
			result.setReturnValue(target.build());
		}
	}
}
