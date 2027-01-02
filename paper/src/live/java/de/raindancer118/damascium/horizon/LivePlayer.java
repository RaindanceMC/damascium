package de.raindancer118.damascium.horizon;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;
import net.minecraft.SharedConstants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.VarInt;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.common.CommonPacketTypes;
import net.minecraft.network.protocol.common.ServerboundClientInformationPacket;
import net.minecraft.network.protocol.common.custom.BrandPayload;
import net.minecraft.network.protocol.configuration.ConfigurationPacketTypes;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.protocol.configuration.ServerboundFinishConfigurationPacket;
import net.minecraft.network.protocol.configuration.ServerboundSelectKnownPacks;
import net.minecraft.network.protocol.game.GamePacketTypes;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.handshake.ClientIntent;
import net.minecraft.network.protocol.handshake.ClientIntentionPacket;
import net.minecraft.network.protocol.handshake.HandshakeProtocols;
import net.minecraft.network.protocol.login.ConnectionOptionsPacket;
import net.minecraft.network.protocol.login.LoginPacketTypes;
import net.minecraft.network.protocol.login.LoginProtocols;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.network.protocol.login.ServerboundLoginAcknowledgedPacket;
import net.minecraft.server.level.ClientInformation;

/** A player who only speaks the protocol. */
final class LivePlayer implements AutoCloseable {
	private static final Map<Integer, PacketType<?>> LOGIN = names(LoginProtocols.CLIENTBOUND_TEMPLATE.details());
	private static final Map<Integer, PacketType<?>> CONFIGURATION = names(ConfigurationProtocols.CLIENTBOUND_TEMPLATE.details());
	private static final Map<Integer, PacketType<?>> GAME = names(GameProtocols.CLIENTBOUND_TEMPLATE.details());
	private static final Map<PacketType<?>, Integer> TO_SERVER = new ConcurrentHashMap<>();

	static {
		GameProtocols.SERVERBOUND_TEMPLATE.details().listPackets((type, number) -> TO_SERVER.put(type, number));
	}

	final List<String> brands = new CopyOnWriteArrayList<>();
	/** Channels that the server has sent anything on. */
	final List<String> channels = new CopyOnWriteArrayList<>();
	final Map<Long, TileMessage.Answer> answers = new ConcurrentHashMap<>();
	/** When each tile was answered for the last time. */
	final Map<Long, Long> answerTimes = new ConcurrentHashMap<>();
	volatile String end;
	volatile boolean isPlaying;
	volatile double x;
	volatile double z;

	private final String brand;
	private final Socket socket;
	private final OutputStream out;
	private Map<Integer, PacketType<?>> phase = LOGIN;
	/** Whether the server has said that it will, and whether both do by now. */
	private boolean compresses;
	private boolean isCompressed;

	LivePlayer(String name, String brand, int port) throws IOException {
		this.brand = brand;
		socket = new Socket(InetAddress.getLoopbackAddress(), port);
		out = socket.getOutputStream();
		send(HandshakeProtocols.SERVERBOUND,
				new ClientIntentionPacket(SharedConstants.getCurrentVersion().protocolVersion(), "127.0.0.1", port, ClientIntent.LOGIN));
		send(LoginProtocols.SERVERBOUND, new ServerboundHelloPacket(name, UUID.nameUUIDFromBytes(name.getBytes())));
		Thread.ofPlatform().daemon().name(name).start(this::listen);
	}

	private static Map<Integer, PacketType<?>> names(ProtocolInfo.Details all) {
		var names = new ConcurrentHashMap<Integer, PacketType<?>>();
		all.listPackets((type, number) -> names.put(number, type));
		return names;
	}

	private <T extends PacketListener> void send(ProtocolInfo<T> protocol, Packet<? super T> packet) throws IOException {
		var data = Unpooled.buffer();
		protocol.codec().encode(data, packet);
		send(data);
	}

