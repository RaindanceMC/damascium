package de.raindancer118.damascium.sharing;

import de.raindancer118.damascium.ForeignMixins;
import io.netty.buffer.Unpooled;
import java.io.Serializable;
import java.util.function.BiConsumer;
import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

/**
 * The blocks and biomes that a chunk had when it was sent. It holds on to the shared data and writes the bytes of the packet when the
 * connection needs them, instead of on the server thread. Within the same game most of these bytes are never kept. Theorem 2 of
 * docs/proof/sharing.md.
 */
public final class ChunkParcel {
	/** Only there to get the name of a method, which differs between the loaders. */
	private interface WriteMethod extends BiConsumer<LevelChunkSection, FriendlyByteBuf>, Serializable {}

	/** Like {@link WriteMethod}. */
	private interface SizeMethod extends ToIntFunction<LevelChunkSection>, Serializable {}

	/** Like {@link WriteMethod}. */
	private interface CopyMethod extends UnaryOperator<LevelChunkSection>, Serializable {}

	static final boolean IS_POSSIBLE = SharedContainer.class.isAssignableFrom(PalettedContainer.class)
			&& !ForeignMixins.isIn(ClientboundLevelChunkPacketData.class)
			&& Stream
					.of((WriteMethod) LevelChunkSection::write, (SizeMethod) LevelChunkSection::getSerializedSize,
							(CopyMethod) LevelChunkSection::copy)
					.noneMatch(method -> ForeignMixins.isChanged(LevelChunkSection.class, ForeignMixins.name(method)));

	private final LevelChunkSection[] sections;

	private ChunkParcel(LevelChunkSection[] sections) {
		this.sections = sections;
	}

	/** @return null if Minecraft has to write the bytes at once */
	public static ChunkParcel of(LevelChunk chunk) {
		return IS_POSSIBLE && chunk.getLevel() instanceof ServerLevel level && level.getServer().isSameThread() ? of(chunk.getSections())
				: null;
	}

	/** Only for the thread that writes blocks into these sections. */
	static ChunkParcel of(LevelChunkSection[] sections) {
		return new ChunkParcel(Stream.of(sections).map(LevelChunkSection::copy).toArray(LevelChunkSection[]::new));
	}

	/** @return how many bytes {@link #write} writes */
	public int size() {
		return Stream.of(sections).mapToInt(LevelChunkSection::getSerializedSize).sum();
	}

	public void write(FriendlyByteBuf out) {
		for (var section : sections) {
			section.write(out);
		}
	}

	public byte[] toBytes() {
		var bytes = new byte[size()];
		var out = new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes));
		out.writerIndex(0);
		write(out);
		return bytes;
	}
}
