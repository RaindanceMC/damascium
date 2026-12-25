package de.raindancer118.damascium.helpers;

import de.raindancer118.damascium.Settings;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;

/** New lines of the chat push the others up softly instead of all at once, and each message can tell when it came. */
public final class ChatLines {
	/** Remembers when a message came, in milliseconds. Minecraft only counts ticks, which are not always as long. */
	public interface Dated {
		long damascium$time();

		void damascium$setTime(long time);
	}

	private static final DateTimeFormatter MINUTES = DateTimeFormatter.ofPattern("HH:mm");
	private static final DateTimeFormatter SECONDS = DateTimeFormatter.ofPattern("HH:mm:ss");
	private static final int TIME_COLOR = 0x9A9A9A;
	/** After this time two thirds of the way are done. */
	private static final double PACE_SECONDS = 0.065;
	/** Whoever sends a whole page at once would make everything fly. */
	private static final double MOST_LINES = 3;
	private static final double CLOSE = 0.02;

	/** By how many lines all of them are still lower than where they belong. */
	private static double lower;
	private static long last;

	private ChatLines() {}

	/** So many lines have come in below the others. */
	public static void add(int count) {
		if (Settings.get().chatSlide) {
			if (lower == 0) {
				last = System.nanoTime();
			}
			lower = Math.min(lower + count, MOST_LINES);
		}
	}

	/** Everything was made anew, nothing of it has just come in. */
	public static void rest() {
		lower = 0;
	}

	/**
	 * To be called once in each picture.
	 *
	 * @return by how many lines everything is lower
	 */
	public static float next() {
		if (lower == 0) {
			return 0;
		}
		long now = System.nanoTime();
		lower = closer(lower, (now - last) / 1e9);
		last = now;
		return (float) lower;
	}

	static double closer(double lines, double seconds) {
		double left = lines * Math.exp(-seconds / PACE_SECONDS);
		return left < CLOSE ? 0 : left;
	}

	public static boolean isMoving() {
		return lower > 0;
	}

	/** @param index of a line, 0 for the newest */
	public static double opacity(int index) {
		return opacity(index, lower);
	}

	/** A line appears on the way from below the chat to its lowest place. */
	static double opacity(int index, double lower) {
		return Math.clamp(1 + index - lower, 0, 1);
	}

	public static FormattedText dated(FormattedText text, GuiMessage message) {
		int kind = Settings.get().chatTimes;
		return kind == 0 || !(text instanceof Component content) ? text
				: dated(content, time(((Dated) (Object) message).damascium$time(), kind, ZoneId.systemDefault()));
	}

	static Component dated(Component text, String time) {
		return Component.empty().append(Component.literal(time + " ").withColor(TIME_COLOR)).append(text);
	}

	/** @param kind 1 for minutes, 2 for seconds as well */
	static String time(long millis, int kind, ZoneId zone) {
		return (kind == 2 ? SECONDS : MINUTES).format(Instant.ofEpochMilli(millis).atZone(zone));
	}

	/** Has to be called when lines have to look different from now on. */
	public static void renew() {
		var gui = Minecraft.getInstance().gui;
		if (gui != null) {
			gui.getChat().rescaleChat();
		}
	}
}
