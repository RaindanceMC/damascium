package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.Distance;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.Version;
import de.raindancer118.damascium.preview.Preview;
import de.raindancer118.damascium.report.OwnReport;
import de.raindancer118.damascium.shading.TerrainPasses;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.util.function.Consumer;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Renders the terrain of one world instead of Minecraft: {@link Landscape} has the sections built, {@link ComputeRenderer} keeps them and
 * decides what to draw.
 */
public final class Engine extends Landscape {
	/** Minecraft shows moving blocks, like those of pistons, until the section has them. */
	public interface Listener {
		/** @param read when the blocks of the section were read, in nanoseconds */
		void shown(long section, long read);
	}

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	/** From here on Minecraft counts something as visible that is still fading in. */
	private static final float VISIBLE = 0.3F;
	/** Longer than anything takes to appear, in milliseconds. */
	private static final int LONG = 1 << 30;
	private static Engine current;
	/** Turns false for good if the terrain of a world does not fit the graphics card. */
	private static boolean isRoomy = true;
	/** Less than the player wants if the terrain of a world does not fit the graphics card. */
	private static int farthest = Distance.MOST;
	/** The same for the preview next to the settings, which has other terrain. */
	private static int farthestInPreview = Distance.MOST;
	/**
	 * What {@link #farthest()} said last in the world. The server in this game asks from its own thread, which may not ask the graphics
	 * card.
	 */
	private static volatile int farthestInWorld = Distance.MINECRAFTS_MOST;
	/** Whether {@link #prepare} has nothing left to do. */
	private static boolean isPrepared;
	/** Whether the log says who draws the terrain. */
	private static boolean isTold;
	private static long begun = System.nanoTime();
	/** From how many {@link QuadShapes} on it is time to forget those that nothing has any more. */
	private static int mostShapes = QuadShapes.MOST;
	/** Counts how often an animation moved the holes of a texture, because other blocks may be visible through them since. */
	private static int textureVersion;
	/** Minecraft has to start again, because it expected an engine and got none. */
	private static boolean isLeftAlone;

	final ComputeRenderer terrain;
	private final Listener listener;
	private final QuadShapes shapes;
	/** Null without a shader pack. Another one that needs the same meshes may take over. */
	private PackLook pack;
	private final Matrix4f projection = new Matrix4f();
	private int fade;
	private boolean sorts = true;
	private int seenTextureVersion = textureVersion;
	private Frustum lastFrustum;
	/** The graphics card has no room for more terrain, see {@link #giveUp}. */
	private boolean isFull;

	Engine(ClientLevel level, Listener listener, int distance, MeshStyle style) {
		super(level, new Grid(distance, level.getMinSectionY(), level.getSectionsCount()), style,
				style.pack() != null && style.pack().everyShadow());
		this.listener = listener;
		BlockTraits.forget(style.models(), style.pack());
		pack = style.pack();
		shapes = style.shapes();
		try {
			terrain = new ComputeRenderer(grid, shapes, pack != null);
		} catch (RuntimeException failure) {
			super.close();
			throw failure;
		}
	}

	/** @return whether Minecraft has to draw the terrain itself, because of the graphics card, a resource pack or the player */
	public static boolean isMissing() {
		return isMissing(PackSource.isOn());
	}

	/** @param hasPack whether a shader pack draws the picture. It has programs of its own and never sees what Minecraft draws as terrain */
	static boolean isMissing(boolean hasPack) {
		return !canDraw() || !hasPack && (!Settings.get().renderer || !Pipelines.work());
	}

	/** @return whether there was more terrain than the graphics card can take, so that none is drawn here until the next start */
	public static boolean isOutOfRoom() {
		return !isRoomy;
	}

	private static boolean canDraw() {
		return isRoomy && Version.drawsIndirectly();
	}

	/** @return whether there would be any terrain with a shader pack */
	public static boolean canDrawForPacks() {
		return canDraw() && PackSource.isPossible();
	}

	/** @return whether the terrain has to be built again, because somebody else has to draw it or models of mods left too many shapes */
	public static boolean isOutdated() {
		if (!isTold) {
			isTold = true;
			LOG.info("Damascium {}. {}: {}", OwnReport.version(), Version.card(RenderSystem.getDevice()),
					isMissing() ? "Minecraft draws the terrain" : "it draws the terrain itself");
		}
		if (isLeftAlone) {
			isLeftAlone = false;
			return true;
		}
		if (current != null && current.terrain.isOut()) {
			return true;
		}
		if (current != null && current.shapes.shapes() > mostShapes) {
			mostShapes *= 2;
			return true;
		}
		if (current != null && !PackSource.isAlike(current.pack, PackSource.look())) {
			return true;
		}
		return current == null != isMissing();
	}

