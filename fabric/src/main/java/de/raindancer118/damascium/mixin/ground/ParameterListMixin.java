package de.raindancer118.damascium.mixin.ground;

import de.raindancer118.damascium.ground.BiomeLayers;
import de.raindancer118.damascium.ground.LayeredClimates;
import de.raindancer118.damascium.start.DelayedClimates;
import java.util.Optional;
import net.minecraft.world.level.biome.Climate;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Lets the list of climates keep its {@link BiomeLayers}, which are the same for all chunks of a dimension. */
@Mixin(Climate.ParameterList.class)
abstract class ParameterListMixin implements LayeredClimates {
	@Shadow
	@Final
	private Climate.RTree<?> index;
	/** Null as long as nobody has asked, empty if the search by layers is not possible. */
	@Unique
	private volatile Optional<BiomeLayers<?>> damascium$layers;

	@Override
	public BiomeLayers<?> damascium$layers() {
		var layers = damascium$layers;
		if (layers == null) {
			synchronized (this) {
				layers = damascium$layers;
				if (layers == null) {
					var tree = index == null ? ((DelayedClimates) this).damascium$tree() : index;
					damascium$layers = layers = BiomeLayers.isPossible(tree) ? Optional.of(BiomeLayers.of(tree)) : Optional.empty();
				}
			}
		}
		return layers.orElse(null);
	}
}
