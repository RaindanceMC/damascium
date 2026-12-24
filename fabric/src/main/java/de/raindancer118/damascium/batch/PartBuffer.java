package de.raindancer118.damascium.batch;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * The body parts that go with a buffer of vertices. All of them are drawn before the vertices. So a part is refused as soon as something
 * that it has to follow was written there: vertices of the same thing, or any vertices if the order matters among all. Lemma 5 of
 * docs/PROOF.md.
 */
public final class PartBuffer {
	private final RenderType type;
	private final boolean strict;
	private final boolean solid;
	/** Null before the first question, because the answer needs the shader. */
	private Boolean isTypeSupported;
	/** Null as long as there are none. */
	private PartBatch parts;
	private int thing;
	/** How many vertices there may be, so that nothing comes before a part that has to come after it. */
	private int allowedVertices;

	/**
	 * @param strict whether the order of everything matters, and not only within one thing
	 * @param solid whether the parts are known to be opaque, even if the type blends
	 */
	public PartBuffer(RenderType type, boolean strict, boolean solid) {
		this.type = type;
		this.strict = strict;
		this.solid = solid;
	}

	/**
	 * Has to be called before a thing draws, also if it is the same as before.
	 *
	 * @param vertices how many are in the buffer now
	 */
	public void beginThing(int thing, int vertices) {
		if (thing != this.thing) {
			this.thing = thing;
			allowedVertices = strict ? 0 : vertices;
		}
	}

	/** @param vertices how many are in the buffer now */
	public boolean canAdd(int vertices) {
		if (vertices != allowedVertices) {
			return false;
		}
		if (isTypeSupported == null) {
			// The quads of sorted types would have to be sorted together with all others
			isTypeSupported = (solid || !type.sortOnUpload()) && PartShaders.isSupported(type);
		}
		return isTypeSupported;
	}

	/** @return false if the vertices of the part have to be written one by one */
	public boolean add(int vertices, PoseStack.Pose pose, CubeHolder part, int light, int overlay, int color, TextureAtlasSprite sprite) {
		if (!canAdd(vertices)) {
			return false;
		}
		var cubes = part.damascium$cubes();
		if (cubes.quadCount == 0) {
			return false;
		}
		parts().add(pose, cubes, light, overlay, color, sprite);
		return true;
	}

	/** @return the parts so far, to add more */
	public PartBatch parts() {
		if (parts == null) {
			parts = PartBatch.acquire();
		}
		return parts;
	}

	/** @return the parts so far, which belong to the caller then. Null if there are none. */
	public PartBatch takeParts() {
		var taken = parts;
		parts = null;
		return taken;
	}

	public void draw() {
		var ready = takeParts();
		if (ready != null) {
			ready.drawAndRelease(type);
		}
	}
}
