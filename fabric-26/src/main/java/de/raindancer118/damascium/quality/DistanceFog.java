package de.raindancer118.damascium.quality;

import de.raindancer118.damascium.Details;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.engine.FarLook;
import de.raindancer118.damascium.horizon.Horizon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.core.SectionPos;

/** The fog at the end of the view. That of water, lava, the Nether, bosses and effects belongs to the game and stays. */
public final class DistanceFog {
	/** As far as Minecraft can see, in blocks. What ends behind it is haze that nothing disappears in, all other fog is much closer. */
	private static final float FARTHEST_VIEW = 512;

	/** Where the haze of the overworld ends in good weather. */
	private static final float USUAL_HAZE = 1024;

	private DistanceFog() {}

	/** @param fog of the picture at hand as Minecraft wants it, is changed */
	public static void change(FogData fog) {
		if (Horizon.isInPlaceOfChunks()) {
			int chunks = Minecraft.getInstance().options.getEffectiveRenderDistance();
			changeWithLand(fog, Settings.get(), SectionPos.sectionToBlockCoord(chunks));
		} else {
			change(fog, Settings.get());
		}
	}

	/**
	 * The same where the land goes on behind the chunks. There the player says how thick the haze is, and in rain it is thicker.
	 *
	 * @param fog as Minecraft would want it if chunks went as far as the land. Is changed
	 * @param chunksEnd where the last chunk ends, in blocks
	 */
	static void changeWithLand(FogData fog, Settings settings, float chunksEnd) {
		if (fog.environmentalEnd <= FARTHEST_VIEW) {
			change(fog, settings);
			return;
		}
		float part = Math.min(1, fog.environmentalEnd / USUAL_HAZE);
		float start = FarLook.fogStart(settings, (int) chunksEnd);
		float end = FarLook.fogEnd(settings, start, fog.renderDistanceEnd);
		change(fog, settings);
		fog.environmentalStart = settings.fog && end != Details.NO_FOG ? start * part : Details.NO_FOG;
		fog.environmentalEnd = settings.fog && end != Details.NO_FOG ? end * part : Details.NO_FOG;
	}

	/** @param fog as Minecraft wants it, is changed */
	static void change(FogData fog, Settings settings) {
		if (fog.renderDistanceEnd > FARTHEST_VIEW && fog.environmentalEnd > FARTHEST_VIEW) {
			// The haze would swallow what is farther away than Minecraft ever looked, so it is as thick at the end of the view as there
			float farther = fog.renderDistanceEnd / FARTHEST_VIEW;
			fog.environmentalStart *= farther;
			fog.environmentalEnd *= farther;
		}
		if (!settings.fog) {
			fog.renderDistanceStart = fog.renderDistanceEnd = Details.NO_FOG;
			if (fog.environmentalEnd > FARTHEST_VIEW) {
				fog.environmentalStart = fog.environmentalEnd = Details.NO_FOG;
			}
		} else if (settings.fogStart < 100) {
			fog.renderDistanceStart = fog.renderDistanceStart * settings.fogStart / 100;
		}
	}
}
