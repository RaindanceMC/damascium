package de.raindancer118.damascium.ui;

import com.mojang.serialization.Codec;
import de.raindancer118.damascium.Distance;
import java.util.Optional;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;

/**
 * The render distances of {@link Distance} for the slider of Minecraft. The file with the options still has the distance in it, as other
 * versions and Minecraft without us want to read it.
 */
public final class DistanceRange implements OptionInstance.SliderableValueSet<Integer> {
	private static final OptionInstance.IntRange PLACES = new OptionInstance.IntRange(0, Distance.LAST);

	@Override
	public double toSliderValue(Integer distance) {
		return PLACES.toSliderValue(Distance.placeOf(distance));
	}

	@Override
	public Integer fromSliderValue(double slider) {
		return Distance.at(PLACES.fromSliderValue(slider));
	}

	@Override
	public Optional<Integer> next(Integer distance) {
		return Optional.of(Distance.at(Math.min(Distance.placeOf(distance) + 1, Distance.LAST)));
	}

	@Override
	public Optional<Integer> previous(Integer distance) {
		return Optional.of(Distance.at(Math.max(Distance.placeOf(distance) - 1, 0)));
	}

	/** Every distance is a new world for the renderer, so the slider waits until it is let go. */
	@Override
	public boolean applyValueImmediately() {
		return false;
	}

	@Override
	public Optional<Integer> validateValue(Integer distance) {
		return distance >= Distance.at(0) && distance <= Distance.MOST ? Optional.of(distance) : Optional.empty();
	}

	@Override
	public Codec<Integer> codec() {
		return Codec.intRange(Distance.at(0), Distance.MOST);
	}

	/** What the slider says if the graphics card is full, or if Minecraft's own renderer cannot go as far as the player wants. */
	public static Component limited(Component caption, int distance, int farthest) {
		return Options.genericValueLabel(caption, Component.literal(Words.of("unit.chunksHere", distance, farthest)));
	}
}