	private synchronized void send(ByteBuf data) throws IOException {
		var frame = Unpooled.buffer();
		VarInt.write(frame, data.readableBytes() + (isCompressed ? 1 : 0));
		if (isCompressed) {
			// Small enough to go as it is
			VarInt.write(frame, 0);
		}
		frame.writeBytes(data);
		frame.readBytes(out, frame.readableBytes());
		out.flush();
	}

	private FriendlyByteBuf message(PacketType<?> type) {
		var data = new FriendlyByteBuf(Unpooled.buffer());
		data.writeVarInt(TO_SERVER.get(type));
		return data;
	}

	void ask(long... tiles) throws IOException {
		var versions = new int[tiles.length];
		for (int i = 0; i < tiles.length; i++) {
			versions[i] = answers.containsKey(tiles[i]) ? answers.get(tiles[i]).version() : 0;
		}
		var data = message(CommonPacketTypes.SERVERBOUND_CUSTOM_PAYLOAD);
		data.writeIdentifier(TileMessage.Question.TYPE.id());
		TileMessage.Question.CODEC.encode(data, new TileMessage.Question(net.minecraft.world.level.Level.OVERWORLD.identifier(), tiles, versions));
		send(data);
	}

	void askNonsense() throws IOException {
		var data = message(CommonPacketTypes.SERVERBOUND_CUSTOM_PAYLOAD);
		data.writeIdentifier(TileMessage.Question.TYPE.id());
		data.writeBytes(new byte[] {5, 1, 2, 3});
		send(data);
	}

	private void listen() {
		try (var in = new DataInputStream(new BufferedInputStream(socket.getInputStream()))) {
			while (true) {
				var data = new byte[number(in)];
				in.readFully(data);
				take(new FriendlyByteBuf(Unpooled.wrappedBuffer(data)));
			}
		} catch (IOException | DataFormatException | RuntimeException over) {
			if (end == null) {
				end = over.toString();
			}
			isPlaying = false;
		}
	}

	private static int number(DataInputStream in) throws IOException {
		int number = 0;
		for (int shift = 0;; shift += 7) {
			int next = in.readUnsignedByte();
			number |= (next & 127) << shift;
			if (next < 128) {
				return number;
			}
		}
	}

	private void take(FriendlyByteBuf frame) throws IOException, DataFormatException {
		int size = isCompressed ? frame.readVarInt() : 0;
		if (size > 0) {
			var packed = new byte[frame.readableBytes()];
			frame.readBytes(packed);
			var data = new byte[size];
			var inflater = new Inflater();
			inflater.setInput(packed);
			inflater.inflate(data);
			inflater.end();
			frame = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
		}
		var type = phase.get(frame.readVarInt());
		if (phase == LOGIN) {
			login(type, frame);
		} else if (type == CommonPacketTypes.CLIENTBOUND_CUSTOM_PAYLOAD) {
			payload(frame);
		} else if (type == CommonPacketTypes.CLIENTBOUND_DISCONNECT) {
			end = "thrown out: " + frame.toString(java.nio.charset.StandardCharsets.UTF_8);
		} else if (phase == CONFIGURATION) {
			configure(type, frame);
		} else {
			play(type, frame);
		}
	}

