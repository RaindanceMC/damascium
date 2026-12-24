package de.raindancer118.damascium.mixin.shading;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.raindancer118.damascium.shading.CubeWriter;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.Marked;
import de.raindancer118.damascium.shading.VertexMarks;
import de.raindancer118.damascium.shading.EntityReplay;
import java.util.List;
import net.minecraft.client.model.geom.ModelPart;
import org.lwjgl.system.MemoryUtil;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Notes which vertices belong to which entity. Costs one comparison per vertex, or per cube. */
@Mixin(BufferBuilder.class)
abstract class BufferBuilderMixin implements CubeWriter.Target, VertexMarks.Target, EntityReplay.Source {
	@Shadow
	@Final
	private static boolean IS_LITTLE_ENDIAN;
	@Shadow
	@Final
	private ByteBufferBuilder buffer;
	@Shadow
	@Final
	private boolean fullFormat;
	@Shadow
	@Final
	private int vertexSize;
	@Shadow
	@Final
	private VertexFormat.Mode mode;
	@Shadow
	private int vertices;
	@Shadow
	private long vertexPointer;
	@Shadow
	private int elementsToFill;
	@Shadow
	private boolean building;
	/** The value of {@link VertexMarks#stamp} that the runs were last compared with. */
	@Unique
	private int damascium$stamp = -1;
	/** What the vertices belong to, null for nothing yet. */
	@Unique
	private List<VertexMarks.Run> damascium$runs;
	/** What {@link EntityReplay} has last noted here. */
	@Unique
	private int damascium$touched = -1;

	@Shadow
	private void ensureBuilding() {}

	@Shadow
	private void endLastVertex() {}

	@Override
	public boolean damascium$write(ModelPart.Polygon[] polygons, PoseStack.Pose pose, int light, int overlay, int color) {
		if (!fullFormat || !IS_LITTLE_ENDIAN || mode != VertexFormat.Mode.QUADS) {
			return false;
		}
		int count = CubeWriter.count(polygons);
		if (count > 0) {
			ensureBuilding();
			endLastVertex();
			damascium$mark(vertices);
			long to = buffer.reserve(count * vertexSize);
			CubeWriter.write(to, polygons, pose, light, overlay, color);
			vertices += count;
			vertexPointer = to + (long) (count - 1) * vertexSize;
		}
		return true;
	}

	@Override
	public void damascium$mark() {
		damascium$mark(vertices);
	}

	/** Lines double their last vertex when the next one comes, too late for a copy. */
	@Override
	public int damascium$count() {
		return building && elementsToFill == 0 && mode != VertexFormat.Mode.LINES && mode != VertexFormat.Mode.LINE_STRIP ? vertices : -1;
	}

	@Override
	public int damascium$vertexSize() {
		return vertexSize;
	}

	@Override
	public void damascium$copy(int first, int count, long to) {
		MemoryUtil.memCopy(vertexPointer - (long) (vertices - 1 - first) * vertexSize, to, (long) count * vertexSize);
	}

	@Override
	public List<VertexMarks.Run> damascium$runs(int first, int count) {
		return VertexMarks.cut(damascium$runs, first, first + count);
	}

	@Override
	public void damascium$add(long from, int count, List<VertexMarks.Run> runs) {
		ensureBuilding();
		endLastVertex();
		damascium$runs = VertexMarks.add(damascium$runs, vertices, runs);
		// Whatever comes next has to say again what it is
		damascium$stamp = -1;
		long to = buffer.reserve(count * vertexSize);
		MemoryUtil.memCopy(from, to, (long) count * vertexSize);
		vertices += count;
		vertexPointer = to + (long) (count - 1) * vertexSize;
	}

	@Override
	public int damascium$touch(int number) {
		int before = damascium$touched;
		damascium$touched = number;
		return before;
	}

	@ModifyExpressionValue(
			method = "beginVertex",
			at = @At(value = "FIELD", target = "Lcom/mojang/blaze3d/vertex/BufferBuilder;vertices:I", opcode = Opcodes.GETFIELD))
	private int damascium$mark(int vertex) {
		if (damascium$stamp != VertexMarks.stamp) {
			damascium$stamp = VertexMarks.stamp;
			if (Frame.isDrawing()) {
				damascium$runs = VertexMarks.add(damascium$runs, vertex);
			}
		}
		return vertex;
	}

	@ModifyReturnValue(method = "storeMesh", at = @At("RETURN"))
	private MeshData damascium$handOn(MeshData mesh) {
		if (mesh != null && damascium$runs != null) {
			((Marked) (Object) mesh).damascium$runs(damascium$runs);
		}
		return mesh;
	}
}
