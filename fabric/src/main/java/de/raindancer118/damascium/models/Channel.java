package de.raindancer118.damascium.models;

import java.util.Locale;
import net.minecraft.client.model.geom.ModelPart;

/** What a model variable like head.rx can change about a part: where it is, how it is turned, its size and whether it is there. */
enum Channel {
	TX, TY, TZ, RX, RY, RZ, SX, SY, SZ, VISIBLE, VISIBLE_BOXES;

	static final int COUNT = values().length;

	/** @return null if there is no such thing */
	static Channel of(String name) {
		for (var channel : values()) {
			if (channel.name().toLowerCase(Locale.ROOT).equals(name)) {
				return channel;
			}
		}
		return null;
	}

	float get(ModelPart part) {
		return switch (this) {
			case TX -> part.x;
			case TY -> part.y;
			case TZ -> part.z;
			case RX -> part.xRot;
			case RY -> part.yRot;
			case RZ -> part.zRot;
			case SX -> part.xScale;
			case SY -> part.yScale;
			case SZ -> part.zScale;
			case VISIBLE -> part.visible ? 1 : 0;
			case VISIBLE_BOXES -> part.skipDraw ? 0 : 1;
		};
	}

	boolean isTruth() {
		return this == VISIBLE || this == VISIBLE_BOXES;
	}
}
