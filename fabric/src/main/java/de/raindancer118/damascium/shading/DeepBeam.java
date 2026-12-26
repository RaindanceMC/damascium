package de.raindancer118.damascium.shading;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.RenderType;

/** The glow around the beams of beacons. Minecraft leaves out its depth, but some packs only find it with that. */
public final class DeepBeam extends RenderType {
	private static final Map<RenderType, RenderType> KNOWN = new ConcurrentHashMap<>();

	private DeepBeam(RenderType usual) {
		super("damascium_deep_beam", usual.format(), usual.mode(), usual.bufferSize(), usual.affectsCrumbling(), usual.sortOnUpload(),
				() -> {
					usual.setupRenderState();
					RenderSystem.depthMask(true);
				}, usual::clearRenderState);
	}

	/** @return the same, with its depth if the pack asks for that */
	public static RenderType of(RenderType usual) {
		return Frame.hasDeepBeams() ? KNOWN.computeIfAbsent(usual, DeepBeam::new) : usual;
	}
}