	/**
	 * Does a small part of what the next world would have to wait for. Once before each picture of the menus. Minecraft compiles the
	 * pipelines itself when it loads its shaders, but knows nothing of the kernels. Theorem 14 of docs/proof/start.md.
	 */
	public static void prepare() {
		if (isPrepared || isMissing()) {
			return;
		}
		var card = ComputeDevice.of(RenderSystem.getDevice());
		try {
			isPrepared = card == null || !Visibility.prepare(card);
		} catch (RuntimeException failure) {
			// The first world tries again and reports it
			isPrepared = true;
		}
	}

	/** @return up to how many chunks away the terrain can be drawn. A crash report asks as well, maybe before there is a graphics card */
	public static int farthest() {
		if (RenderSystem.tryGetDevice() == null || isMissing()) {
			return farthestInWorld = Distance.MINECRAFTS_MOST;
		}
		return Preview.isDrawing() ? farthestInPreview : (farthestInWorld = farthest);
	}

	/** @return the same as of the last frame. For any thread */
	public static int farthestInWorld() {
		return farthestInWorld;
	}

	/** The next world may have less in it. */
	public static void nextWorld() {
		if (!Preview.isDrawing()) {
			farthest = Distance.MOST;
		}
	}

	/**
	 * Opens the one for the world the player is in. The last one has to be {@link #end closed} before.
	 *
	 * @return false if not even the smallest one fits the graphics card. Then Minecraft has to draw the terrain
	 */
	public static boolean begin(ClientLevel level, Listener listener, Options options) {
		Mood.forget();
		var style = new MeshStyle(BlockModels.current(options), options.ambientOcclusion().get(), options.biomeBlendRadius().get(),
				PackSource.look());
		return begin(level, listener, options.getEffectiveRenderDistance(), style);
	}

	static boolean begin(ClientLevel level, Listener listener, int wanted, MeshStyle style) {
		while (!isMissing()) {
			int distance = Math.min(wanted, farthest());
			try {
				current = new Engine(level, listener, distance, style);
				return true;
			} catch (RuntimeException failure) {
				ComputeDevice.requireFull(failure);
				LOG.warn("The graphics card has no memory left: {}", failure.getMessage());
				giveUp(distance, distance, 0, style.pack() != null);
			}
		}
		isLeftAlone = true;
		return false;
	}

	public static void end() {
		if (current != null) {
			current.close();
			current = null;
		}
	}

	/** Instead of {@link #end}, if {@link #begin} follows at once: the next one gets the large buffers. */
	public static void handOver() {
		if (current != null) {
			current.leave();
			current = null;
		}
	}

	/** @return the one of the world the player is in, or null if Minecraft draws it */
	public static Engine current() {
		return current;
	}

	/** The preview and the world take turns. */
	public static void show(Engine engine) {
		current = engine;
	}

	/** Other blocks may be visible through a texture now. */
	public static void texturesChanged() {
		textureVersion++;
	}

	@Override
	public void close() {
		super.close();
		terrain.close();
	}

	/** See {@link ComputeRenderer#leave}. */
	void leave() {
		super.close();
		terrain.leave();
	}

	/**
	 * @param fade how long new sections take to appear, in milliseconds.
	 * @param sorts whether translucent faces have to be drawn far to near
	 */
	public void configure(long fade, boolean sorts) {
		this.fade = (int) fade;
		this.sorts = sorts;
	}

	@Override
	public void update(Vec3 position, Frustum frustum, boolean cull) {
		lastFrustum = frustum;
		if (terrain.isOut()) {
			return;
		}
		try {
			super.update(position, frustum, cull);
			// The frame may end without being drawn, and the copies would be gone with it
			terrain.flush();
		} catch (RuntimeException failure) {
			refused(failure);
		}
	}

	/** Some of the last changes may be lost, but the next frame starts anew with less, see {@link #isOutdated}. */
	private void refused(RuntimeException failure) {
		terrain.refused(failure);
		giveUp();
	}

	/** All that were in view at the last {@link #update}. */
	public void blockEntities(Consumer<BlockEntity> consumer) {
		blockEntities(lastFrustum, consumer);
	}

	/** What the next {@link #prepare} draws with, including what makes the picture shake. */
	public void project(Matrix4f projection) {
		this.projection.set(projection);
	}

	/** @return the last one from {@link #project} */
	public Matrix4f projection() {
		return projection;
	}

	/** @param width and height of the picture */
	public Terrain prepare(Matrix4f view, Vec3 camera, int atlasWidth, int atlasHeight, int width, int height) {
		if (seenTextureVersion != textureVersion) {
			seenTextureVersion = textureVersion;
			terrain.texturesChanged();
		}
		terrain.startFrame(new ViewFrustum(view, projection, camera, width, height));
		listNew();
		return terrain.prepare(now(), fade, atlasWidth, atlasHeight);
	}

