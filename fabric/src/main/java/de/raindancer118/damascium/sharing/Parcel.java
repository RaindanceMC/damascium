package de.raindancer118.damascium.sharing;

import de.raindancer118.damascium.Foreign;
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

/** The blocks and biomes a chunk had when it was sent. They become bytes when somebody needs some. See docs/proof/sharing.md, theorem 2. */
public final class Parcel {
	private interface Writes<T> extends BiConsumer<T, FriendlyByteBuf>, Serializable {
	}

	private interface Measures<T> extends ToIntFunction<T>, Serializable {
	}

	static final boolean POSSIBLE = Shared.class.isAssignableFrom(PalettedContainer.class)
		&& Stream.of(ClientboundLevelChunkPacketData.class, PalettedContainer.Data.class, HashMapPalette.class, LinearPalette.class, SingleValuePalette.class, GlobalPalette.class).noneMatch(Foreign::isIn)
		&& Stream.of((Writes<LevelChunkSection>) LevelChunkSection::write, (Measures<LevelChunkSection>) LevelChunkSection::getSerializedSize)
			.noneMatch(method -> Foreign.isChanged(LevelChunkSection.class, Foreign.name(method)))
		&& Stream.of((Writes<PalettedContainer<?>>) PalettedContainer::write, (Measures<PalettedContainer<?>>) PalettedContainer::getSerializedSize)
			.noneMatch(method -> Foreign.isChanged(PalettedContainer.class, Foreign.name(method)));

	private final short[] counts;
	private final PalettedContainer.Data<BlockState>[] states;
	private final PalettedContainer.Data<Holder<Biome>>[] biomes;

	@SuppressWarnings("unchecked")
	private Parcel(int sections) {
		counts = new short[sections];
		states = new PalettedContainer.Data[sections];
		biomes = new PalettedContainer.Data[sections];
	}

	/** @return null if Minecraft has to write the bytes at once */
	public static Parcel of(LevelChunk chunk) {
		return POSSIBLE && chunk.getLevel() instanceof ServerLevel level && level.getServer().isSameThread() ? of(chunk.getSections()) : null;
	}

	/** Only for the thread that writes blocks into them. */
	@SuppressWarnings("unchecked")
	static Parcel of(LevelChunkSection[] sections) {
		var parcel = new Parcel(sections.length);
		for (int i = 0; i < sections.length; i++) {
			var section = sections[i];
			if (!(section.getBiomes() instanceof PalettedContainer<Holder<Biome>> places)) {
				return null;
			}
			parcel.counts[i] = section.nonEmptyBlockCount;
			parcel.states[i] = ((Shared<BlockState>) section.getStates()).damascium$share();
			parcel.biomes[i] = ((Shared<Holder<Biome>>) places).damascium$share();
		}
		return parcel;
	}

	public int size() {
		int size = 0;
		for (int i = 0; i < counts.length; i++) {
			size += Short.BYTES + states[i].getSerializedSize() + biomes[i].getSerializedSize();
		}
		return size;
	}

	public void write(FriendlyByteBuf out) {
		for (int i = 0; i < counts.length; i++) {
			out.writeShort(counts[i]);
			states[i].write(out);
			biomes[i].write(out);
		}
	}

	public byte[] bytes() {
		var bytes = new byte[size()];
		var out = new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes));
		out.writerIndex(0);
		write(out);
		return bytes;
	}
}
