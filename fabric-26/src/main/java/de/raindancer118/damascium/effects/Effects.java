package de.raindancer118.damascium.effects;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.commands.RenderPass;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.SwarmPainter;
import de.raindancer118.damascium.engine.SwarmPipelines;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.ref.WeakReference;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The living world: everything that puts something into it is in {@link #SOURCES}. While all of it is off there are no mixins, and nothing
 * here runs.
 */
public final class Effects {
	/** Implemented by the particle engine if the mixins are there. They are only if something was on when the game started. */
	public interface Holder {}

	private static final Logger LOG = LoggerFactory.getLogger("Damascium");

	/** What lets light through, in no order. */
	static final Swarm SOFT = new Swarm(4096);
	/** Pictures that hide what is behind them. */
	static final Swarm SOLID = new Swarm(2048);
	/** Little cubes with the textures of blocks, and those that only have a color. */
	static final Swarm PIECES = new Swarm(1536);
	static final Swarm PLAIN_PIECES = new Swarm(1024);

	static final List<Source> SOURCES = List.of(new Rainfall(), new Eaves(), new Waterfalls(), new LeafFall(), new NightLife.Fireflies(),
			new NightLife.Moths(), new AirMotes.Pollen(), new AirMotes.CaveDust(), new AirMotes.Sand(), new Embers.Sparks(),
			new Embers.LavaBubbles(), new Glints(), new Portals(), new Sway());

	private static final Swarm[] SWARMS = {SOFT, SOLID, PIECES, PLAIN_PIECES};
	private static final Sites SITES = new Sites(Site::of);
	static final Here HERE = new Here(SITES);
	private static final Budget BUDGET = new Budget();

	private static SwarmPainter[] painters;
	private static TextureResources pictures;
	private static boolean wasOn;
	/** The world in which the graphics card had no memory left for all this. */
	private static WeakReference<ClientLevel> tooFull = new WeakReference<>(null);
	/** In the frame at hand. */
	private static boolean isShown;

	private Effects() {}

	/** Those of mobs, which come from their textures. */
	public static void forgetColors() {
		MobColors.forget();
	}

	/** Another world, or none. */
	public static void clear() {
		for (var swarm : SWARMS) {
			swarm.clear();
		}
		SITES.clear();
		Movers.clear();
		Sway.stop();
		HERE.level = null;
		HERE.roofs = null;
		Ground.level = null;
	}

	/** Whether somebody may put something into the world outside of {@link #tick}. */
	static boolean isRunning() {
		return wasOn && HERE.level != null;
	}

	/** Whether the game leaves its rain out because there is another one. */
	public static boolean replacesRain() {
		return isRunning() && Rainfall.replacesCurtains();
	}

	/** Whether the petals of the game are left out. */
	public static boolean dropsLeaves() {
		return isRunning() && Settings.get().fallingLeaves > 0;
	}

	/** With the particles of the game, so not while it is paused. */
	public static void tick(ClientLevel level) {
		var settings = Settings.get();
		boolean isOn = level != null && !tooFull.refersTo(level) && SwarmPipelines.work() && Living.isAnyOn(settings);
		if (!isOn) {
			if (wasOn) {
				wasOn = false;
				clear();
			}
			return;
		}
		wasOn = true;
		long start = System.nanoTime();
		var camera = Minecraft.getInstance().gameRenderer.mainCamera();
		HERE.look(level, camera, settings, BUDGET.amount(settings, Minecraft.getInstance().options.particles().get()));
		Ground.level = level;
		Wind.tick(level.getGameTime(), HERE.rain, level.getThunderLevel(1));
		int sites = 0;
		for (var source : SOURCES) {
			sites |= source.isOn(settings) ? source.sites() : 0;
		}
		if (!settings.swayingLanterns) {
			Sway.stop();
		}
		Movers.tick(level);
		SITES.tick(level, Mth.floor(HERE.x), Mth.floor(HERE.y), Mth.floor(HERE.z), sites, HERE.reach);
		for (var swarm : SWARMS) {
			swarm.tick();
		}
		for (var source : SOURCES) {
			if (source.isOn(settings)) {
				source.tick(HERE);
			}
		}
		for (var swarm : SWARMS) {
			swarm.write(Mth.floor(HERE.x), Mth.floor(HERE.y), Mth.floor(HERE.z));
		}
		BUDGET.took(System.nanoTime() - start);
	}

	/** Once in each frame, before anything is drawn. */
	public static void prepare(Vec3 camera, float partialTick) {
		// The preview next to the settings shows another world
		isShown = wasOn && SwarmPipelines.work() && Minecraft.getInstance().level == HERE.level;
		if (!isShown) {
			return;
		}
		try {
			if (painters == null) {
				pictures = pictures();
				painters = new SwarmPainter[] {new SwarmPainter(false), new SwarmPainter(false), new SwarmPainter(true),
					new SwarmPainter(true)};
			}
			for (int i = 0; i < SWARMS.length; i++) {
				SWARMS[i].draw(painters[i], camera.x, camera.y, camera.z, partialTick);
			}
		} catch (RuntimeException failure) {
			ComputeDevice.requireFull(failure);
			LOG.warn("The graphics card has no memory left, so there is no living world in this one: {}", failure.getMessage());
			tooFull = new WeakReference<>(HERE.level);
			isShown = false;
		}
	}

	/** @return whether the next picture has anything of it */
	public static boolean isShown() {
		return isShown;
	}

	/** After everything else that hides what is behind it. */
	public static void drawSolid(RenderPass pass) {
		if (isShown) {
			var blocks = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
			painters[2].paint(pass, SingleQuadParticle.Layer.OPAQUE_TERRAIN, null, blocks.textureView(), blocks.sampler());
			painters[3].paint(pass, SingleQuadParticle.Layer.OPAQUE, null, pictures.textureView(), pictures.sampler());
			painters[1].paint(pass, SingleQuadParticle.Layer.OPAQUE, null, pictures.textureView(), pictures.sampler());
		}
	}

	/** @param stage of the improved transparency, or null */
	public static void drawSoft(RenderPass pass, OitStage stage) {
		if (isShown) {
			painters[0].paint(pass, SingleQuadParticle.Layer.TRANSLUCENT, stage, pictures.textureView(), pictures.sampler());
		}
	}

	private static TextureResources pictures() {
		try (var stream = Effects.class.getResourceAsStream("/assets/damascium/effects/sprites.png");
				var image = NativeImage.read(stream)) {
			return TextureResources.from2dImage(() -> "Damascium living world", image);
		} catch (IOException broken) {
			throw new UncheckedIOException(broken);
		}
	}

	/** Whether the parts of the game that this needs are changed. */
	public static boolean isPossible() {
		return Holder.class.isAssignableFrom(ParticleEngine.class);
	}

	/** What a tick of the living world takes, on average. */
	public static float millisPerTick() {
		return wasOn ? BUDGET.millis() : 0;
	}

	/** For the debug screen and measurements, like 120 of 2048. */
	public static String describe() {
		return "soft " + SOFT.count + ", solid " + SOLID.count + ", pieces " + (PIECES.count + PLAIN_PIECES.count) + ", sections "
				+ SITES.sectionCount() + ", " + BUDGET;
	}
}
