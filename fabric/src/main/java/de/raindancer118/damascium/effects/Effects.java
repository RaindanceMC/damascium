package de.raindancer118.damascium.effects;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.SwarmPainter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.Mth;

/**
 * The living world: everything that puts something into it is in {@link #SOURCES}. While all of it is off there are no mixins, and nothing
 * here runs.
 */
public final class Effects {
	/** Implemented by the particle engine if the mixins are there. They are only if something was on when the game started. */
	public interface Holder {}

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
	private static DynamicTexture pictures;
	private static boolean wasOn;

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
		boolean isOn = level != null && Living.isAnyOn(settings);
		if (!isOn) {
			if (wasOn) {
				wasOn = false;
				clear();
			}
			return;
		}
		wasOn = true;
		long start = System.nanoTime();
		var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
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

	/**
	 * Within the particles of the game, with their light and depth.
	 *
	 * @param solid and soft which halves of the particles it is the turn of
	 */
	public static void draw(Camera camera, float partialTick, boolean solid, boolean soft) {
		// The preview next to the settings shows another world
		if (!wasOn || Minecraft.getInstance().level != HERE.level) {
			return;
		}
		if (painters == null) {
			painters = new SwarmPainter[] {new SwarmPainter(false), new SwarmPainter(false), new SwarmPainter(true),
				new SwarmPainter(true)};
		}
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		if (solid) {
			RenderSystem.depthMask(true);
			draw(2, camera, partialTick);
			draw(3, camera, partialTick);
			draw(1, camera, partialTick);
		}
		if (soft) {
			RenderSystem.depthMask(false);
			draw(0, camera, partialTick);
		}
	}

	private static void draw(int index, Camera camera, float partialTick) {
		var swarm = SWARMS[index];
		if (swarm.written == 0) {
			return;
		}
		if (swarm == PIECES) {
			RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
		} else {
			RenderSystem.setShaderTexture(0, pictures().getId());
		}
		var at = camera.getPosition();
		swarm.draw(painters[index], at.x, at.y, at.z, partialTick);
	}

	private static DynamicTexture pictures() {
		if (pictures == null) {
			try (var stream = Effects.class.getResourceAsStream("/assets/damascium/effects/sprites.png")) {
				pictures = new DynamicTexture(NativeImage.read(stream));
			} catch (IOException broken) {
				throw new UncheckedIOException(broken);
			}
		}
		return pictures;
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
