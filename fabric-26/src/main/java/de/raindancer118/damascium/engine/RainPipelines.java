package de.raindancer118.damascium.engine;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** What {@link RainPainter} draws with, for each of Minecraft's pipelines for rain and snow. */
final class RainPipelines {
	private static final Logger LOG = LoggerFactory.getLogger("Damascium");
	private static final String SUFFIX = "_streaks";
	private static final Map<RenderPipeline, RenderPipeline> OURS = new IdentityHashMap<>();
	/** Whether a resource pack has its own shader for particles. Ours knows nothing about it. */
	private static boolean isReplaced;
	private static boolean isBroken;

	private RainPipelines() {}

	/** @return whether rain can be drawn with them. Changes when resources are loaded */
	static boolean work() {
		return !isReplaced && !isBroken;
	}

	/** Resources are loaded. */
	static void begin() {
		isBroken = false;
	}

	/** The shaders that are in use from now on are known. */
	static void look(boolean isReplaced) {
		RainPipelines.isReplaced = isReplaced;
		if (isReplaced) {
			LOG.warn("A resource pack has its own shader for particles, so Minecraft draws rain and snow");
		}
	}

	/** @return whether the pipeline is one of these */
	static boolean gaveUp(Identifier location) {
		if (!location.getPath().endsWith(SUFFIX)) {
			return false;
		}
		isBroken = true;
		LOG.error("The graphics card does not take {}, so Minecraft draws rain and snow", location);
		return true;
	}

	static RenderPipeline of(RenderPipeline minecrafts) {
		return OURS.computeIfAbsent(minecrafts, any -> RainPainter.like(any, SUFFIX));
	}
}
