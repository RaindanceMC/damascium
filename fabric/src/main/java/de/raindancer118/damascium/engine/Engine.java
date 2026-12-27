package de.raindancer118.damascium.engine;

import static org.lwjgl.opengl.GL11C.GL_RENDERER;
import static org.lwjgl.opengl.GL11C.GL_VERSION;
import static org.lwjgl.opengl.GL11C.glGetString;

import de.raindancer118.damascium.Distance;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.preview.Preview;
import de.raindancer118.damascium.report.OwnReport;
import de.raindancer118.damascium.shading.Frame;
import de.raindancer118.damascium.shading.Shading;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.List;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Renders the terrain of one world instead of Minecraft: {@link Landscape} has the sections built, {@link TerrainRenderer} keeps them and
 * decides what to draw.
 */
public final class Engine extends Landscape {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** Null until the first world asks. Turns false for good if the terrain does not fit the graphics card at all. */
	private static Boolean supported;
	/** Null until the first menu. */
	private static ProgramPreparation preparation;
	/** The one for the world the player is in, null while Minecraft draws the terrain. */
	private static Engine current;
	/** Less than the player wants if the terrain of a world does not fit the graphics card. The server in this game asks as well. */
	private static volatile int farthest = Distance.MOST;
	private static int farthestInPreview = Distance.MOST;
	/** Counts how often an animation moved the holes of a texture, because other blocks may be visible through them since. */
	private static int textureVersion;

	private final LevelRenderer renderer;
	private final TerrainRenderer terrain;
	/** How the shader pack in use wants the terrain, null without one. */
	private TerrainPasses passes;
	private final Clouds clouds = new Clouds();
	private int seenTextureVersion;
	/** The graphics card has no room for more terrain, see {@link #giveUp}. */
	private boolean isFull;
	/** {@link #updateEarly} did the work for this picture already. */
	private boolean isUpdated;
	/** Where the terrain got ready for this picture from before the sky was drawn, or null. */
	private Viewpoint early;
	/** Another mod moves the picture after the sky was drawn, so nothing can be done early. */
	private boolean isMovedLate;

	private Engine(ClientLevel level, LevelRenderer renderer, int distance, TerrainPasses passes) {
		// Some packs want to have everything on the map of their light
		super(level, new Grid(distance, level.getMinSection(), level.getSectionsCount()), MeshStyle.of(passes),
				passes != null && passes.everyShadow());
		this.renderer = renderer;
		this.passes = passes;
		BlockTraits.forget(passes);
		terrain = GpuFeatures.OLD ? new LegacyRenderer(grid) : new ComputeRenderer(grid, passes);
		if (passes != null) {
			passes.setEarly(this::drawEarly);
		}
	}

	/** @return null if the graphics card lacks something or the player wants it that way, then Minecraft keeps rendering itself */
	public static Engine create(ClientLevel level, LevelRenderer renderer, int distance) {
		if (!isSupported() || !Settings.get().renderer) {
			return null;
		}
		// A shader pack replaces those of a resource pack, too
		var passes = passes();
		return passes == null && (ReplacedShaders.terrain() || Shading.isOn()) ? null : new Engine(level, renderer, distance, passes);
	}

	/**
	 * @return whether the shader pack of this world is still getting ready. It comes with an engine of its own before the first picture,
	 * and one without it would only have to be thrown away again
	 */
	public static boolean isTooEarly() {
		return isUsual() && !Preview.isDrawing() && Shading.isReplacing();
	}

	static boolean isSupported() {
		if (supported == null) {
			supported = !GpuFeatures.OLD || LegacyRenderer.supported();
			LOG.info("Damascium {}. {}, OpenGL {}: {}", OwnReport.version(), glGetString(GL_RENDERER), glGetString(GL_VERSION),
					!supported ? "Minecraft draws the terrain"
							: GpuFeatures.OLD ? "the processor picks the faces" : "it picks the faces itself");
		}
		return supported;
	}

	/**
	 * Does a small part of what the next world would have to wait for. Once before each picture without a world.
	 * @param hasPack whether a shader pack is chosen
	 */
	public static void prepare(boolean hasPack) {
		if (!Settings.get().renderer || ReplacedShaders.terrain() && !hasPack) {
			return;
		}
		int pages = CornerViews.pages(Minecraft.getInstance().options.getEffectiveRenderDistance());
		if (preparation == null || !preparation.isFor(hasPack, pages)) {
			preparation = new ProgramPreparation(hasPack, pages);
		}
		preparation.advance();
	}

