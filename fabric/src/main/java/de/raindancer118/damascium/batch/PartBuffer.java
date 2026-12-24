package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * The body parts that go with a buffer of vertices. All of them are drawn before the vertices, so a part is refused as soon as
 * something it has to follow was written there: vertices of the same thing, or any if the order matters among all.
 */
public final class PartBuffer {
	private final RenderType type;
	private final boolean strict;
	private final boolean solid;
	private Boolean fits;
	private PartBatch parts;
	private int thing;
	private int verticesBefore;

	public PartBuffer(RenderType type, boolean strict, boolean solid) {
		this.type = type;
		this.strict = strict;
		this.solid = solid;
	}

	public void enter(int thing, int vertices) {
		if (thing != this.thing) {
			this.thing = thing;
			verticesBefore = strict ? 0 : vertices;
		}
	}

	public boolean takes(int vertices) {
		if (vertices != verticesBefore) {
			return false;
		}
		if (fits == null) {
			// The quads of sorted types need an order from everywhere
			fits = (solid || !type.sortOnUpload()) && PartShaders.fit(type);
		}
		return fits;
	}

	public boolean add(int vertices, PoseStack.Pose pose, CubeHolder part, int light, int overlay, int color, TextureAtlasSprite sprite) {
		if (!takes(vertices)) {
			return false;
		}
		var cubes = part.damascium$cubes();
		if (cubes.count == 0) {
			return false;
		}
		parts().add(pose, cubes, light, overlay, color, sprite);
		return true;
	}

	public PartBatch parts() {
		if (parts == null) {
			parts = PartBatch.take();
		}
		return parts;
	}

	public PartBatch give() {
		var given = parts;
		parts = null;
		return given;
	}

	public void draw() {
		if (parts != null) {
			var ready = parts;
			parts = null;
			ready.finish(type);
		}
	}
}
