package de.raindancer118.damascium.mixin.world.client;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import de.raindancer118.damascium.world.AmbientDraws;
import de.raindancer118.damascium.world.BiomeParticles;
import de.raindancer118.damascium.world.RainBiomes;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Only looks at blocks and biomes for their particles if {@link AmbientDraws} says that there may be some. Holds {@link RainBiomes}. */
@Mixin(ClientLevel.class)
abstract class ClientLevelMixin implements AmbientDraws.Holder, RainBiomes.Holding {
	@Unique
	private AmbientDraws damascium$ambientDraws;
	@Unique
	private final RainBiomes damascium$rainBiomes = new RainBiomes();

	@Override
	public AmbientDraws damascium$ambientDraws() {
		if (damascium$ambientDraws == null) {
			var level = (ClientLevel) (Object) this;
			damascium$ambientDraws = new AmbientDraws(level, new BiomeParticles(level.environmentAttributes(), level::getChunk));
		}
		return damascium$ambientDraws;
	}

	@Override
	public RainBiomes damascium$rainBiomes() {
		return damascium$rainBiomes;
	}

	/** Whoever holds a barrier or a light block sees where others are. */
	@WrapWithCondition(
			method = "animateTick",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/multiplayer/ClientLevel;doAnimateTick(IIIILnet/minecraft/util/RandomSource;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/BlockPos$MutableBlockPos;)V"))
	private boolean damascium$mayStir(ClientLevel level, int x, int y, int z, int reach, RandomSource ofBlocks, Block marker,
			BlockPos.MutableBlockPos pos) {
		return marker != null || !damascium$ambientDraws().skip(level.getRandom(), x, y, z, reach);
	}
}
