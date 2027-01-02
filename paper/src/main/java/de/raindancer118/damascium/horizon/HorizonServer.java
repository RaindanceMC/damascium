package de.raindancer118.damascium.horizon;

import io.netty.buffer.Unpooled;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.LongSupplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Has far terrain for all players with Damascium on a server with Paper. Each world that somebody has asked for gets one {@link Land}. Only
 * for the thread of the server.
 */
public final class HorizonServer implements AutoCloseable {
	/** Players with Damascium ask every server that has this in its own name. */
	public static final String NAME = "Damascium";
	/** The channel that their questions come on. */
	public static final String QUESTIONS = TileMessage.Question.TYPE.id().toString();
	private static final long LAST_WAIT_MILLIS = TimeUnit.SECONDS.toMillis(30);

	/** What the owner of the server wants. */
	public interface Rules {
		/** @return in blocks, 0 for a world that nobody may see from far away */
		int reach(ServerLevel level);

		HiddenPlaces hidden(ServerLevel level);

		/** @return for each player, 0 for as many as possible */
		long bytesPerSecond();
	}

	private final Path folder;
	private final Rules rules;
	private final Map<ServerLevel, Land> lands = new HashMap<>();
	private final Map<UUID, Courier> couriers = new HashMap<>();
	private final ScheduledExecutorService alarms = Executors.newSingleThreadScheduledExecutor(work -> {
		var thread = new Thread(work, "Damascium courier");
		thread.setDaemon(true);
		return thread;
	});

	/** @param folder for all tiles */
	public HorizonServer(Path folder, Rules rules) {
		this.folder = folder;
		this.rules = rules;
	}

	/**
	 * @param message what came on {@link #QUESTIONS}
	 * @throws RuntimeException if that was no question
	 */
	public void ask(ServerPlayer player, byte[] message) {
		var question = TileMessage.Question.CODEC.decode(new FriendlyByteBuf(Unpooled.wrappedBuffer(message)));
		var level = player.level();
		int reach = rules.reach(level);
		if (reach <= 0 || level.dimensionType().hasCeiling() || !question.world().equals(level.dimension().identifier())) {
			return;
		}
		var land = lands.computeIfAbsent(level, any -> new Land(level, folder, rules.hidden(level), null));
		land.playerAsks(player.chunkPosition());
		var courier = couriers.computeIfAbsent(player.getUUID(), any -> courier(rules::bytesPerSecond));
		for (int i = 0; i < question.tiles().length; i++) {
			long tile = question.tiles()[i];
			int version = question.versions()[i];
			if (TileKey.level(tile) <= TileKey.HIGHEST_LEVEL && TileKey.distance(tile, player.getX(), player.getZ()) < reach) {
				courier.offer(done -> land.answer(tile, version, answer -> send(player, answer, done), () -> done.accept(0)));
			}
		}
	}

	private Courier courier(LongSupplier limit) {
		return new Courier(limit, System::nanoTime, (nanos, task) -> {
			if (!alarms.isShutdown()) {
				alarms.schedule(task, nanos, TimeUnit.NANOSECONDS);
			}
		});
	}

	/** A player who asks but never reads would fill up the memory, so an answer only counts as given once it is on its way. */
	private static void send(ServerPlayer player, TileMessage.Answer answer, IntConsumer done) {
		var bytes = new FriendlyByteBuf(Unpooled.buffer());
		TileMessage.Answer.CODEC.encode(bytes, answer);
		var data = new byte[bytes.readableBytes()];
		bytes.readBytes(data);
		player.connection.send(new ClientboundCustomPayloadPacket(new DiscardedPayload(answer.type().id(), data)),
				PacketSendListener.thenRun(() -> done.accept(data.length)));
	}

	public void playerLeft(UUID player) {
		var courier = couriers.remove(player);
		if (courier != null) {
			courier.clear();
		}
	}

	/** The rules have changed. Where other places are hidden now, all tiles are made anew, since coarse ones have a bit of everything. */
	public void rulesChanged() {
		couriers.values().forEach(Courier::clear);
		lands.replaceAll((level, land) -> land.hides(rules.hidden(level)) ? land : new Land(level, folder, rules.hidden(level), land.close()));
	}

	/** @return what there is to say about each world that somebody has asked for */
	public <T> Map<ServerLevel, T> describe(Function<Land, T> description) {
		var all = new HashMap<ServerLevel, T>();
		lands.forEach((level, land) -> all.put(level, description.apply(land)));
		return all;
	}

	/** Only returns when everything is on the disk. */
	public void close(ServerLevel level) {
		var land = lands.remove(level);
		if (land != null) {
			TileKeeper.await(land.close(), LAST_WAIT_MILLIS);
		}
	}

	@Override
	public void close() {
		alarms.shutdownNow();
		var ends = lands.values().stream().map(Land::close).toList();
		lands.clear();
		ends.forEach(end -> TileKeeper.await(end, LAST_WAIT_MILLIS));
	}
}
