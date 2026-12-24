package de.raindancer118.damascium;

import de.raindancer118.damascium.lod.IrisLods;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Speeds up Distant Horizons and Create beside Sodium and Iris. Nearly everything happens in the mixins, this only lights the LODs once the
 * solid terrain is drawn.
 */
@Mod(value = Damascium.ID, dist = Dist.CLIENT)
public final class Damascium {
	public static final String ID = "damascium";
	public static final Logger LOG = LoggerFactory.getLogger("Damascium");
	public static final boolean IRIS = ModList.get().isLoaded("iris");

	public Damascium() {
		if (Supported.packages().contains("iris")) {
			NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderLevelStageEvent.class, event -> {
				if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) {
					IrisLods.light();
				}
			});
		}
	}
}
