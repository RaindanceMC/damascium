package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Distance;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.preview.Preview;
import de.raindancer118.damascium.shading.Shading;
import de.raindancer118.damascium.shading.TerrainPasses;
import java.util.List;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.slf4j.LoggerFactory;

/**
 * Renders the terrain of one world instead of Minecraft: {@link Landscape} has the sections built, {@link TerrainRenderer} keeps them and
 * decides what to draw.
 */
public final class Engine extends Landscape {
	private static Boolean supported;
	private static Engine current;
	/** Less than the player wants if the terrain of a world does not fit the graphics card. The server in this game asks as well. */
	private static volatile int farthest = Distance.MOST;
	private static int farthestInPreview = Distance.MOST;
	/** Counts up whenever holes in textures move. */
	private static int holes;

	private final LevelRenderer renderer;
	private final TerrainRenderer terrain;
	/** Of the shader pack in use, or null. */
	private final TerrainPasses passes;
	private final int passesVersion;
	private final Clouds clouds = new Clouds();
	private int seenHoles;
	private boolean full;
	/** Whether {@link #updateEarly} did the work for this picture */
	private boolean isUpdated;
	/** The view that the terrain got ready for before the sky, the place is null without one */
	private final Matrix4f earlyView = new Matrix4f();
	private final Matrix4f earlyProjection = new Matrix4f();
	private Vec3 earlyPlace;
	/** Another mod moves the picture behind the sky. */
	private boolean moves;

	private Engine(ClientLevel level, LevelRenderer renderer, int distance, TerrainPasses passes) {
		// Some packs want to have everything on the map of their light
		super(level, new Grid(distance, level.getMinSection(), level.getSectionsCount()), MeshStyle.of(passes),
				passes != null && passes.everyShadow());
		this.renderer = renderer;
		this.passes = passes;
		passesVersion = passes == null ? 0 : passes.version();
		BlockTraits.forget(passes);
		terrain = GpuFeatures.OLD ? new LegacyRenderer(grid) : new ComputeRenderer(grid, passes);
		if (passes != null) {
			passes.setEarly(this::drawEarly);
		}
	}

	/** @return null if the graphics card lacks something or the player wants it that way, then Minecraft keeps rendering itself */
	public static Engine create(ClientLevel level, LevelRenderer renderer, int distance) {
		if (supported == null) {
			supported = !GpuFeatures.OLD || LegacyRenderer.supported();
		}
		if (!supported || !Settings.get().renderer) {
			return null;
		}
		// A shader pack replaces those of a resource pack, too
		var passes = passes();
		return passes == null && (ReplacedShaders.terrain() || Shading.isOn()) ? null : new Engine(level, renderer, distance, passes);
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

	/** @return whether another shader pack, or none, needs other meshes. Then there has to be a new engine. */
	public boolean isOutdated() {
		var now = passes();
		return full || now != passes || now != null && now.version() != passesVersion;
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
		holes++;
	}

	/** The next world may have less in it. */
	public static void nextWorld() {
		farthest(Distance.MOST);
	}

	/** Frees what closed engines left for the next one. */
	public static void tidy() {
		Buffer.deleteLeft();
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
		if (full) {
			return;
		}
		full = true;
		if (grid.distance > VideoMemory.ENOUGH) {
			int fewer = VideoMemory.fewer(grid.distance, terrain.homes.radius(grid.height));
			farthest(fewer);
			LoggerFactory.getLogger("Damascium").warn(
					"This graphics card cannot take more than {} faces, so this world is shown up to {} chunks away",
					String.format("%,d", terrain.quads()), fewer);
			return;
		}
		supported = false;
		LoggerFactory.getLogger("Damascium").error(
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
	Rays.Light light() {
		return terrain.light();
	}

	@Override
	boolean isShadow() {
		return passes != null && passes.isShadow();
	}

	@Override
	void list(Reach.Result reach, byte[] content) {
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
	boolean isLit(Section section) {
		return level.getLightEngine().lightOnInSection(SectionPos.of(section.x, section.y, section.z));
	}

	/** @return whether to call {@link #updateEarly} before the sky, for a shader pack that leaves it out behind the terrain */
	public boolean wantsEarly() {
		return passes != null && passes.wantsEarly() && !moves;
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

	private boolean drawEarly(Matrix4f view, Matrix4f projection, Vec3 position) {
		if (!isUpdated || reach == null) {
			return false;
		}
		look(view, projection, position);
		earlyView.set(view);
		earlyProjection.set(projection);
		earlyPlace = position;
		return ((ComputeRenderer) terrain).drawEarly(view, projection, position);
	}

	private void look(Matrix4f view, Matrix4f projection, Vec3 position) {
		if (seenHoles != holes) {
			seenHoles = holes;
			terrain.texturesChanged();
		}
		terrain.look(view, projection, position);
		listNew();
	}

	/** @return whether everything is ready for this view since before the sky */
	private boolean isReady(Matrix4f view, Matrix4f projection, Vec3 position) {
		if (earlyPlace == null) {
			return false;
		}
		boolean isSame = earlyPlace.equals(position) && earlyView.equals(view) && earlyProjection.equals(projection);
		earlyPlace = null;
		if (!isSame) {
			moves = true;
			((ComputeRenderer) terrain).forgetEarly();
		}
		return isSame;
	}

	public void draw(RenderType type, Matrix4f view, Matrix4f projection, double x, double y, double z) {
		if (reach == null) {
			return;
		}
		var position = new Vec3(x, y, z);
		int layer = Layer.of(type);
		if (passes != null && passes.isShadow()) {
			((ComputeRenderer) terrain).drawShadow(layer, view, projection, position, picture);
			return;
		}
		if (layer == Layer.SOLID) {
			if (!isReady(view, projection, position)) {
				look(view, projection, position);
			}
			terrain.drawOpaque(view, projection, position);
		} else if (layer == Layer.CUTOUT) {
			terrain.drawLeftovers(view, projection, position);
		} else if (layer >= Layer.OPAQUE) {
			terrain.drawBlended(type, layer, view, projection, position);
		}
	}

	/** @return false if Minecraft has to draw them */
	public boolean drawClouds(Matrix4f view, Matrix4f projection, Vec3 camera, float height, double ticks, Vec3 color, CloudStatus status) {
		return !Mesher.MINECRAFTS_WAY && clouds.draw(view, projection, camera, height, ticks, color, status);
	}

	public int drawnSections() {
		return terrain.opaqueCount;
	}

	public String statistics() {
		return String.format("Damascium C: %d/%d %s, %,d quads, %d MB", drawnSections(), slots(), progress(), terrain.quads(),
				terrain.bytes() >> 20);
	}
}
