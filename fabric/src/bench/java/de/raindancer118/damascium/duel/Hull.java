package de.raindancer118.damascium.duel;

import java.util.Collection;
import net.minecraft.core.BlockPos;

/** A hull without a ship around it. Sable keeps the sea out of it, so the bottom shows. */
final class Hull {
	private static final int SEA = 62;
	private static final int REACH = 6;

	private Hull() {}

	/** Where somebody at this place sees the sea in the middle of the picture. */
	static void launch(double x, double y, double z, float yaw, float pitch) {
		double away = (y - SEA) / Math.tan(Math.toRadians(pitch));
		var middle = BlockPos.containing(x - Math.sin(Math.toRadians(yaw)) * away, SEA, z + Math.cos(Math.toRadians(yaw)) * away);
		try {
			var renderer = Class.forName("dev.ryanhcode.sable.SableClient").getField("WATER_OCCLUSION_RENDERER").get(null);
			renderer.getClass().getMethod("setIsEnabled", boolean.class).invoke(null, true);
			renderer.getClass().getMethod("addRegion", Collection.class).invoke(renderer,
					BlockPos.betweenClosedStream(middle.offset(-REACH, -REACH, -REACH), middle.offset(REACH, 2, REACH))
							.map(BlockPos::immutable).toList());
		} catch (ReflectiveOperationException failure) {
			throw new IllegalStateException("There is no Sable to keep the sea out", failure);
		}
	}
}
