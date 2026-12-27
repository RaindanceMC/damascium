package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.effects.Living;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** What {@link SwarmPainter} draws with, for each of Minecraft's pipelines for particles. */
public final class SwarmPipelines {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final String PICTURES = "_swarm";
	private static final String CUBES = "_cubes";
	private static final Map<RenderPipeline, RenderPipeline> OF_PICTURES = new IdentityHashMap<>();
	private static final Map<RenderPipeline, RenderPipeline> OF_CUBES = new IdentityHashMap<>();
	private static boolean isBroken;

	private SwarmPipelines() {}

	/** @return whether the graphics card takes them. Changes when resources are loaded */
	public static boolean work() {
		return !isBroken;
	}

	/** Resources are loaded. */
	static void begin() {
		isBroken = false;
	}

	/** @return whether the pipeline is one of these */
	static boolean gaveUp(Identifier location) {
		if (!location.getPath().endsWith(PICTURES) && !location.getPath().endsWith(CUBES)) {
			return false;
		}
		isBroken = true;
		LOG.error("The graphics card does not take {}, so there is no living world", location);
		return true;
	}

	/** @param isCube whether little blocks are drawn instead of pictures */
	static RenderPipeline of(RenderPipeline minecrafts, boolean isCube) {
		return (isCube ? OF_CUBES : OF_PICTURES).computeIfAbsent(minecrafts,
				any -> SwarmPainter.like(any, isCube, isCube ? CUBES : PICTURES));
	}

	/**
	 * What would otherwise be compiled when the first leaf falls. Nothing at all if every part of the living world is off, then whoever
	 * turns one on waits for it.
	 *
	 * @param stages those of improved transparency, and null for without
	 * @return for each of Minecraft's what is drawn like it
	 */
	static Map<RenderPipeline, List<RenderPipeline>> twins(List<OitStage> stages) {
		var twins = new IdentityHashMap<RenderPipeline, List<RenderPipeline>>();
		if (Living.isAnyOn(Settings.get())) {
			add(twins, SingleQuadParticle.Layer.OPAQUE_TERRAIN, null, true);
			add(twins, SingleQuadParticle.Layer.OPAQUE, null, true);
			add(twins, SingleQuadParticle.Layer.OPAQUE, null, false);
			for (var stage : stages) {
				add(twins, SingleQuadParticle.Layer.TRANSLUCENT, stage, false);
			}
		}
		return twins;
	}

	private static void add(Map<RenderPipeline, List<RenderPipeline>> twins, SingleQuadParticle.Layer layer, OitStage stage,
			boolean isCube) {
		var minecrafts = layer.pipelineProvider().apply(stage);
		twins.computeIfAbsent(minecrafts, any -> new ArrayList<>()).add(of(minecrafts, isCube));
	}
}
