package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

class MessageTimeTest {
	private static GuiMessage message() {
		return new GuiMessage(3, Component.literal("Hello"), null, GuiMessageSource.PLAYER, null);
	}

	/** Our mixin puts a clock into them. */
	@Test
	void messagesKnowWhenTheyCame() {
		long before = System.currentTimeMillis();
		var message = (ChatLines.Dated) (Object) message();
		assertTrue(message.damascium$time() >= before);
		message.damascium$setTime(5);
		assertEquals(5, message.damascium$time());
		assertEquals(message(), message);
	}
}
