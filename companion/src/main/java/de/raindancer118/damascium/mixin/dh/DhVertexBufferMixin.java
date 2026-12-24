package de.raindancer118.damascium.mixin.dh;

import com.seibel.distanthorizons.common.render.openGl.glObject.buffer.GLVertexBuffer;
import de.raindancer118.damascium.lod.LodBuffer;
import de.raindancer118.damascium.lod.LodFaces;
import java.nio.ByteBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps with every buffer which of its faces look where. */
@Mixin(value = GLVertexBuffer.class, remap = false)
abstract class DhVertexBufferMixin implements LodBuffer {
	@Unique
	private LodFaces damascium$faces;

	@Inject(method = "uploadVertexBuffer", at = @At("HEAD"))
	private void damascium$takeFaces(ByteBuffer buffer, int vertexCount, CallbackInfo ci) {
		damascium$faces = SCANNED.remove(buffer);
	}

	@Override
	public LodFaces damascium$faces() {
		return damascium$faces;
	}
}
