package de.raindancer118.damascium.engine;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.horizon.GameAround;
import de.raindancer118.damascium.shading.ClassicDepth;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.GameDraw;
import de.raindancer118.damascium.shading.TerrainPasses;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/** The terrain of one picture that a shader pack draws, and what its light sees of it. */
public final class PackTerrain {
	/** How far away the light is taken to be, in blocks. */
	private static final float FAR_AWAY = 1E6F;
	/** With nothing left out because of where it looks. */
	private record AllSides(SectionsInView.Movement movement) implements SectionsInView.Movement {
		@Override
		public float reach(int layer) {
			return movement.reach(layer);
		}

		@Override
		public float tilt(int layer) {
			return FAR_AWAY;
		}

		@Override
		public float turnsWithin() {
			return Float.MAX_VALUE;
		}
	}

	/** What throws shadows, kept until the camera or the terrain moves. */
	private static final class Casters {
		private final ComputeRenderer renderer;
		private final ShadowCasters opaque = new ShadowCasters();
		private final ShadowCasters translucent = new ShadowCasters();
		private final SectionsInView opaqueInView;
		private final SectionsInView translucentInView;
		private final FrameMemory frames = new FrameMemory("Damascium shadow draws", Game.USAGE_DRAWS);
		private int[] ids = {};

		Casters(ComputeRenderer renderer) {
			this.renderer = renderer;
			opaqueInView = new SectionsInView(renderer.drawTable);
			translucentInView = new SectionsInView(renderer.drawTable);
		}

		/** @return by layer, null where there is nothing */
		GpuBufferSlice[] draws(Vector4f[] volume, SectionsInView.Movement movement, Vec3 camera, Vector3f towardsLight) {
			var eye = new Vector3f(towardsLight).mul(FAR_AWAY);
			opaqueInView.allow(movement);
			translucentInView.allow(movement);
			opaqueInView.find(ids(opaque), opaque.entries.length, volume, camera, eye, null, 0);
			translucentInView.find(ids(translucent), translucent.entries.length, volume, camera, eye, null, 0);
			int most = translucentInView.mostDraws(Layer.TRANSLUCENT);
			for (int layer = 0; layer < Layer.OPAQUE; layer++) {
				most += opaqueInView.mostDraws(layer);
			}
			var draws = new GpuBufferSlice[Layer.TRANSLUCENT + 1];
			var buffer = frames.next(Math.max(1, most) * SectionsInView.COMMAND_BYTES);
			try (var mapped = Game.map(buffer)) {
				long start = MemoryUtil.memAddress(mapped.data());
				int at = 0;
				for (int layer = 0; layer < draws.length; layer++) {
					var inView = layer < Layer.OPAQUE ? opaqueInView : translucentInView;
					int length = inView.write(layer, start + at) * SectionsInView.COMMAND_BYTES;
					draws[layer] = length == 0 ? null : buffer.slice(at, length);
					at += length;
				}
			}
			return draws;
		}

		private int[] ids(ShadowCasters casters) {
			if (ids.length < casters.entries.length) {
				ids = new int[casters.entries.length + casters.entries.length / 2];
			}
			for (int i = 0; i < casters.entries.length; i++) {
				ids[i] = ShadowCasters.id(casters.entries[i]);
			}
			return ids;
		}
	}

	private static Casters casters;
	/** Of the picture that is being drawn, null without a pack. */
	private static PackTerrain current;

	private final TerrainPasses passes;
	private final ComputeRenderer renderer;
	private final Matrix4f view;
	private final Matrix4f projection;
	private final ViewFrustum frustum;
	private final Terrain terrain;
	private final PackPainter.Opaque opaque;
	/** Whether there is anything for {@link #drawBeyond}. */
	private final boolean isGoingOn;
	/** By layer the draws for the light, null until it is asked for the first one. */
	private GpuBufferSlice[] lit;

	private PackTerrain(TerrainPasses passes, Engine engine, Matrix4f view, Matrix4f projection, ViewFrustum frustum, Terrain terrain,
			GpuTextureView depth, boolean isGoingOn) {
		this.passes = passes;
		renderer = engine.terrain;
		this.view = view;
		this.projection = projection;
		this.frustum = frustum;
		this.terrain = terrain;
		opaque = new PackPainter.Opaque(passes, renderer, terrain, view, projection, depth);
		this.isGoingOn = isGoingOn;
	}

	/** Before any pack is read, so that it knows what its shaders for terrain get. On the render thread. */
	public static void introduce() {
		PackPainter.introduce();
		// Remembers it for those who read the pack
		FarPack.isPossible();
	}

