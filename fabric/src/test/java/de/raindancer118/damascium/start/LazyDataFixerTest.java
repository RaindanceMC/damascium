package de.raindancer118.damascium.start;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.datafixers.DSL.TypeReference;
import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.DataFixerBuilder;
import com.mojang.serialization.Dynamic;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LazyDataFixerTest {
	private static final TypeReference[] TYPES = {References.LEVEL, References.PLAYER, References.CHUNK, References.OPTIONS,
		References.STRUCTURE, References.ITEM_STACK, References.BLOCK_STATE};
	private static final String[] BLOCKS = {"minecraft:grass", "minecraft:stone", "minecraft:short_grass", "minecraft:wool",
		"minecraft:sign", "nobody:knows"};
	private static int today;

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		today = SharedConstants.getCurrentVersion().getDataVersion().getVersion();
	}

	private static DataFixerBuilder.Result build() {
		return DataFixers.createFixerUpper();
	}

	private static CompoundTag data(Random random) {
		var tag = new CompoundTag();
		tag.putString("Name", BLOCKS[random.nextInt(BLOCKS.length)]);
		tag.putString("id", BLOCKS[random.nextInt(BLOCKS.length)]);
		tag.putByte("Count", (byte) random.nextInt(64));
		tag.putInt("GameType", random.nextInt(4));
		tag.putString("lang", "en_US");
		var inner = new CompoundTag();
		inner.putString("snowy", random.nextBoolean() ? "true" : "false");
		tag.put("Properties", inner);
		return tag;
	}

	@Test
	void nothingIsBuiltForDataOfToday() {
		var late = new LazyDataFixer(() -> {
			throw new AssertionError("built for nothing");
		});
		var real = DataFixers.getDataFixer();
		var random = new Random(1);
		for (int i = 0; i < 1000; i++) {
			var input = new Dynamic<Tag>(NbtOps.INSTANCE, data(random));
			int version = today + random.nextInt(3);
			for (var type : TYPES) {
				assertSame(input, late.update(type, input, version, today));
				assertSame(input, real.update(type, input, version, today));
			}
		}
		assertFalse(late.isBuilt());
	}

	@Test
	void olderDataBecomesTheSame() {
		var times = new AtomicInteger();
		var late = new LazyDataFixer(() -> {
			times.incrementAndGet();
			return build();
		});
		var real = DataFixers.getDataFixer();
		var random = new Random(2);
		int changed = 0;
		for (int i = 0; i < 300; i++) {
			var input = data(random);
			var type = TYPES[random.nextInt(TYPES.length)];
			int version = random.nextInt(99, today);
			var expected = update(real, type, input, version);
			assertEquals(expected, update(late, type, input, version));
			changed += expected.equals(input) ? 0 : 1;
		}
		assertEquals(1, times.get());
		assertTrue(changed > 50);
	}

	private static Tag update(DataFixer fixer, TypeReference type, CompoundTag input, int version) {
		return fixer.update(type, new Dynamic<Tag>(NbtOps.INSTANCE, input.copy()), version, today).getValue();
	}

	@Test
	void olderWorldsAreNoticed(@TempDir Path folder) throws Exception {
		var source = LevelStorageSource.createDefault(folder);
		assertFalse(OldWorlds.hasOldWorld(source));
		world(folder.resolve("new"), today);
		Files.createDirectories(folder.resolve("empty"));
		Files.createDirectories(folder.resolve("broken"));
		Files.writeString(folder.resolve("broken/level.dat"), "no world");
		assertFalse(OldWorlds.hasOldWorld(source));
		world(folder.resolve("old"), today - 1);
		assertTrue(OldWorlds.hasOldWorld(source));
		world(folder.resolve("old"), today + 1);
		assertFalse(OldWorlds.hasOldWorld(source));
		// From before there were numbers
		world(folder.resolve("ancient"), 0);
		assertTrue(OldWorlds.hasOldWorld(source));
		assertNotEquals(0, today);
	}

	private static void world(Path folder, int version) throws Exception {
		Files.createDirectories(folder);
		var data = new CompoundTag();
		if (version != 0) {
			data.putInt("DataVersion", version);
		}
		data.putString("LevelName", "test");
		var root = new CompoundTag();
		root.put("Data", data);
		NbtIo.writeCompressed(root, folder.resolve("level.dat"));
	}
}
