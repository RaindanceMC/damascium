package de.raindancer118.damascium.mixin.quality;

import de.raindancer118.damascium.helpers.ChatLines;
import net.minecraft.client.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Remembers when a message came. */
@Mixin(GuiMessage.class)
abstract class GuiMessageMixin implements ChatLines.Dated {
	@Unique
	private long damascium$time = System.currentTimeMillis();

	@Override
	public long damascium$time() {
		return damascium$time;
	}

	@Override
	public void damascium$setTime(long time) {
		damascium$time = time;
	}
}
