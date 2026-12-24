package de.raindancer118.damascium.mixin.sending;

import de.raindancer118.damascium.sending.ConnectionSeats;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin implements ConnectionSeats.Seated {
	@Unique
	private int damascium$seat = ConnectionSeats.NEW;

	@Shadow
	public abstract boolean isAcceptingMessages();

	@Override
	public int damascium$seat() {
		return damascium$seat;
	}

	@Override
	public void damascium$sit(int seat) {
		damascium$seat = seat;
	}

	@Override
	public boolean damascium$isGone() {
		return !isAcceptingMessages();
	}
}