	/** @return false if Minecraft draws the terrain itself, and nothing says that this is about to change */
	public static boolean isUsual() {
		return Settings.get().renderer && !Boolean.FALSE.equals(supported) && (!ReplacedShaders.terrain() || current != null);
	}

	/** @return up to how many chunks away the terrain can be drawn */
	public static int farthest() {
		return isUsual() ? Preview.isDrawing() ? farthestInPreview : farthest : Distance.MINECRAFTS_MOST;
	}

	/** @return the same for the world of the player, whatever is being drawn. For any thread */
	public static int farthestInWorld() {
		return isUsual() ? farthest : Distance.MINECRAFTS_MOST;
	}

	private static void farthest(int distance) {
		if (Preview.isDrawing()) {
			farthestInPreview = distance;
		} else {
			farthest = distance;
		}
	}

	/** @return whether there is no engine because of a resource pack, but a shader pack was turned on since */
	public static boolean isMissing() {
		return ReplacedShaders.terrain() && Settings.get().renderer && Boolean.TRUE.equals(supported) && passes() != null;
	}

	/** Tells shader packs how the terrain is drawn. Happens by itself with the first world, but they may want to know before. */
	public static void introduce() {
		if (Settings.get().renderer && ComputeRenderer.supportsPacks()) {
			PackPainter.introduce();
		}
	}

	private static TerrainPasses passes() {
		if (!ComputeRenderer.supportsPacks()) {
			return null;
		}
		PackPainter.introduce();
		return TerrainPasses.current();
	}

	/** @return whether a shader pack darkens the sides of blocks by itself */
	public static boolean shadesItself() {
		var passes = passes();
		return passes != null && passes.shadesItself();
	}

	/**
	 * Goes on with the shader pack of the next picture if that needs the same meshes, like after most changes of its options.
	 * @return false if there has to be a new engine
	 */
	public boolean keepsUp() {
		var now = passes();
		if (isFull) {
			return false;
		}
		if (now == passes) {
			return true;
		}
		if (now == null || passes == null || !now.needsMeshesOf(passes)) {
			return false;
		}
		passes.setEarly(null);
		passes = now;
		passes.setEarly(this::drawEarly);
		BlockTraits.follow(passes);
		terrain.follow(passes);
		return true;
	}

	/** @return the one of the world the player is in, or null if Minecraft draws it */
	public static Engine current() {
		return current;
	}

	public static void show(Engine engine) {
		current = engine;
	}

	/** Other blocks may be visible through a texture now. */
	public static void texturesChanged() {
		textureVersion++;
	}

	/** The next world may have less in it. */
	public static void nextWorld() {
		farthest(Distance.MOST);
	}

	/** Frees what closed engines left for the next one. */
	public static void tidy() {
		Buffer.deleteRecycled();
	}

	@Override
	public void close() {
		super.close();
		if (passes != null) {
			passes.setEarly(null);
		}
		terrain.delete();
		clouds.delete();
	}

	@Override
	void store(Section section, Mesh mesh) {
		if (mesh.total > 0 && !terrain.store(section, mesh)) {
			giveUp();
			mesh = new Mesh();
			section.take(mesh);
			grid.content[section.slot] = 0;
		}
		terrain.show(section, mesh);
		if (mesh.globalBlockEntities.length > 0) {
			renderer.updateGlobalBlockEntities(List.of(), List.of(mesh.globalBlockEntities));
		}
	}

	/**
	 * There is more terrain than the shaders can reach. From the next frame on some of it is left out, or if that was little already,
	 * Minecraft draws it.
	 */
	private void giveUp() {
		if (isFull) {
			return;
		}
		isFull = true;
		if (grid.distance > VideoMemory.ENOUGH) {
			int fewer = VideoMemory.fewer(grid.distance, terrain.ids.radius(grid.height));
			farthest(fewer);
			LOG.warn(
					"This graphics card cannot take more than {} faces, so this world is shown up to {} chunks away",
					String.format("%,d", terrain.quads()), fewer);
			return;
		}
		supported = false;
		LOG.error(
				"This graphics card cannot take more than {} faces, Minecraft draws the terrain until the next start. A lower render distance helps",
				String.format("%,d", terrain.quads()));
		if (passes != null) {
			TerrainPasses.withdraw();
		}
	}

	@Override
	void release(Section section) {
		if (section.globalBlockEntities.length > 0) {
			renderer.updateGlobalBlockEntities(List.of(section.globalBlockEntities), List.of());
		}
		super.release(section);
	}

	@Override
	void free(Section section) {
		terrain.free(section);
	}

	@Override
	void removed(Section section) {
		terrain.removed(section);
	}

