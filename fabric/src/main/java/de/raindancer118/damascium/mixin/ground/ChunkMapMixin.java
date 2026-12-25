package de.raindancer118.damascium.mixin.ground;

import de.raindancer118.damascium.ground.Neighborhoods;
import net.minecraft.Util;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Every world has its own places. */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin implements Neighborhoods.Keeper {
	@Unique
	private final Neighborhoods damascium$neighborhoods = new Neighborhoods(Util.backgroundExecutor());

	@Override
	public Neighborhoods damascium$neighborhoods() {
		return damascium$neighborhoods;
	}
}
