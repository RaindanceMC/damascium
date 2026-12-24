package de.raindancer118.damascium.duel.mixin;

import com.mojang.blaze3d.vertex.VertexBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Which vertex array a buffer of Minecraft uses. */
@Mixin(VertexBuffer.class)
public interface VertexBufferAccessor {
	@Accessor("arrayObjectId")
	int duel$array();
}
