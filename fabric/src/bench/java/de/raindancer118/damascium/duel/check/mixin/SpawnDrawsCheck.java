package de.raindancer118.damascium.duel.check.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.raindancer118.damascium.duel.check.Compare;
import de.raindancer118.damascium.world.SpawnDraws;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import org.spongepowered.asm.mixin.Mixin;

/** Places without room for mobs, which are passed over without losing a random number. */
@Mixin(value = SpawnDraws.class, remap = false)
abstract class SpawnDrawsCheck {
	@WrapMethod(method = "skip")
	private boolean duel$skipped(ChunkAccess chunk, LegacyRandomSource random, Operation<Boolean> skip) {
		long before = random.seed.get();
		boolean skipped = skip.call(chunk, random);
		Compare.draws(chunk, before, skipped, random.seed.get());
		return skipped;
	}
}
