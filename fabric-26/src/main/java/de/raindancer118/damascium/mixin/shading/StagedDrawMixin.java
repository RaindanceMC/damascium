package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import de.raindancer118.damascium.shading.Marked;
import de.raindancer118.damascium.shading.Submitted;
import de.raindancer118.damascium.shading.VertexMarks;
import java.util.List;
import net.minecraft.client.renderer.StagedVertexBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets a draw remember what the vertices of all its meshes belong to. */
@Mixin(StagedVertexBuffer.Draw.class)
abstract class StagedDrawMixin implements Marked {
	@Shadow
	@Final
	private PrimitiveTopology primitiveTopology;
	@Shadow
	@Final
	private VertexSorting quadSorting;
	@Shadow
	private int vertexCount;
	/** Counted in vertices until the indices are sorted. Null without a pack. */
	@Unique
	private List<VertexMarks.Run> damascium$runs;

	@Inject(method = "append", at = @At("HEAD"))
	private void damascium$join(MeshData mesh, CallbackInfo ci) {
		var more = ((Marked) (Object) mesh).damascium$runs();
		if (more != null) {
			damascium$runs = VertexMarks.add(damascium$runs, vertexCount, more);
		}
	}

	@Override
	public List<VertexMarks.Run> damascium$runs() {
		return damascium$runs == null ? List.of()
				: quadSorting != null ? damascium$runs : Submitted.byIndex(damascium$runs, primitiveTopology);
	}

	@Override
	public void damascium$runs(List<VertexMarks.Run> runs) {
		damascium$runs = runs;
	}
}
