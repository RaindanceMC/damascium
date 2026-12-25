package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.shaders.Ids;
import de.raindancer118.damascium.shaders.Warnings;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class PackIdsTest {
	private static final TagKey<Block> SHINY = TagKey.create(Registries.BLOCK, ResourceLocation.parse("damascium:shiny"));

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@AfterEach
	void tidyUp() {
		BuiltInRegistries.BLOCK.bindTags(Map.of());
	}

	/** Another server may put other blocks into a tag. */
	@Test
	void tagsAreAskedAgain() throws ReflectiveOperationException {
		tag(Blocks.GOLD_BLOCK);
		var names = names("block.7=%damascium:shiny\nblock.8=stone");
		assertEquals(7, number(names, Blocks.GOLD_BLOCK));
		assertFalse(names.refresh());

		tag(Blocks.IRON_BLOCK);
		assertTrue(names.refresh());
		assertEquals(-1, number(names, Blocks.GOLD_BLOCK));
		assertEquals(7, number(names, Blocks.IRON_BLOCK));
		assertEquals(8, number(names, Blocks.STONE));
		assertFalse(names.refresh());
	}

	/** Everything would be built again for nothing. */
	@Test
	void sameTagsChangeNothing() throws ReflectiveOperationException {
		tag(Blocks.GOLD_BLOCK);
		var names = names("block.7=%damascium:shiny");
		tag(Blocks.GOLD_BLOCK);
		assertFalse(names.refresh());
	}

	/** Most options of a pack have nothing to do with its blocks, then the meshes can stay. */
	@Test
	void sameNumbersAreFoundOut() throws ReflectiveOperationException {
		var names = names("block.7=stone dirt\nlayer.cutout=glass");
		assertTrue(names.isSameForBlocks(names("block.7=dirt stone\nlayer.cutout=glass")));
		assertFalse(names.isSameForBlocks(names("block.7=stone\nlayer.cutout=glass")));
		assertFalse(names.isSameForBlocks(names("block.7=stone dirt")));
	}

	private static void tag(Block block) {
		BuiltInRegistries.BLOCK.bindTags(Map.of(SHINY, List.of(BuiltInRegistries.BLOCK.wrapAsHolder(block))));
	}

	private static int number(PackIds names, Block block) {
		return names.block(block.defaultBlockState());
	}

	private static PackIds names(String blocks) throws ReflectiveOperationException {
		var ids = Ids.class.getDeclaredConstructor(String.class, String.class, String.class, Warnings.class);
		ids.setAccessible(true);
		return new PackIds(ids.newInstance(blocks, null, null, null));
	}
}