	/** Whether the meshes are those for a shader pack. */
	public boolean isForPack() {
		return pack != null;
	}

	/** Everything prepared so far was drawn and submitted. */
	public void endFrame() {
		if (terrain.isOut()) {
			giveUp();
		}
		terrain.endFrame();
	}

	private static int now() {
		return (int) Util.getMillis();
	}

	private void appear(Section section) {
		if (section.since == 0) {
			var center = new BlockPos((section.x << 4) + 8, (section.y << 4) + 8, (section.z << 4) + 8);
			section.since = Version.appearsAtOnce(center.distSqr(BlockPos.containing(camera))) ? appearedLongAgo() : notZero(now());
		}
	}

	private static int appearedLongAgo() {
		return notZero(now() - LONG);
	}

	/** That would mean never. */
	private static int notZero(int time) {
		return time == 0 ? -1 : time;
	}

	@Override
	void store(Section section, Mesh mesh) {
		appear(section);
		if (mesh.total > 0 && !terrain.store(section, mesh)) {
			giveUp();
			mesh = new Mesh();
			section.take(mesh);
			grid.content[section.slot] = 0;
		}
		terrain.show(section, mesh);
	}

	/**
	 * There is more terrain than the shaders can reach. From the next frame on some of it is left out, or if that was little already,
	 * Minecraft draws it.
	 */
	void giveUp() {
		if (isFull) {
			return;
		}
		isFull = true;
		giveUp(grid.distance, terrain.ids.radius(grid.height), terrain.quads(), pack != null);
	}

	/** @param radius up to how many chunks away everything fitted */
	private static void giveUp(int distance, int radius, int faces, boolean hasPack) {
		var quads = String.format("%,d", faces);
		if (distance > VideoMemory.ENOUGH) {
			int fewer = VideoMemory.fewer(distance, radius);
			if (Preview.isDrawing()) {
				farthestInPreview = fewer;
			} else {
				farthest = fewer;
			}
			LOG.warn("This graphics card has no room for more terrain, so this world is shown up to {} chunks away. There were {} faces",
					fewer,
					quads);
			return;
		}
		isRoomy = false;
		LOG.error(
				"This graphics card has no room for more terrain, so Minecraft draws it until the next start. There were {} faces. A lower render distance helps",
				quads);
		if (hasPack) {
			TerrainPasses.withdraw();
		}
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
	public int[] packed(int[] quads) {
		return shapes.pack(quads, quads.length / Quads.INTS, new QuadShapes.Room());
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
		return pack == null ? null : pack.light();
	}

	@Override
	boolean isShadow() {
		return pack != null && pack.isShadow();
	}

	@Override
	void list(Reachable reach, byte[] content) {
		terrain.list(reach, content, sections);
	}

	@Override
	void becameIdle() {
		terrain.becameIdle();
	}

	@Override
	boolean isInView(Section section) {
		return terrain.isInView(section);
	}

	/**
	 * Like {@link net.minecraft.client.SectionUpdateTracker}: the first time all around has to be there with its light, later on nothing
	 * has.
	 */
	@Override
	boolean isBuildable(LevelChunk[] chunks, boolean first) {
		for (int i = 0; i < 9; i++) {
			var chunk = chunks[i];
			if (chunk == null ? first || i == 4
					: first && !level.getLightEngine().lightOnInColumn(SectionPos.getZeroNode(chunk.getPos().x(), chunk.getPos().z()))) {
				return false;
			}
		}
		return true;
	}

	@Override
	boolean isLit(Section section) {
		return true;
	}

	/** Before everything else that belongs to a picture, like ticks and new chunks. */
	public static void beginFrame() {
		begun = System.nanoTime();
	}

	@Override
	long frameBegin() {
		return begun;
	}

	@Override
	boolean needsSorting() {
		return sorts;
	}

	@Override
	boolean isShown(Section section) {
		return now() - section.since >= VISIBLE * fade;
	}

	@Override
	void beforeCopy(Section section) {
		section.read = Util.getNanos();
		if (section.since == 0 && grid.state[section.slot] == Grid.READY) {
			// There was only air so far, which appeared long ago
			section.since = appearedLongAgo();
		}
	}

	@Override
	void nowShown(Section section) {
		appear(section);
		if (section.read != 0) {
			listener.shown(SectionPos.asLong(section.x, section.y, section.z), section.read);
		}
	}

	public int drawnSections() {
		return terrain.drawnSections();
	}

	public String statistics() {
		return String.format("%d/%d %s, %,d quads, %d MB, %,d shapes in %,d colors", drawnSections(), slots(), progress(), terrain.quads(),
				terrain.bytes() >> 20, shapes.shapes(),
				shapes.colors());
	}
}
