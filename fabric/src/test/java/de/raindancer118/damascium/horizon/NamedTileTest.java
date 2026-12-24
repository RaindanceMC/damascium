package de.raindancer118.damascium.horizon;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.serialization.Lifecycle;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class NamedTileTest {
	private static final int SIDE = TileKey.SIDE;
	private static final ResourceLocation WORLD = ResourceLocation.withDefaultNamespace("overworld");

	private static Registry<Biome> biomes;
	/** The same ones with other numbers. */
	private static Registry<Biome> shuffled;

	private final Random random = new Random(41);

	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		biomes = biomes(false);
		shuffled = biomes(true);
	}

	private static Registry<Biome> biomes(boolean isReversed) {
		var all = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
		var elements = new ArrayList<>(VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).listElements().toList());
		(isReversed ? elements.reversed() : elements).forEach(biome -> all.register(biome.key(), biome.value(), RegistrationInfo.BUILT_IN));
		return all.freeze();
	}

	private Columns tile() {
		var states = new BlockState[] {Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.WATER.defaultBlockState(),
				Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP), Blocks.DEEPSLATE.defaultBlockState()};
		int snow = Covers.number(Block.getId(Blocks.SNOW.defaultBlockState()));
		var to = new Columns.Writer(SIDE);
		for (int column = 0; column < SIDE * SIDE; column++) {
			int top = 200 + random.nextInt(100);
			for (int i = random.nextInt(4); i > 0; i--) {
				int bottom = top - 1 - random.nextInt(30);
				boolean isClear = random.nextInt(5) == 0;
				int look = Block.getId(states[random.nextInt(states.length)]);
				to.add(Run.of(bottom, top, look, random.nextInt(8), random.nextInt(256), random.nextInt(3) == 0 ? snow : 0, isClear));
				top = bottom - random.nextInt(20);
			}
			to.endColumn(random.nextInt(9) == 0 ? Columns.UNKNOWN : random.nextInt(biomes.size()));
		}
		return to.finish();
	}

	private static FriendlyByteBuf bytes() {
		return new FriendlyByteBuf(Unpooled.buffer());
	}

	@Test
	void aTileStaysTheSameOnItsWay() {
		var tile = tile();
		var bytes = bytes();
		NamedTile.of(tile, biomes).write(bytes);
		assertEquals(tile, NamedTile.read(bytes).columns(biomes));
		assertEquals(0, bytes.readableBytes());
	}

	@Test
	void numbersMayDiffer() {
		var tile = tile();
		var there = NamedTile.of(tile, biomes).columns(shuffled);
		for (int column = 0; column < SIDE * SIDE; column++) {
			assertEquals(tile.isKnown(column), there.isKnown(column));
			if (tile.isKnown(column)) {
				assertEquals(biomes.getKey(biomes.byId(tile.biome(column))), shuffled.getKey(shuffled.byId(there.biome(column))));
			}
		}
		assertEquals(NamedTile.of(tile, biomes).version(), NamedTile.of(there, shuffled).version());
	}

	@Test
	void whatIsNotHereBecomesStone() {
		var to = new Columns.Writer(SIDE);
		for (int column = 0; column < SIDE * SIDE; column++) {
			to.add(Run.of(0, 9, Block.getId(Blocks.DIRT.defaultBlockState()), 0, 0, 0, false));
			to.endColumn(0);
		}
		var tile = NamedTile.of(to.finish(), biomes);
		assertEquals(List.of("minecraft:dirt"), tile.looks());
		var strange = new NamedTile(tile.cells(), List.of("othermod:mud[deep=true]"), List.of(), tile.biomes()).columns(biomes);
		assertEquals(Block.getId(Blocks.STONE.defaultBlockState()), Run.look(strange.run(0)));
	}

	@Test
	void otherTilesHaveOtherVersions() {
		var one = NamedTile.of(tile(), biomes);
		assertNotEquals(0, one.version());
		assertNotEquals(one.version(), NamedTile.of(tile(), biomes).version());
		var renamed = new NamedTile(one.cells(), one.looks().reversed(), one.covers(), one.biomes());
		assertNotEquals(one.version(), renamed.version());
	}

	@Test
	void messagesArrive() {
		var question = new TileMessage.Question(WORLD, new long[] {5, -7, Long.MIN_VALUE}, new int[] {0, 1, -9});
		var bytes = bytes();
		TileMessage.Question.CODEC.encode(bytes, question);
		var asked = TileMessage.Question.CODEC.decode(bytes);
		assertEquals(WORLD, asked.world());
		assertArrayEquals(question.tiles(), asked.tiles());
		assertArrayEquals(question.versions(), asked.versions());

		var tile = tile();
		TileMessage.Answer.CODEC.encode(bytes, new TileMessage.Answer(WORLD, 3, 4, NamedTile.of(tile, biomes)));
		var answer = TileMessage.Answer.CODEC.decode(bytes);
		assertEquals(3, answer.tile());
		assertEquals(4, answer.version());
		assertEquals(tile, answer.columns().columns(biomes));

		TileMessage.Answer.CODEC.encode(bytes, new TileMessage.Answer(WORLD, 3, 0, null));
		assertNull(TileMessage.Answer.CODEC.decode(bytes).columns());
		assertEquals(0, bytes.readableBytes());
	}

	@Test
	void nobodyGetsAwayWithHugeNumbers() {
		var many = bytes();
		many.writeResourceLocation(WORLD).writeVarInt(TileMessage.Question.MOST + 1);
		assertThrows(IllegalArgumentException.class, () -> TileMessage.Question.CODEC.decode(many));
		var names = bytes();
		names.writeByteArray(new byte[1]).writeVarInt(Integer.MAX_VALUE);
		assertThrows(IndexOutOfBoundsException.class, () -> NamedTile.read(names));
	}
}
