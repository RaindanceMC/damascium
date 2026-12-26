package de.raindancer118.damascium.shading;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * What the terrain has to know to draw itself with the programs of a shader pack.
 *
 * <p>For each layer: {@link #begin}, set the uniforms of the own {@link Inputs}, bind own buffers, draw, {@link #end}. The shadow map comes
 * to the terrain as calls of LevelRenderer.renderSectionLayer with the matrices of the light, {@link #isShadow} tells them apart from the
 * picture itself.
 *
 * <p>A layer may begin and end several times in one picture, nothing is cleared by that. In between programs, the texture units from 14 on,
 * the image units and the storage bindings may be used for other things, begin binds everything again.
 */
public interface TerrainPasses {
	/**
	 * Tells the vertex shader of a pack where a corner comes from. The names are those of the translated shaders.
	 *
	 * <p>The text declares, as global variables without "in" and only if the pack may use them: vec3 iris_Position (relative to the
	 * camera), vec4 iris_Color, vec2 iris_UV0, ivec2 iris_UV2, vec3 iris_Normal, vec4 mc_Entity, vec4 mc_midTexCoord, vec4 at_tangent, vec4
	 * at_midBlock. It also has a function "void damascium_inputs()" that fills them, called before the main function of the pack, and a
	 * function "void damascium_outputs()" that is called after it and may look at gl_Position. Storage buffers have to use bindings from
	 * {@link #FIRST_STORAGE} on, textures none.
	 */
	interface Inputs {
		String text(int layer, boolean shadow);
	}

	/** Draws the depth of the opaque terrain before the sky. */
	interface Early {
		/** @return whether it did, depth and color at once may be faster */
		boolean draw(Matrix4f view, Matrix4f projection, Vec3 camera);
	}

	/** The bindings below belong to the packs. */
	int FIRST_STORAGE = 9;

	/** @return null while Minecraft's own look is wanted. Has to be asked for every frame. */
	static TerrainPasses current() {
		return Shading.terrain();
	}

	/** To be called once, before the first world is drawn. Without it the terrain counts as drawn by Minecraft. */
	static void provide(Inputs inputs) {
		Shading.provide(inputs);
	}

	/** From the next picture on the terrain is drawn by Minecraft again. */
	static void withdraw() {
		Shading.provide(null);
		Shading.reload();
	}

	/**
	 * Binds program, framebuffer, blending, textures and all uniforms of the pack.
	 *
	 * @param layer as in engine.Layer
	 * @return the number of the program, for the uniforms of the {@link Inputs}. 0 means that this layer is not drawn.
	 */
	int begin(int layer, Matrix4f view, Matrix4f projection);

	/** Puts back what {@link #begin} or {@link #beginDepth} has changed. */
	void end();

	/** Whether {@link #beginDepth} works for all opaque layers of the picture. */
	default boolean hasDepth() {
		return false;
	}

	/**
	 * Like {@link #begin} for the picture, with a program that throws away exactly the same pixels and puts the corners into exactly the
	 * same places, but leaves out the colors. The terrain can draw its depth with it first, then the real program runs only once per pixel.
	 */
	default int beginDepth(int layer, Matrix4f view, Matrix4f projection) {
		throw new UnsupportedOperationException();
	}

	/** Whether {@link Early} saves something, because the pack leaves out the sky where the terrain is. */
	default boolean wantsEarly() {
		return false;
	}

	/** @param terrain null if there is none any more */
	default void setEarly(Early terrain) {}

	/** Whether the pack draws what is beyond the render distance, too. */
	default boolean drawsHorizon() {
		return false;
	}

	/** Whether it does so without knowing, so that everything has to look as if the render distance were larger. */
	default boolean takesHorizonForNear() {
		return false;
	}

	/**
	 * Before each picture in which the terrain nearby could end between two distances, counted in blocks along the ground.
	 *
	 * @param sea how high the surface of all oceans is
	 * @return whether the pack is known to draw far terrain wherever that happens
	 */
	default boolean fillsRing(double begin, double end, double sea) {
		return true;
	}

	/** @return a texture with the depth of what is beyond the render distance, 0 where that is hidden. Or 0 if the pack has it elsewhere */
	default int depthBehind() {
		return 0;
	}

	/** Whether the pack may put triangles of the picture where no corner tells, so that nothing is known to be hidden. */
	default boolean reshapes() {
		return false;
	}

	/**
	 * @return how far the pack moves the whole picture this time, on a screen that is 2 units wide and high. It then moves the corners of
	 * solid terrain by nothing else. Null if it does not say
	 */
	default Vector2f shift() {
		return null;
	}

	/** The depth texture that is drawn into, from the first begin of the picture to its last end. */
	int depthTexture();

	/** The size of what is drawn into, as long as {@link #depthTexture}. */
	int width();

	int height();

	/** Whether the map of the light is being drawn right now. */
	boolean isShadow();

	/** How far from the camera something can throw a shadow, in blocks. Negative means without a limit, 0 that there are none. */
	float shadowReach();

	/**
	 * How many blocks something may be closer to the light than the camera and still be on its map for certain, if the pack does not
	 * squeeze that.
	 */
	float shadowDepth();

	/** Whether the pack wants everything around the camera in the map of the light, even what throws no shadow into the picture. */
	boolean everyShadow();

	/** Up to how many blocks away from the camera along each axis the pack wants just that, 0 for nowhere. */
	float closeReach();

	/** To be called with the first layer of the map of the light, if nothing translucent of the terrain is going to be on it. */
	default void noBlendedShadow() {}

	/** Where the light stands, from the camera, with the length 1. */
	Vector3f lightDirection();

	/** The number under which the pack knows a block, for mc_Entity.x. -1 for all others. */
	int id(BlockState state);

	/** The layer that the pack wants for a block, or what comes in. */
	int layer(BlockState state, int layer);

	/** Whether the sides of blocks stay as bright as the light is. The pack darkens them itself then. */
	boolean shadesItself();

	/** Whether the ambient occlusion belongs into the alpha of the color instead of darkening it. */
	boolean occlusionInAlpha();

	/** How strong the ambient occlusion is, 0 to 1. */
	float occlusion();

	/** Whether the meshes that were built for another pack, or for other options of the same one, are right for this one as well. */
	boolean needsMeshesOf(TerrainPasses other);
}
