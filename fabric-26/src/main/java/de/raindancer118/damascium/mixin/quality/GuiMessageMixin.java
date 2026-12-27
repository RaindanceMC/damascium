package de.raindancer118.damascium.mixin.quality;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import de.raindancer118.damascium.helpers.ChatLines;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Remembers when a message came, and can say so in front of it. */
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

	@ModifyArg(
			method = "splitLines",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/client/gui/Font;)Ljava/util/List;"),
			index = 0)
	private FormattedText damascium$say(FormattedText text) {
		return ChatLines.dated(text, (GuiMessage) (Object) this);
	}
}
