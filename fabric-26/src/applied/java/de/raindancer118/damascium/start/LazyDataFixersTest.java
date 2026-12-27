package de.raindancer118.damascium.start;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.mojang.datafixers.DSL.TypeReference;
import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.Dynamic;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.Set;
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

class LazyDataFixersTest {
	private static final TypeReference[] TYPES = {References.LEVEL, References.PLAYER, References.CHUNK, References.OPTIONS,
		References.STRUCTURE, References.ITEM_STACK, References.BLOCK_STATE};
	private static final String[] BLOCKS = {"minecraft:grass", "minecraft:stone", "minecraft:short_grass", "minecraft:wool",
		"minecraft:sign", "nobody:knows"};
	private static int today;
	private static boolean first, builtByTheStart;
	private static DataFixer data;

	/** The way Minecraft does it, without us. */
	@BeforeAll
	static void build() throws ReflectiveOperationException {
		var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
		bootstrapped.setAccessible(true);
		first = !bootstrapped.getBoolean(null);
		// In the order of Main
		SharedConstants.tryDetectVersion();
		DataFixers.optimize(Set.of(References.LEVEL)).join();
		Bootstrap.bootStrap();
		builtByTheStart = ((LazyDataFixer) DataFixers.getDataFixer()).isBuilt();
		today = SharedConstants.getCurrentVersion().dataVersion().version();
		data = Unwrapped.build(today);
	}

	private static CompoundTag random(Random random) {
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

	private static Tag update(DataFixer fixer, TypeReference type, CompoundTag input, int version) {
		return fixer.update(type, new Dynamic<Tag>(NbtOps.INSTANCE, input.copy()), version, today).getValue();
	}

	/** Says something only if no other test has started Minecraft before, in another order. */
	@Test
	void theStartBuildsNothing() {
		assumeTrue(first);
		assertFalse(builtByTheStart);
	}

	@Test
	void everythingBecomesTheSame() {
		var late = assertInstanceOf(LazyDataFixer.class, DataFixers.getDataFixer());
		var random = new Random(2);
		int changed = 0;
		for (int i = 0; i < 300; i++) {
			var input = random(random);
			var type = TYPES[random.nextInt(TYPES.length)];
			int version = random.nextInt(99, today);
			var expected = update(data, type, input, version);
			assertEquals(expected, update(late, type, input, version));
			changed += expected.equals(input) ? 0 : 1;
			var now = new Dynamic<Tag>(NbtOps.INSTANCE, input);
			assertSame(now, late.update(type, now, today + random.nextInt(2), today));
			assertSame(now, data.update(type, now, today + random.nextInt(2), today));
		}
		assertTrue(changed > 50, "only " + changed);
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
	}

	static Path world(Path folder, int version) throws Exception {
		Files.createDirectories(folder.resolve("DIM-1/region"));
		Files.createDirectories(folder.resolve("region"));
		Files.writeString(folder.resolve("region/r.0.0.mca"), "over");
		Files.writeString(folder.resolve("DIM-1/region/r.0.0.mca"), "under");
		var level = new CompoundTag();
		if (version != 0) {
			level.putInt("DataVersion", version);
		}
		level.putString("LevelName", "test");
		var root = new CompoundTag();
		root.put("Data", level);
		NbtIo.writeCompressed(root, folder.resolve("level.dat"));
		return folder;
	}
}
