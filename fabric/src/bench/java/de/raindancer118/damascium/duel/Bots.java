package de.raindancer118.damascium.duel;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Players for {@link Host} that speak the protocol of Minecraft 1.21.1 and nothing else, like a client without any mods:
 * {@code java Bots.java <port> <count> <circle|fly> <blocks per tick> <view distance>}. A process of its own, so that nothing they need
 * counts for the
 * server. Listens to "go" and "measure" and reports once its input ends.
 */
public final class Bots {
	private static final int PROTOCOL = 767;
	private static final int LOGIN = 0;
	private static final int CONFIGURATION = 1;
	private static final int PLAY = 2;

	private static int port;
	private static int count;
	private static boolean isFlying;
	private static double speed;
	private static int view;
	private static volatile boolean going;
	private static volatile long measuredSince;
	private static volatile boolean ended;

	private final int index;
	private final Inflater inflater = new Inflater();
	private final byte[] head = new byte[64];
	private final Set<Long> chunks = new HashSet<>();
	private Thread thread;
	private volatile Socket socket;
	private DataOutputStream out;
	private boolean isCompressed;
	private int state = LOGIN;
	private double x;
	private double y;
	private double z;
	private double middleX;
	private double middleZ;
	private boolean isPlaced;
	private long steps;
	private long arrived;
	private double fullAfter = Double.NaN;
	private long bytes;
	private long received;
	private final List<Integer> missing = new ArrayList<>();
	private String failure;

	private Bots(int index) {
		this.index = index;
	}

	public static void main(String[] arguments) throws IOException, InterruptedException {
		port = Integer.parseInt(arguments[0]);
		count = Integer.parseInt(arguments[1]);
		isFlying = arguments[2].equals("fly");
		speed = Double.parseDouble(arguments[3]);
		view = Integer.parseInt(arguments[4]);
		var bots = new ArrayList<Bots>();
		for (int i = 0; i < count; i++) {
			var bot = new Bots(i);
			bots.add(bot);
			bot.thread = Thread.ofVirtual().start(bot::play);
			Thread.sleep(50);
		}
		new BufferedReader(new InputStreamReader(System.in)).lines().forEach(line -> {
			if (line.equals("go")) {
				going = true;
			} else if (line.equals("measure")) {
				bots.forEach(Bots::forget);
				measuredSince = System.nanoTime();
			}
		});
		ended = true;
		report(bots);
		for (var bot : bots) {
			bot.hangUp();
		}
	}

	private static void report(List<Bots> bots) {
		double seconds = (System.nanoTime() - measuredSince) / 1e9;
		long chunks = 0;
		long bytes = 0;
		double slowest = 0;
		var missing = new ArrayList<Integer>();
		for (var bot : bots) {
			synchronized (bot) {
				if (bot.failure != null) {
					System.out.println("FAILED bot " + bot.index + ": " + bot.failure);
				}
				chunks += bot.received;
				bytes += bot.bytes;
				missing.addAll(bot.missing);
				slowest = Double.isNaN(bot.fullAfter) ? Double.POSITIVE_INFINITY : Math.max(slowest, bot.fullAfter);
			}
		}
		Collections.sort(missing);
		System.out.printf(Locale.ROOT,
				"%.1f chunks/s, %.2f MB/s | of %d chunks around each are missing %.1f, p99 %d | all there %.2f s after arriving%n",
				chunks / seconds, bytes / seconds / 1e6, near(), missing.stream().mapToInt(Integer::intValue).average().orElse(0),
				missing.isEmpty() ? 0 : missing.get((int) (.99 * (missing.size() - 1))), slowest);
	}

	/** Reads on until the server hangs up too. What nobody read would come back to it as an error. */
	private void hangUp() throws IOException, InterruptedException {
		if (thread.isAlive()) {
			socket.shutdownOutput();
			thread.join(10_000);
		}
	}

	private synchronized void forget() {
		bytes = 0;
		received = 0;
		missing.clear();
	}

