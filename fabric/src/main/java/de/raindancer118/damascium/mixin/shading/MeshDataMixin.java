package de.raindancer118.damascium.mixin.shading;

import com.mojang.blaze3d.vertex.MeshData;
import de.raindancer118.damascium.shading.Marked;
import de.raindancer118.damascium.shading.Marks;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(MeshData.class)
abstract class MeshDataMixin implements Marked {
	@Unique
	private List<Marks.Run> damascium$runs;

	@Override
	public List<Marks.Run> damascium$runs() {
		return damascium$runs;
	}

	@Override
	public void damascium$runs(List<Marks.Run> runs) {
		damascium$runs = runs;
	}
}
