package de.raindancer118.damascium.mixin.world.spawn;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LocalMobCapCalculator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** All kinds of mobs ask for the same chunk, one after the other. */
@Mixin(LocalMobCapCalculator.class)
abstract class LocalMobCapCalculatorMixin {
	@Unique
	private long damascium$last;
	@Unique
	private List<ServerPlayer> damascium$near;

	@WrapMethod(method = "getPlayersNear")
	private List<ServerPlayer> damascium$remember(ChunkPos chunk, Operation<List<ServerPlayer>> find) {
		long name = chunk.toLong();
		if (damascium$near == null || damascium$last != name) {
			damascium$near = find.call(chunk);
			damascium$last = name;
		}
		return damascium$near;
	}
}
