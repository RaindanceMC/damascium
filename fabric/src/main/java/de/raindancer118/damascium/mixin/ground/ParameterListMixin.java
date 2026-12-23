package de.raindancer118.damascium.mixin.ground;

import de.raindancer118.damascium.ground.Layered;
import de.raindancer118.damascium.ground.Layers;
import de.raindancer118.damascium.start.Delayed;
import java.util.Optional;
import net.minecraft.world.level.biome.Climate;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Climate.ParameterList.class)
abstract class ParameterListMixin implements Layered {
	@Shadow
	@Final
	private Climate.RTree<?> index;
	/** Null as long as nobody asked, empty if it is not possible. */
	@Unique
	private volatile Optional<Layers<?>> damascium$layers;

	@Override
	public Layers<?> damascium$layers() {
		var layers = damascium$layers;
		if (layers == null) {
			synchronized (this) {
				layers = damascium$layers;
				if (layers == null) {
					var tree = index == null ? ((Delayed) this).damascium$tree() : index;
					damascium$layers = layers = Layers.isPossible(tree) ? Optional.of(Layers.of(tree)) : Optional.empty();
				}
			}
		}
		return layers.orElse(null);
	}
}
