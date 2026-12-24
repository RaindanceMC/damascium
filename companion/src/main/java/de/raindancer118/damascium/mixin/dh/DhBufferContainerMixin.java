package de.raindancer118.damascium.mixin.dh;

import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainVertexFormat;
import com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.LodBufferContainer;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import de.raindancer118.damascium.lod.LodBuffer;
import de.raindancer118.damascium.lod.LodFaces;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sorts the faces of a LOD by their direction while a worker still has them in memory. */
@Mixin(value = LodBufferContainer.class, remap = false)
abstract class DhBufferContainerMixin {
	@Inject(method = "tryMakeAndUploadBuffersAsync", at = @At("HEAD"))
	private static void damascium$scan(long pos, IClientLevelWrapper level, ArrayList<ByteBuffer> opaque, ArrayList<ByteBuffer> transparent,
			ArrayList<ByteBuffer> withoutSsao, EDhApiTerrainVertexFormat format,
			CallbackInfoReturnable<CompletableFuture<LodBufferContainer>> cir) {
		for (var buffers : List.of(opaque, transparent, withoutSsao)) {
			for (var buffer : buffers) {
				LodBuffer.SCANNED.put(buffer, LodFaces.scan(buffer, format.bytesPerVertex));
			}
		}
	}
}
