package de.raindancer118.damascium.horizon;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** What a player with Damascium and a server with Damascium tell each other about far terrain. */
public sealed interface TileMessage extends CustomPacketPayload {
	/**
	 * The player would like to have these tiles.
	 *
	 * @param world the dimension they are in
	 * @param versions what the player has of each, or 0
	 */
	record Question(ResourceLocation world, long[] tiles, int[] versions) implements TileMessage {
		static final Type<Question> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("damascium", "horizon_question"));
		static final StreamCodec<FriendlyByteBuf, Question> CODEC = StreamCodec.ofMember(Question::write, Question::read);
		static final int MOST = 32;

		private void write(FriendlyByteBuf to) {
			to.writeResourceLocation(world);
			to.writeVarInt(tiles.length);
			for (int i = 0; i < tiles.length; i++) {
				to.writeLong(tiles[i]).writeInt(versions[i]);
			}
		}

		private static Question read(FriendlyByteBuf from) {
			var world = from.readResourceLocation();
			int count = from.readVarInt();
			if (count < 0 || count > MOST) {
				throw new IllegalArgumentException("Nobody asks for " + count + " tiles at once");
			}
			var tiles = new long[count];
			var versions = new int[count];
			for (int i = 0; i < count; i++) {
				tiles[i] = from.readLong();
				versions[i] = from.readInt();
			}
			return new Question(world, tiles, versions);
		}

		@Override
		public Type<Question> type() {
			return TYPE;
		}
	}

	/**
	 * What the server has.
	 *
	 * @param version 0 if nobody has been there
	 * @param columns null if the player has it already, or if there is nothing
	 */
	record Answer(ResourceLocation world, long tile, int version, NamedTile columns) implements TileMessage {
		static final Type<Answer> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("damascium", "horizon_answer"));
		static final StreamCodec<FriendlyByteBuf, Answer> CODEC = StreamCodec.ofMember(Answer::write, Answer::read);

		private void write(FriendlyByteBuf to) {
			to.writeResourceLocation(world).writeLong(tile).writeInt(version);
			to.writeBoolean(columns != null);
			if (columns != null) {
				columns.write(to);
			}
		}

		private static Answer read(FriendlyByteBuf from) {
			return new Answer(from.readResourceLocation(), from.readLong(), from.readInt(),
					from.readBoolean() ? NamedTile.read(from) : null);
		}

		@Override
		public Type<Answer> type() {
			return TYPE;
		}
	}

	/** @return null if this is about something else */
	static StreamCodec<FriendlyByteBuf, ? extends TileMessage> codec(ResourceLocation id) {
		return id.equals(Question.TYPE.id()) ? Question.CODEC : id.equals(Answer.TYPE.id()) ? Answer.CODEC : null;
	}
}
