package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.vertex.MeshData;
import de.raindancer118.damascium.shading.Marked;
import de.raindancer118.damascium.shading.VertexMarks;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Lets a finished mesh remember what its vertices belong to. */
@Mixin(MeshData.class)
abstract class MeshDataMixin implements Marked {
	@Unique
	private List<VertexMarks.Run> damascium$runs;

	@Override
	public List<VertexMarks.Run> damascium$runs() {
		return damascium$runs;
	}

	@Override
	public void damascium$runs(List<VertexMarks.Run> runs) {
		damascium$runs = runs;
	}
}
