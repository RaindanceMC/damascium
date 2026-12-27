package de.raindancer118.damascium.horizon;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** A tile that everybody understands, whatever numbers their blocks have. */
record NamedTile(byte[] cells, List<String> looks, List<String> covers, List<String> biomes) {
	private static final int LONGEST_NAME = 1024;

	static NamedTile of(Columns columns, Registry<Biome> biomes) {
		var tile = TileFormat.of(columns, Covers::state);
		IntFunction<String> state = number -> BlockStateParser.serialize(Block.stateById(number));
		return new NamedTile(tile.cells(), names(tile.looks(), state), names(tile.covers(), state),
				names(tile.biomes(), number -> String.valueOf(biomes.getKey(biomes.byId(number)))));
	}

	private static List<String> names(int[] numbers, IntFunction<String> name) {
		return Arrays.stream(numbers).mapToObj(name).toList();
	}

	/** @throws RuntimeException if this was never a tile */
	Columns columns(Registry<Biome> registry) {
		var tile = new TileFormat(cells, numbers(looks, NamedTile::state), numbers(covers, NamedTile::state),
				numbers(biomes, biome -> registry.getId(registry.get(ResourceLocation.parse(biome)))));
		return tile.columns(TileKey.SIDE, Covers::number);
	}

	private static int[] numbers(List<String> names, ToIntFunction<String> number) {
		return names.stream().mapToInt(number).toArray();
	}

	/** Whatever a mod had there that is not here becomes stone. */
	private static int state(String name) {
		try {
			return Block.getId(BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), name, false).blockState());
		} catch (CommandSyntaxException gone) {
			return Block.getId(Blocks.STONE.defaultBlockState());
		}
	}

	/** @return another number for another tile, as good as always, and never 0 */
	int version() {
		int version = 31 * Arrays.hashCode(cells) + Objects.hash(looks, covers, biomes);
		return version == 0 ? 1 : version;
	}

	void write(FriendlyByteBuf to) {
		to.writeByteArray(cells);
		for (var names : List.of(looks, covers, biomes)) {
			to.writeVarInt(names.size());
			names.forEach(name -> to.writeUtf(name, LONGEST_NAME));
		}
	}

	static NamedTile read(FriendlyByteBuf from) {
		return new NamedTile(from.readByteArray(), readNames(from), readNames(from), readNames(from));
	}

	/** Does not believe the number of names before they are there. */
	private static List<String> readNames(FriendlyByteBuf from) {
		var names = new ArrayList<String>();
		for (int left = from.readVarInt(); left > 0; left--) {
			names.add(from.readUtf(LONGEST_NAME));
		}
		return names;
	}
}