	/**
	 * Once the pack knows how this picture looks, and before anything of it is drawn.
	 *
	 * @param projection the way Minecraft counts depth
	 * @param classic the same the way packs do
	 */
	public static void begin(Matrix4f view, Matrix4f projection, Matrix4f classic, Vec3 camera) {
		current = null;
		var engine = Engine.current();
		var passes = TerrainPasses.current();
		if (engine == null || passes == null || !engine.isForPack()) {
			if (passes != null) {
				passes.setEarly(null);
			}
			return;
		}
		var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		var moved = new Matrix4f(classic);
		Vector2f shift = passes.shift();
		if (shift != null) {
			moved.translateLocal(shift.x, shift.y, 0);
		}
		if (passes.drawsHorizon()) {
			FarTerrain.get().edge.beginPicture(shift != null);
		}
		engine.project(moved);
		var atlas = Version.blocks(Minecraft.getInstance().getTextureManager());
		var terrain = engine.prepare(new Matrix4f(view), camera, atlas.getWidth(0), atlas.getHeight(0), target.width, target.height);
		// The picture is no longer shifted when it comes to that
		var far = GameAround.beyond(engine, view, new Matrix4f(projection), camera);
		terrain.goOnWith(far);
		current = new PackTerrain(passes, engine, new Matrix4f(view), new Matrix4f(classic), engine.terrain.frustum, terrain,
				target.getDepthTextureView(), far != null);
		passes.setEarly((sameView, sameProjection, sameCamera) -> current.opaque.drawDepth());
	}

	public static void end() {
		current = null;
	}

	/** Everything of a picture was drawn. */
	public static void endFrame() {
		if (casters != null) {
			casters.frames.endFrame();
		}
	}

	/** The world is gone, and its terrain with it. */
	public static void forget() {
		if (casters != null) {
			casters.frames.close();
			casters = null;
		}
	}

	/** @return null without a pack */
	public static PackTerrain current() {
		return current;
	}

	/** Like {@link Terrain#draw}. Minecraft asks for it and not the {@link Frame}, but if it breaks, that has to know. */
	public void draw(ChunkSectionLayerGroup group) {
		try {
			drawLayers(group);
		} catch (RuntimeException broken) {
			Frame.fail(broken);
		} finally {
			GameDraw.forget();
		}
	}

	private void drawLayers(ChunkSectionLayerGroup group) {
		ClassicDepth.on();
		if (group == ChunkSectionLayerGroup.OPAQUE) {
			opaque.draw();
			return;
		}
		boolean isShared = passes.drawsHorizon();
		if (isShared) {
			FarTerrain.get().edge.raise(renderer.drawTable, renderer.translucent, passes.depthTexture(), passes.width(), passes.height(),
					view, projection, frustum.camera);
		}
		terrain.settle();
		for (ChunkSectionLayer layer : group.layers()) {
			terrain.drawWith(passes, PackPainter.Part.ALL, Layer.of(layer), view, projection);
		}
		if (isShared) {
			FarTerrain.get().edge.lower(passes.depthBehind());
		}
	}

	/** Behind everything that the pack has drawn, if it leaves out what is far away. */
	public void drawBeyond() {
		if (!isGoingOn) {
			return;
		}
		// Far terrain begins below the last chunks, see Horizon.findNear
		DepthSeam.get().hideBehind(passes.depthTexture(), passes.width(), passes.height());
		var target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		var atlas = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
		terrain.paintBeyond(atlas.textureView(), atlas.sampler(), Minecraft.getInstance().gameRenderer.lightmap(),
				target.getColorTextureView(), target.getDepthTextureView());
	}

	/**
	 * What the light sees.
	 *
	 * @param isTranslucent whether to draw what lets some of it through, otherwise the rest
	 */
	public void drawShadow(boolean isTranslucent, Matrix4f lightView, Matrix4f lightProjection) {
		if (lit == null) {
			choose();
		}
		for (int layer = isTranslucent ? Layer.TRANSLUCENT : 0; layer <= (isTranslucent ? Layer.TRANSLUCENT : Layer.OPAQUE - 1); layer++) {
			if (lit[layer] != null) {
				PackPainter.draw(passes, PackPainter.Part.ALL, layer, lightView, lightProjection, frustum, renderer, PackPainter.RUNS,
						lit[layer], null,
						terrain.indices());
			}
		}
	}

	/** Finds the sections whose shadow can fall into the picture. See docs/PROOF.md, lemmas 6, 38 and 40. */
	private void choose() {
		var camera = frustum.camera;
		var reach = renderer.reach;
		var light = PackSource.look().light();
		var lit = reach != null && reach.light() != null && reach.light().holdsFor(light) ? reach.lit() : null;
		// Whatever the search counts on stays on the map until the next one, even if the camera is already next door
		int far = light == null ? Integer.MAX_VALUE
				: ShadowLight.sections(light.reach() + (reach != null && reach.isIn(camera.x, camera.y, camera.z) ? 0 : 16));
		if (casters == null || casters.renderer != renderer) {
			forget();
			casters = new Casters(renderer);
		}
		casters.opaque.update(renderer.opaque, renderer.ids::get, camera, far, lit);
		casters.translucent.update(renderer.translucent, renderer.ids::get, camera, far, lit);
		// Packs that want what is close for something else want all of it
		boolean isWhole = passes.everyShadow() || passes.closeReach() > 0;
		var volume = isWhole ? new Vector4f[0] : ShadowVolume.planes(new Matrix4f(projection).mul(view), passes.lightDirection());
		var movement = PackPainter.movement(passes);
		this.lit = casters.draws(volume, isWhole ? new AllSides(movement) : movement, camera, passes.lightDirection());
		if (this.lit[Layer.TRANSLUCENT] == null) {
			passes.noBlendedShadow();
		}
	}
}
