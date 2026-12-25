package de.raindancer118.damascium.shading;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.raindancer118.damascium.shaders.PackProperties;
import de.raindancer118.damascium.shaders.TextureFormat;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class VoxelKindsTest {
	private static final int UNNAMED = -1;

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static int kind(BlockState state, int name) {
		return VoxelKinds.kind(state, name, any -> 0xFF8000);
	}

	@Test
	void onlyWholeBlocksAreWalls() {
		assertEquals(VoxelKinds.AIR, kind(Blocks.AIR.defaultBlockState(), UNNAMED));
		assertEquals(VoxelKinds.AIR, kind(Blocks.SHORT_GRASS.defaultBlockState(), 1));
		assertEquals(VoxelKinds.WALL, kind(Blocks.STONE.defaultBlockState(), UNNAMED));
		assertEquals(VoxelKinds.WALL, kind(Blocks.IRON_BLOCK.defaultBlockState(), 20));
		assertEquals(VoxelKinds.PART, kind(Blocks.OAK_STAIRS.defaultBlockState(), UNNAMED));
		assertEquals(VoxelKinds.CLEAR, kind(Blocks.GLASS.defaultBlockState(), 6));
		assertEquals(VoxelKinds.WATER, kind(Blocks.WATER.defaultBlockState(), 5));
		assertEquals(VoxelKinds.LEAVES, kind(Blocks.OAK_LEAVES.defaultBlockState(), 3));
	}

	/** The pack knows what color its own numbers have. */
	@Test
	void largeNumbersOfThePackStay() {
		assertEquals(211 | 5 << 12, kind(Blocks.SOUL_TORCH.defaultBlockState(), 211));
		assertEquals(3406, kind(Blocks.RED_STAINED_GLASS.defaultBlockState(), 3406));
	}

	@Test
	void lampsThatAreOffAreOnlyBlocks() {
		assertEquals(VoxelKinds.WALL, kind(Blocks.RESPAWN_ANCHOR.defaultBlockState(), 411));
		assertEquals(411 | 7 << 12, kind(Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE, 4), 411));
	}

	/** Lamps of other mods. The color is that of their texture, and how bright it is comes from the light that they give. */
	@Test
	void unnamedLightsHaveAColorOfTheirOwn() {
		assertEquals(VoxelKinds.LIGHT | 31 << 10 | 16 << 5, kind(Blocks.GLOWSTONE.defaultBlockState(), UNNAMED));
		assertEquals(VoxelKinds.LIGHT | 31 << 10 | 16 << 5, kind(Blocks.GLOWSTONE.defaultBlockState(), 10));
		int dim = kind(Blocks.BREWING_STAND.defaultBlockState(), UNNAMED);
		assertTrue((dim & VoxelKinds.LIGHT) != 0 && (dim >> 10 & 31) < 8, Integer.toHexString(dim));
	}

	/** The bits are those of the eight parts of a block: 1 for the larger x, 2 for the larger y, 4 for the larger z. */
	@Test
	void raysKnowWhichPartsAreFilled() {
		assertEquals(0xFF, VoxelLooks.parts(Blocks.STONE.defaultBlockState()));
		assertEquals(0b00110011, VoxelLooks.parts(Blocks.OAK_SLAB.defaultBlockState()));
		assertEquals(4 + 2, Integer.bitCount(VoxelLooks.parts(Blocks.OAK_STAIRS.defaultBlockState())));
		assertEquals(0, VoxelLooks.parts(Blocks.TORCH.defaultBlockState()));
	}

	/** Each place in the world always has the same place in the volume, and neighbours stay neighbours. */
	@Test
	void theVolumeRepeats() {
		assertEquals(0, VoxelVolume.slot(0, 8));
		assertEquals(7, VoxelVolume.slot(-1, 8));
		assertEquals(3, VoxelVolume.slot(-5, 8));
		assertEquals(1, VoxelVolume.slot(9, 8));
		assertEquals(-4, VoxelVolume.first(3.0, 8));
		assertEquals(-3, VoxelVolume.first(9.0, 8));
		assertEquals(-5, VoxelVolume.first(-9.0, 8));
	}

	@Test
	void imagesKnowHowLargeTheyAre() {
		var volume = new PackProperties.Image("glow", null, 3, TextureFormat.R11F_G11F_B10F, null, false, false, 128, 64, 128);
		assertEquals(4L * 128 * 64 * 128, Textures.bytes(volume, 1920, 1080));
		var half = new PackProperties.Image("rays", null, 2, TextureFormat.RGBA16F, null, false, true, 0.5F, 0.5F, 1);
		assertEquals(8L * 960 * 540, Textures.bytes(half, 1920, 1080));
	}
}
