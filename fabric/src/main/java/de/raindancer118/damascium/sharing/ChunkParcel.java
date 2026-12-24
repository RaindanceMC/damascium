package de.raindancer118.damascium.sharing;

import de.raindancer118.damascium.ForeignMixins;
import io.netty.buffer.Unpooled;
import java.io.Serializable;
import java.util.function.BiConsumer;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.GlobalPalette;
import net.minecraft.world.level.chunk.HashMapPalette;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.LinearPalette;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.SingleValuePalette;

/**
 * The blocks and biomes that a chunk had when it was sent. It holds on to the shared data and writes the bytes of the packet when the
 * connection needs them, instead of on the server thread. Within the same game most of these bytes are never kept. Theorem 2 of
 * docs/proof/sharing.md.
 */
public final class ChunkParcel {
	/** Only there to get the name of a method, which differs between the loaders. */
	private interface WriteMethod<T> extends BiConsumer<T, FriendlyByteBuf>, Serializable {}

	/** Like {@link WriteMethod}. */
	private interface SizeMethod<T> extends ToIntFunction<T>, Serializable {}

	static final boolean IS_POSSIBLE = SharedContainer.class.isAssignableFrom(PalettedContainer.class)
			&& Stream.of(ClientboundLevelChunkPacketData.class, PalettedContainer.Data.class, HashMapPalette.class, LinearPalette.class,
					SingleValuePalette.class, GlobalPalette.class).noneMatch(ForeignMixins::isIn)
			&& Stream
					.of((WriteMethod<LevelChunkSection>) LevelChunkSection::write,
							(SizeMethod<LevelChunkSection>) LevelChunkSection::getSerializedSize)
					.noneMatch(method -> ForeignMixins.isChanged(LevelChunkSection.class, ForeignMixins.name(method)))
			&& Stream
					.of((WriteMethod<PalettedContainer<?>>) PalettedContainer::write,
							(SizeMethod<PalettedContainer<?>>) PalettedContainer::getSerializedSize)
					.noneMatch(method -> ForeignMixins.isChanged(PalettedContainer.class, ForeignMixins.name(method)));

	/** All three by section: the number of blocks that are not air, the blocks and the biomes. */
	private final short[] blockCounts;
	private final PalettedContainer.Data<BlockState>[] states;
	private final PalettedContainer.Data<Holder<Biome>>[] biomes;

	@SuppressWarnings("unchecked")
	private ChunkParcel(int sections) {
		blockCounts = new short[sections];
		states = new PalettedContainer.Data[sections];
		biomes = new PalettedContainer.Data[sections];
	}

	/** @return null if Minecraft has to write the bytes at once */
	public static ChunkParcel of(LevelChunk chunk) {
		return IS_POSSIBLE && chunk.getLevel() instanceof ServerLevel level && level.getServer().isSameThread() ? of(chunk.getSections())
				: null;
	}

	/** Only for the thread that writes blocks into these sections. */
	@SuppressWarnings("unchecked")
	static ChunkParcel of(LevelChunkSection[] sections) {
		var parcel = new ChunkParcel(sections.length);
		for (int i = 0; i < sections.length; i++) {
			var section = sections[i];
			if (!(section.getBiomes() instanceof PalettedContainer<Holder<Biome>> biomes)) {
				return null;
			}
			parcel.blockCounts[i] = section.nonEmptyBlockCount;
			parcel.states[i] = ((SharedContainer<BlockState>) section.getStates()).damascium$share();
			parcel.biomes[i] = ((SharedContainer<Holder<Biome>>) biomes).damascium$share();
		}
		return parcel;
	}

	/** @return how many bytes {@link #write} writes */
	public int size() {
		int size = 0;
		for (int i = 0; i < blockCounts.length; i++) {
			size += Short.BYTES + states[i].getSerializedSize() + biomes[i].getSerializedSize();
		}
		return size;
	}

	public void write(FriendlyByteBuf out) {
		for (int i = 0; i < blockCounts.length; i++) {
			out.writeShort(blockCounts[i]);
			states[i].write(out);
			biomes[i].write(out);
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
