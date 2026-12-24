package de.raindancer118.damascium.mixin.batch;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import de.raindancer118.damascium.batch.CubeHolder;
import de.raindancer118.damascium.batch.PartBuffer;
import de.raindancer118.damascium.batch.PartSink;
import de.raindancer118.damascium.batch.PartBatch;
import de.raindancer118.damascium.batch.Recording;
import de.raindancer118.damascium.shading.VertexMarks;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BufferBuilder.class)
abstract class BufferBuilderMixin implements PartSink {
	@Shadow
	@Final
	private ByteBufferBuilder buffer;
	@Shadow
	@Final
	private int vertexSize;
	@Shadow
	private int vertices;
	@Shadow
	private long vertexPointer;
	/** Only for buffers that end in a way that draws the parts too. */
	@Unique
	private PartBuffer damascium$parts;

	@Override
	public void damascium$accept(RenderType type, boolean strict, boolean solid) {
		damascium$parts = new PartBuffer(type, strict, solid);
	}

	@Override
	public void damascium$enter(int thing) {
		if (damascium$parts != null) {
			damascium$parts.enter(thing, vertices);
		}
	}

	@Override
	public boolean damascium$add(PoseStack.Pose pose, CubeHolder part, int light, int overlay, int color, TextureAtlasSprite sprite) {
		return damascium$parts != null && damascium$parts.add(vertices, pose, part, light, overlay, color, sprite);
	}

	@Shadow
	private void endLastVertex() {
	}

	@Override
	public boolean damascium$takesParts() {
		return damascium$parts != null && damascium$parts.takes(vertices);
	}

	@Override
	public void damascium$append(Recording.Strip strip, float x, float y, float z) {
		if (strip.parts().length > 0) {
			damascium$parts.parts().add(strip.parts(), strip.faces(), x, y, z);
		}
		if (strip.vertexCount() > 0) {
			endLastVertex();
			if (this instanceof VertexMarks.Target marking) {
				marking.damascium$mark();
			}
			long to = buffer.reserve(4 * strip.vertices().length);
			MemoryUtil.memIntBuffer(to, strip.vertices().length).put(strip.vertices());
			for (int i = 0; i < strip.vertexCount(); i++, to += vertexSize) {
				MemoryUtil.memPutFloat(to, MemoryUtil.memGetFloat(to) + x);
				MemoryUtil.memPutFloat(to + 4, MemoryUtil.memGetFloat(to + 4) + y);
				MemoryUtil.memPutFloat(to + 8, MemoryUtil.memGetFloat(to + 8) + z);
			}
			vertices += strip.vertexCount();
			vertexPointer = to - vertexSize;
		}
	}

	@Override
	public PartBatch damascium$giveParts() {
		return damascium$parts == null ? null : damascium$parts.give();
	}

	@Override
	public void damascium$drawParts() {
		if (damascium$parts != null) {
			damascium$parts.draw();
		}
	}
}