	@Override
	void becameIdle() {
		terrain.becameIdle();
	}

	@Override
	public void replace(Section section, int[] quads, int[] marks) {
		terrain.replace(section.base + section.opaque, quads, marks);
	}

	@Override
	public int[] marks(Section section) {
		return section.sortableMarks;
	}

	@Override
	ShadowLight light() {
		return terrain.light();
	}

	@Override
	boolean isShadow() {
		return passes != null && passes.isShadow();
	}

	@Override
	void list(Reachable reach, byte[] content) {
		terrain.list(reach, content, sections);
	}

	@Override
	boolean isInView(Section section) {
		return terrain.isInView(section);
	}

	@Override
	boolean isBuildable(LevelChunk[] chunks, boolean first) {
		return BorderColumns.isBuildable(i -> chunks[i] != null);
	}

	@Override
	long frameBegin() {
		return FramePacing.frameBegin();
	}

	@Override
	boolean isLit(Section section) {
		return level.getLightEngine().lightOnInSection(SectionPos.of(section.x, section.y, section.z));
	}

	/** @return whether to call {@link #updateEarly} before the sky, for a shader pack that leaves it out behind the terrain */
	public boolean wantsEarly() {
		return passes != null && passes.wantsEarly() && !isMovedLate;
	}

	/** What {@link #update} does, which then has nothing left to do for this picture. */
	public void updateEarly(Vec3 position, Frustum frustum, boolean cull) {
		super.update(position, frustum, cull);
		isUpdated = true;
	}

	@Override
	public void update(Vec3 position, Frustum frustum, boolean cull) {
		if (!isUpdated) {
			super.update(position, frustum, cull);
		}
		isUpdated = false;
	}

	private boolean drawEarly(Matrix4f view, Matrix4f projection, Vec3 camera) {
		if (!isUpdated || reach == null) {
			return false;
		}
		early = new Viewpoint(view, projection, camera, passes.shift()).copy();
		startFrame(early);
		return ((ComputeRenderer) terrain).drawEarly(early);
	}

	private void startFrame(Viewpoint viewpoint) {
		if (seenTextureVersion != textureVersion) {
			seenTextureVersion = textureVersion;
			terrain.texturesChanged();
		}
		terrain.startFrame(viewpoint);
		listNew();
	}

	/** @return whether everything is ready for this view since before the sky */
	private boolean isReady(Viewpoint viewpoint) {
		if (early == null) {
			return false;
		}
		boolean isSame = early.equals(viewpoint);
		early = null;
		if (!isSame) {
			isMovedLate = true;
			((ComputeRenderer) terrain).forgetEarly();
		}
		return isSame;
	}

	public void draw(RenderType type, Matrix4f view, Matrix4f projection, double x, double y, double z) {
		if (reach == null || !Layer.isMinecrafts(type)) {
			return;
		}
		try {
			drawLayer(type, view, projection, x, y, z);
		} catch (RuntimeException broken) {
			if (passes == null) {
				throw broken;
			}
			// The other layers of this picture may break as well
			if (Frame.isDrawing()) {
				Frame.fail(broken);
			}
		}
	}

	private void drawLayer(RenderType type, Matrix4f view, Matrix4f projection, double x, double y, double z) {
		var viewpoint = new Viewpoint(view, projection, new Vec3(x, y, z), passes == null || passes.isShadow() ? null : passes.shift());
		int layer = Layer.of(type);
		if (passes != null && passes.isShadow()) {
			((ComputeRenderer) terrain).drawShadow(layer, viewpoint, picture);
			return;
		}
		if (layer == Layer.SOLID) {
			if (!isReady(viewpoint)) {
				startFrame(viewpoint);
			}
			terrain.drawOpaque(viewpoint);
		} else if (layer == Layer.CUTOUT) {
			terrain.drawDeferred(viewpoint);
		} else if (layer >= Layer.OPAQUE) {
			terrain.drawTranslucent(type, layer, viewpoint);
		}
	}

	/** @return false if Minecraft has to draw them */
	public boolean drawClouds(Matrix4f view, Matrix4f projection, Vec3 camera, float height, double ticks, Vec3 color, CloudStatus status) {
		return !Mesher.MINECRAFTS_WAY && clouds.draw(view, projection, camera, height, ticks, color, status);
	}

	public int drawnSections() {
		return terrain.opaque.length;
	}

	public String statistics() {
		return String.format("Damascium C: %d/%d %s, %,d quads, %d MB", drawnSections(), slots(), progress(), terrain.quads(),
				terrain.bytes() >> 20);
	}
}
