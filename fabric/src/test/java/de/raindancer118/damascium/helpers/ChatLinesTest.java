package de.raindancer118.damascium.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZoneId;
import net.minecraft.client.GuiMessage;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

class ChatLinesTest {
	@Test
	void linesArriveNoMatterHowLongPicturesTake() {
		double one = ChatLines.closer(2, 0.05);
		double two = ChatLines.closer(ChatLines.closer(2, 0.02), 0.03);
		assertEquals(one, two, 1e-9);
		assertTrue(one > 0 && one < 2);
		assertEquals(0, ChatLines.closer(3, 0.5));
	}

	@Test
	void aLineAppearsWhileItComesUp() {
		assertEquals(0, ChatLines.opacity(0, 1));
		assertEquals(0.5, ChatLines.opacity(0, 0.5));
		assertEquals(1, ChatLines.opacity(1, 0.5));
		assertEquals(0, ChatLines.opacity(0, 3));
		assertEquals(1, ChatLines.opacity(3, 3));
	}

	@Test
	void aTimeStandsInFrontAndTheTextStaysTheSame() {
		var zone = ZoneId.of("Europe/Berlin");
		assertEquals("15:07", ChatLines.time(1_766_671_623_000L, 1, zone));
		assertEquals("15:07:03", ChatLines.time(1_766_671_623_000L, 2, zone));
		var text = Component.literal("Hello").withColor(0xFF0000);
		var dated = ChatLines.dated(text, "15:07");
		assertEquals("15:07 Hello", dated.getString());
		assertEquals(text, dated.getSiblings().get(1));
	}

	/** Our mixin puts a clock into them. */
	@Test
	void messagesKnowWhenTheyCame() {
		long before = System.currentTimeMillis();
		var message = (ChatLines.Dated) (Object) new GuiMessage(3, Component.literal("Hello"), null, null);
		assertTrue(message.damascium$time() >= before);
		message.damascium$setTime(5);
		assertEquals(5, message.damascium$time());
		assertEquals(new GuiMessage(3, Component.literal("Hello"), null, null), message);
	}
}