	private void play() {
		try (var socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
			this.socket = socket;
			socket.setTcpNoDelay(true);
			out = new DataOutputStream(socket.getOutputStream());
			var in = new DataInputStream(new BufferedInputStream(socket.getInputStream(), 1 << 16));
			var hello = body();
			writeNumber(hello.data, PROTOCOL);
			writeText(hello.data, "127.0.0.1");
			hello.data.writeShort(port);
			writeNumber(hello.data, 2);
			send(0x00, hello);
			var name = body();
			writeText(name.data, "Bot" + index);
			name.data.writeLong(118);
			name.data.writeLong(index);
			send(0x00, name);
			var frame = new byte[1 << 16];
			while (true) {
				int size = readNumber(in);
				if (frame.length < size) {
					frame = new byte[Math.max(size, 2 * frame.length)];
				}
				in.readFully(frame, 0, size);
				synchronized (this) {
					bytes += size + 3;
				}
				read(frame, size);
			}
		} catch (IOException | DataFormatException | RuntimeException problem) {
			synchronized (this) {
				if (!ended && failure == null) {
					failure = problem.toString();
				}
			}
		}
	}

	/** Large packets are only unpacked as far as their number and place go. */
	private void read(byte[] frame, int size) throws IOException, DataFormatException {
		var packet = ByteBuffer.wrap(frame, 0, size);
		if (isCompressed && readNumber(packet) != 0) {
			inflater.reset();
			inflater.setInput(frame, packet.position(), packet.remaining());
			packet = ByteBuffer.wrap(head, 0, inflater.inflate(head));
		}
		int id = readNumber(packet);
		switch (state) {
			case LOGIN -> login(id, packet);
			case CONFIGURATION -> configure(id, packet);
			default -> played(id, packet);
		}
	}

	private void login(int id, ByteBuffer packet) throws IOException {
		switch (id) {
			case 0x00 -> fail("not let in: " + text(packet));
			case 0x01 -> fail("the server wants accounts");
			case 0x02 -> {
				send(0x03, body());
				state = CONFIGURATION;
				var settings = body();
				writeText(settings.data, "en_us");
				// 127 stands for 128
				settings.data.writeByte(Math.clamp(view, 32, 127));
				writeNumber(settings.data, 0);
				settings.data.writeBoolean(true);
				settings.data.writeByte(127);
				writeNumber(settings.data, 1);
				settings.data.writeBoolean(false);
				settings.data.writeBoolean(true);
				send(0x00, settings);
			}
			case 0x03 -> isCompressed = readNumber(packet) >= 0;
			case 0x04 -> {
				// A question of some mod, and nobody here knows the answer
				var answer = body();
				writeNumber(answer.data, readNumber(packet));
				answer.data.writeBoolean(false);
				send(0x02, answer);
			}
			default -> {
			}
		}
	}

	private void configure(int id, ByteBuffer packet) throws IOException {
		switch (id) {
			case 0x02 -> fail("sent away: " + text(packet));
			case 0x03 -> {
				send(0x03, body());
				state = PLAY;
			}
			case 0x04 -> answer(0x04, packet, Long.BYTES);
			case 0x05 -> answer(0x05, packet, Integer.BYTES);
			case 0x0e -> {
				var none = body();
				writeNumber(none.data, 0);
				send(0x07, none);
			}
			default -> {
			}
		}
	}

	private void played(int id, ByteBuffer packet) throws IOException {
		switch (id) {
			case 0x0c -> {
				var faster = body();
				faster.data.writeFloat(64);
				send(0x08, faster);
			}
			case 0x1d -> fail("sent away: " + text(packet));
			case 0x21 -> {
				long chunk = packet.getLong();
				synchronized (this) {
					chunks.remove(chunk);
				}
			}
			case 0x26 -> answer(0x18, packet, Long.BYTES);
			case 0x27 -> {
				long chunk = chunk(packet.getInt(), packet.getInt());
				synchronized (this) {
					chunks.add(chunk);
					received++;
				}
			}
			case 0x2b -> Thread.ofVirtual().start(this::move);
			case 0x35 -> answer(0x27, packet, Integer.BYTES);
			case 0x40 -> placed(packet);
			default -> {
			}
		}
	}

	private void placed(ByteBuffer packet) throws IOException {
		double toX = packet.getDouble();
		double toY = packet.getDouble();
		double toZ = packet.getDouble();
		packet.getFloat();
		packet.getFloat();
		int relative = packet.get();
		synchronized (this) {
			x = (relative & 1) != 0 ? x + toX : toX;
			y = (relative & 2) != 0 ? y + toY : toY;
			z = (relative & 4) != 0 ? z + toZ : toZ;
			middleX = x;
			middleZ = z;
			isPlaced = true;
			if (!going) {
				arrived = System.nanoTime();
				fullAfter = Double.NaN;
			}
		}
		var accepted = body();
		writeNumber(accepted.data, readNumber(packet));
		send(0x00, accepted);
		sendPlace();
	}

