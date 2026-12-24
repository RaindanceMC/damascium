package de.raindancer118.damascium.mixin.batch;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import de.raindancer118.damascium.batch.BackToFront;
import de.raindancer118.damascium.batch.Batches;
import de.raindancer118.damascium.batch.Batching;
import de.raindancer118.damascium.batch.PartSink;
import java.util.SequencedMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets Minecraft's source of buffers collect draws with {@link Batches}, and take body parts the rest of the time. */
@Mixin(MultiBufferSource.BufferSource.class)
abstract class BufferSourceMixin implements Batching {
	@Shadow
	@Final
	protected SequencedMap<RenderType, ByteBufferBuilder> fixedBuffers;
	@Unique
	private Batches damascium$batches;
	@Unique
	private boolean damascium$collects;
	/** Whether the current entity or block entity already has something in a buffer that is drawn after the batches. */
	@Unique
	private boolean damascium$isLate;

	@Shadow
	public abstract void endLastBatch();

	@Shadow
	public abstract VertexConsumer getBuffer(RenderType type);

	@Override
	public void damascium$begin() {
		endLastBatch();
		if (damascium$batches == null) {
			damascium$batches = new Batches();
		}
		damascium$collects = Batches.isOn;
	}

	@Override
	public void damascium$next() {
		damascium$isLate = false;
		if (damascium$collects) {
			damascium$batches.next();
		}
	}

	@Override
	public boolean damascium$collects() {
		return damascium$collects;
	}

	@Override
	public PartSink damascium$sink(RenderType type, boolean solid) {
		boolean isFixed = fixedBuffers.containsKey(type);
		// Patterns are better off in a batch than in Minecraft's buffer for them, which sorts and takes no parts. But they must not come
		// before their cloth, so they stay with it if it is late.
		var sink = isFixed && (!solid || damascium$isLate) ? null : damascium$batches.sink(type, solid);
		if (sink == null && isFixed) {
			damascium$isLate = true;
			return (PartSink) getBuffer(type);
		}
		return sink;
	}

	@Override
	public void damascium$end() {
		if (damascium$collects) {
			damascium$collects = false;
			damascium$batches.draw();
		}
	}

	@Inject(method = "getBuffer", at = @At("HEAD"), cancellable = true)
	private void damascium$collect(RenderType type, CallbackInfoReturnable<VertexConsumer> result) {
		// The types with a buffer of their own are collected by Minecraft already
		if (damascium$collects && !fixedBuffers.containsKey(type)) {
			result.setReturnValue(damascium$batches.getBuffer(type));
		}
	}

	/** Other kinds of sources may end their buffers in a way that knows nothing about body parts. */
	@Inject(method = "getBuffer", at = @At("TAIL"))
	private void damascium$acceptParts(RenderType type, CallbackInfoReturnable<VertexConsumer> result) {
		if (Batches.isOn && !Batches.isPlain && (Object) getClass() == MultiBufferSource.BufferSource.class) {
			((PartSink) result.getReturnValue()).damascium$enableParts(type, true, false);
		}
	}

	@Inject(method = "endBatch(Lnet/minecraft/client/renderer/RenderType;Lcom/mojang/blaze3d/vertex/BufferBuilder;)V", at = @At("HEAD"))
	private void damascium$drawParts(RenderType type, BufferBuilder builder, CallbackInfo ci) {
		((PartSink) builder).damascium$drawParts();
	}

	@WrapOperation(
			method = "endBatch(Lnet/minecraft/client/renderer/RenderType;Lcom/mojang/blaze3d/vertex/BufferBuilder;)V",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/blaze3d/vertex/MeshData;sortQuads(Lcom/mojang/blaze3d/vertex/ByteBufferBuilder;Lcom/mojang/blaze3d/vertex/VertexSorting;)Lcom/mojang/blaze3d/vertex/MeshData$SortState;"))
	private MeshData.SortState damascium$sort(MeshData mesh, ByteBufferBuilder indices, VertexSorting sorting,
			Operation<MeshData.SortState> original) {
		return BackToFront.sort(mesh, indices, sorting) ? null : original.call(mesh, indices, sorting);
	}

	/** Whoever wants something drawn now also wants everything before it. */
	@Inject(method = {"endLastBatch", "endBatch(Lnet/minecraft/client/renderer/RenderType;)V"}, at = @At("HEAD"))
	private void damascium$flush(CallbackInfo ci) {
		if (damascium$collects && !damascium$batches.isEmpty()) {
			damascium$batches.draw();
		}
	}
}