	private void login(PacketType<?> type, FriendlyByteBuf frame) throws IOException {
		if (type == LoginPacketTypes.CLIENTBOUND_SETUP_COMPRESSION) {
			compresses = frame.readVarInt() >= 0;
		} else if (type == LoginPacketTypes.CLIENTBOUND_APPLY_OPTIONS) {
			var data = Unpooled.buffer();
			LoginProtocols.SERVERBOUND_TEMPLATE.details().listPackets((known, number) -> {
				if (known == LoginPacketTypes.SERVERBOUND_OPTIONS_APPLIED) {
					VarInt.write(data, number);
				}
			});
			send(data);
			isCompressed |= ConnectionOptionsPacket.isCompression(frame.readByte());
		} else if (type == LoginPacketTypes.CLIENTBOUND_LOGIN_FINISHED) {
			send(LoginProtocols.SERVERBOUND, ServerboundLoginAcknowledgedPacket.INSTANCE);
			// Without encryption nothing has switched it on before
			isCompressed = compresses;
			phase = CONFIGURATION;
			// Paper only reads those and cannot write them
			var data = new FriendlyByteBuf(Unpooled.buffer());
			ConfigurationProtocols.SERVERBOUND_TEMPLATE.details().listPackets((known, number) -> {
				if (known == CommonPacketTypes.SERVERBOUND_CUSTOM_PAYLOAD) {
					data.writeVarInt(number);
				}
			});
			data.writeIdentifier(BrandPayload.TYPE.id());
			data.writeUtf(brand);
			send(data);
			send(ConfigurationProtocols.SERVERBOUND, new ServerboundClientInformationPacket(ClientInformation.createDefault()));
		} else {
			end = "login: " + type;
		}
	}

	private void configure(PacketType<?> type, FriendlyByteBuf frame) throws IOException {
		if (type == ConfigurationPacketTypes.CLIENTBOUND_SELECT_KNOWN_PACKS) {
			send(ConfigurationProtocols.SERVERBOUND, new ServerboundSelectKnownPacks(List.of()));
		} else if (type == CommonPacketTypes.CLIENTBOUND_KEEP_ALIVE) {
			send(ConfigurationProtocols.SERVERBOUND,
					new net.minecraft.network.protocol.common.ServerboundKeepAlivePacket(frame.readLong()));
		} else if (type == ConfigurationPacketTypes.CLIENTBOUND_FINISH_CONFIGURATION) {
			send(ConfigurationProtocols.SERVERBOUND, ServerboundFinishConfigurationPacket.INSTANCE);
			phase = GAME;
		}
	}

	private void play(PacketType<?> type, FriendlyByteBuf frame) throws IOException {
		if (type == CommonPacketTypes.CLIENTBOUND_KEEP_ALIVE) {
			var data = message(CommonPacketTypes.SERVERBOUND_KEEP_ALIVE);
			data.writeLong(frame.readLong());
			send(data);
		} else if (type == GamePacketTypes.CLIENTBOUND_PLAYER_POSITION) {
			var data = message(GamePacketTypes.SERVERBOUND_ACCEPT_TELEPORTATION);
			data.writeVarInt(frame.readVarInt());
			x = frame.readDouble();
			double y = frame.readDouble();
			z = frame.readDouble();
			// How fast, which is nobody's business here
			frame.skipBytes(3 * Double.BYTES);
			data.writeDouble(x).writeDouble(y).writeDouble(z).writeFloat(frame.readFloat()).writeFloat(frame.readFloat());
			send(data);
			isPlaying = true;
		} else if (type == GamePacketTypes.CLIENTBOUND_CHUNK_BATCH_FINISHED) {
			var data = message(GamePacketTypes.SERVERBOUND_CHUNK_BATCH_RECEIVED);
			data.writeFloat(20);
			send(data);
		}
	}

	private void payload(FriendlyByteBuf frame) {
		var channel = frame.readIdentifier();
		channels.add(channel.toString());
		if (channel.equals(BrandPayload.TYPE.id())) {
			brands.add(frame.readUtf());
		} else if (channel.equals(TileMessage.Answer.TYPE.id())) {
			var answer = TileMessage.Answer.CODEC.decode(frame);
			// Nothing new: what is here already still counts
			answers.merge(answer.tile(), answer, (known, next) -> next.columns() == null && next.version() == known.version() ? known : next);
			answerTimes.put(answer.tile(), System.nanoTime());
			received++;
		}
	}

	volatile int received;

	@Override
	public void close() throws IOException {
		end = "left";
		socket.close();
	}
}
