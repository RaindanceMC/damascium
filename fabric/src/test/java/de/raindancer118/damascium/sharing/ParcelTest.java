package de.raindancer118.damascium.sharing;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import com.mojang.serialization.Lifecycle;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ParcelTest {
	private static Registry<Biome> biomes;

	@BeforeAll
	static void minecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		biomes = biomes();
	}

	/** Client and server have lists of their own. */
	private static Registry<Biome> biomes() {
		var all = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
		VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).listElements().forEach(biome -> all.register(biome.key(), biome.value(), RegistrationInfo.BUILT_IN));
		return all.freeze();
	}

	private static LevelChunkSection[] chunk(Random random) {
		var sections = new LevelChunkSection[24];
		for (int i = 0; i < sections.length; i++) {
			sections[i] = new LevelChunkSection(biomes);
			change(random, sections[i], new int[] {0, 0, 1, 40, 3_000}[random.nextInt(5)]);
			var places = (PalettedContainer<Holder<Biome>>) sections[i].getBiomes();
			int kinds = 1 + random.nextInt(20);
			for (int place = 0; place < 64 && random.nextInt(4) > 0; place++) {
				places.set(place & 3, place >> 4, place >> 2 & 3, biomes.getHolder(random.nextInt(kinds)).orElseThrow());
			}
		}
		return sections;
	}

	private static void change(Random random, LevelChunkSection section, int times) {
		int kinds = new int[] {3, 12, 100, 20_000}[random.nextInt(4)];
		for (int i = 0; i < times; i++) {
			section.setBlockState(random.nextInt(16), random.nextInt(16), random.nextInt(16), Block.BLOCK_STATE_REGISTRY.byId(random.nextInt(kinds)));
		}
	}

	private static byte[] bytes(LevelChunkSection[] sections) {
		var bytes = new FriendlyByteBuf(Unpooled.buffer());
		for (var section : sections) {
			section.write(bytes);
		}
		return bytes(bytes);
	}

	private static byte[] bytes(FriendlyByteBuf buffer) {
		var bytes = new byte[buffer.readableBytes()];
		buffer.getBytes(0, bytes);
		return bytes;
	}

	@Test
	void hasTheBytesOfThatMoment() {
		var random = new Random(30);
		for (int round = 0; round < 200; round++) {
			var sections = chunk(random);
			var expected = bytes(sections);
			var parcel = Parcel.of(sections);
			for (var section : sections) {
				change(random, section, random.nextInt(3) * 20);
			}
			assertEquals(expected.length, parcel.size());
			assertArrayEquals(expected, parcel.bytes());
			var out = new FriendlyByteBuf(Unpooled.buffer());
			parcel.write(out);
			assertArrayEquals(expected, bytes(out));
		}
	}

	@Test
	void isUsed() {
		assertTrue(Parcel.POSSIBLE);
	}
}
