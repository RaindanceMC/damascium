package de.raindancer118.damascium.helpers;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.shading.Shading;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/** Makes dark places brighter, in the light map of the game, so that whatever is drawn with it follows. */
public final class NightEyes {
	/** After this time two thirds of the way are done, like eyes that get used to the dark, only faster. */
	private static final double SECONDS = 0.12;
	/** Less than one step of a color. */
	private static final float CLOSE = 0.004F;
	/** With all of it on, light still makes a small difference. */
	private static final float MOST = 0.9F;
	/** The End is as bright as this by itself. Shader packs only take what is brighter for somebody who sees in the dark. */
	private static final float BRIGHTER_THAN_ANY_WORLD = 0.75F;
	private static final float MOST_WITH_PACK = 0.96F;

	/** The parts that brighten.vsh counts in. */
	private static final int STEPS = 1000;
	private static final RenderPipeline BRIGHTEN = pipeline();

	private static float now;
	/** Of the light map that is drawn next. */
	private static float share;
	private static long last;

	private NightEyes() {}

	private static RenderPipeline pipeline() {
		var id = Identifier.fromNamespaceAndPath("damascium", "core/brighten");
		return RenderPipeline.builder().withLocation(id).withVertexShader(id).withFragmentShader(id)
				.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
				.withColorTargetState(new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT), ColorTargetState.WRITE_COLOR)).build();
	}

	/**
	 * To be called once in each picture.
	 *
	 * @return whether the light map is a different one from now on
	 */
	public static boolean next() {
		long time = System.nanoTime();
		float before = now;
		now = closer(now, Settings.get().nightEyes / 100F, (time - last) / 1e9);
		last = time;
		return now != before;
	}

	static float closer(float from, float to, double seconds) {
		float left = (from - to) * (float) Math.exp(-seconds / SECONDS);
		return Math.abs(left) < CLOSE ? to : to + left;
	}

	/** @param darkness of the effect in the deep dark, which nobody's eyes get used to */
	public static void prepare(float darkness) {
		share = share(now * Math.clamp(1 - darkness, 0, 1), Shading.isOn());
	}

	/** Takes away a part of what each color lacks to white. */
	public static void brighten(RenderPass lightMap) {
		int step = Math.round(share * STEPS);
		if (step > 0) {
			lightMap.setPipeline(RenderSystem.getCompiledPipeline(BRIGHTEN, lightMap.activeSubpass()));
			lightMap.draw(3, 1, 3 * step, 0);
		}
	}

	/** @return which part of what a color lacks to white it gets */
	static float share(float strength, boolean isWithPack) {
		if (strength <= 0) {
			return 0;
		}
		return isWithPack ? BRIGHTER_THAN_ANY_WORLD + strength * (MOST_WITH_PACK - BRIGHTER_THAN_ANY_WORLD) : strength * MOST;
	}

	/** Off, or back to what it was before. */
	public static void turn(Settings settings) {
		if (settings.nightEyes > 0) {
			settings.nightEyesLast = settings.nightEyes;
			settings.nightEyes = 0;
		} else {
			settings.nightEyes = settings.nightEyesLast;
		}
	}
}
