package de.raindancer118.damascium.effects;

import de.raindancer118.damascium.Settings;
import java.util.Locale;
import net.minecraft.client.ParticleStatus;

/** Keeps the effects from taking more time than they are worth: whatever takes longer gets fewer new particles until it fits. */
final class Budget {
	/** In every tick, on average. That is one percent of a tick. */
	static final long NANOS = 500_000;
	private static final float LEAST = 0.05F;

	/** From {@link #LEAST} to 1. */
	private float share = 1;
	private float average;

	void took(long nanos) {
		// A single slow tick is mostly the fault of somebody else
		average += (Math.min(nanos, 8 * NANOS) - average) * 0.05F;
		share = Math.clamp(share * (average > NANOS ? 0.97F : 1.01F), LEAST, 1);
	}

	/** @return how much there is of everything, 1 is usual */
	float amount(Settings settings, ParticleStatus particles) {
		if (!settings.anyParticles) {
			return 0;
		}
		float wanted = switch (particles) {
			case ALL -> 1;
			case DECREASED -> 0.5F;
			case MINIMAL -> 0.15F;
		};
		return wanted * share * settings.livingAmount / 100;
	}

	/** Of one tick, on average. */
	float millis() {
		return average / 1_000_000;
	}

	@Override
	public String toString() {
		return String.format(Locale.ROOT, "%.0f µs per tick, %.0f %%", average / 1000, share * 100);
	}
}
