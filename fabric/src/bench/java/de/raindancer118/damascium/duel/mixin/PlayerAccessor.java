package de.raindancer118.damascium.duel.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets {@link de.raindancer118.damascium.duel.Guests} wear every layer of their skin. */
@Mixin(Player.class)
public interface PlayerAccessor {
	/** Which outer layers of the skin show. */
	@Accessor("DATA_PLAYER_MODE_CUSTOMISATION")
	static EntityDataAccessor<Byte> duel$layers() {
		throw new AssertionError();
	}
}