	private void move() {
		try {
			long next = System.nanoTime();
			while (!ended && failure == null) {
				next += 50_000_000;
				Thread.sleep(Math.max(0, (next - System.nanoTime()) / 1_000_000));
				synchronized (this) {
					if (!isPlaced) {
						continue;
					}
					if (going) {
						step();
					}
					look();
				}
				if (going) {
					sendPlace();
				}
			}
		} catch (IOException | InterruptedException problem) {
			synchronized (this) {
				if (!ended && failure == null) {
					failure = "while moving: " + problem;
				}
			}
		}
	}

	private void step() {
		steps++;
		if (isFlying) {
			double way = 2 * Math.PI * index / count;
			x += speed * Math.cos(way);
			z += speed * Math.sin(way);
		} else {
			double turned = steps * speed / 2 + index;
			x = middleX + 2 * Math.cos(turned);
			z = middleZ + 2 * Math.sin(turned);
		}
	}

	/** Counts the chunks that should be there and are not. */
	private void look() {
		int radius = view - 1;
		int chunkX = (int) Math.floor(x) >> 4;
		int chunkZ = (int) Math.floor(z) >> 4;
		int gone = 0;
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				gone += dx * dx + dz * dz <= radius * radius && !chunks.contains(chunk(chunkX + dx, chunkZ + dz)) ? 1 : 0;
			}
		}
		missing.add(gone);
		if (gone == 0 && Double.isNaN(fullAfter)) {
			fullAfter = (System.nanoTime() - arrived) / 1e9;
		}
	}

	private static int near() {
		int radius = view - 1;
		int all = 0;
		for (int dx = -radius; dx <= radius; dx++) {
			for (int dz = -radius; dz <= radius; dz++) {
				all += dx * dx + dz * dz <= radius * radius ? 1 : 0;
			}
		}
		return all;
	}

	private void sendPlace() throws IOException {
		var place = body();
		synchronized (this) {
			place.data.writeDouble(x);
			place.data.writeDouble(y);
			place.data.writeDouble(z);
			place.data.writeFloat(steps * 7 % 360);
			place.data.writeFloat(0);
			place.data.writeBoolean(false);
		}
		send(0x1b, place);
	}

	private void answer(int id, ByteBuffer packet, int size) throws IOException {
		var same = body();
		for (int i = 0; i < size; i++) {
			same.data.writeByte(packet.get());
		}
		send(id, same);
	}

	private void fail(String reason) throws IOException {
		throw new IOException(reason);
	}

	private static long chunk(int x, int z) {
		return x & 0xFFFFFFFFL | (long) z << 32;
	}

	/** What a disconnect says, without caring how it is written. */
	private static String text(ByteBuffer packet) {
		var readable = new byte[packet.remaining()];
		packet.get(readable);
		return new String(readable, StandardCharsets.UTF_8).replaceAll("[^ -~]+", " ").trim();
	}

	private record Body(ByteArrayOutputStream bytes, DataOutputStream data) {}

	private static Body body() {
		var bytes = new ByteArrayOutputStream();
		return new Body(bytes, new DataOutputStream(bytes));
	}

	private void send(int id, Body body) throws IOException {
		var content = new ByteArrayOutputStream();
		if (isCompressed) {
			content.write(0);
		}
		content.write(id);
		body.bytes.writeTo(content);
		var frame = new ByteArrayOutputStream();
		writeNumber(new DataOutputStream(frame), content.size());
		content.writeTo(frame);
		synchronized (out) {
			out.write(frame.toByteArray());
		}
	}

	private static void writeText(DataOutputStream to, String text) throws IOException {
		var bytes = text.getBytes(StandardCharsets.UTF_8);
		writeNumber(to, bytes.length);
		to.write(bytes);
	}

	private static void writeNumber(DataOutputStream to, int number) throws IOException {
		while ((number & ~127) != 0) {
			to.writeByte(number & 127 | 128);
			number >>>= 7;
		}
		to.writeByte(number);
	}

	private static int readNumber(DataInputStream from) throws IOException {
		int number = 0;
		for (int shift = 0;; shift += 7) {
			int part = from.readByte();
			number |= (part & 127) << shift;
			if (part >= 0) {
				return number;
			}
		}
	}

	private static int readNumber(ByteBuffer from) {
		int number = 0;
		for (int shift = 0;; shift += 7) {
			int part = from.get();
			number |= (part & 127) << shift;
			if (part >= 0) {
				return number;
			}
		}
	}
}
