package de.raindancer118.damascium.mixin.batch;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets {@link de.raindancer118.damascium.batch.BackToFront} put its indices into a mesh. */
@Mixin(MeshData.class)
public interface MeshDataAccessor {
	@Accessor("indexBuffer")
	void damascium$setIndices(ByteBufferBuilder.Result indices);
}
