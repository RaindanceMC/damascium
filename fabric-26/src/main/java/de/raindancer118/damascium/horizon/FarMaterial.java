package de.raindancer118.damascium.horizon;

import java.util.Set;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;

/** The numbers that shader packs know for what far terrain is made of. They are part of the public format of the packs. */
final class FarMaterial {
	private static final int UNKNOWN = 0;
	private static final int LEAVES = 1;
	private static final int STONE = 2;
	private static final int WOOD = 3;
	private static final int METAL = 4;
	private static final int DIRT = 5;
	private static final int LAVA = 6;
	private static final int DEEPSLATE = 7;
	private static final int SNOW = 8;
	private static final int SAND = 9;
	private static final int TERRACOTTA = 10;
	private static final int NETHER_STONE = 11;
	private static final int WATER = 12;
	private static final int GRASS = 13;
	private static final int GLOWING = 15;

	private static final Set<ResourceKey<BlockSoundSet>> DEEPSLATE_SOUNDS = Set.of(BlockSoundSets.DEEPSLATE,
			BlockSoundSets.DEEPSLATE_BRICKS,
			BlockSoundSets.DEEPSLATE_TILES, BlockSoundSets.POLISHED_DEEPSLATE);
	private static final Set<ResourceKey<BlockSoundSet>> METAL_SOUNDS = Set.of(BlockSoundSets.METAL, BlockSoundSets.COPPER,
			BlockSoundSets.NETHERITE_BLOCK);

	private FarMaterial() {}

	static int of(BlockState state) {
		if (state.getBlock() instanceof LiquidBlock) {
			return state.getFluidState().is(FluidTags.LAVA) ? LAVA : WATER;
		}
		if (state.getLightEmission() > 0) {
			return GLOWING;
		}
		if (state.is(BlockTags.LEAVES)) {
			return LEAVES;
		}
		if (state.is(Blocks.GRASS_BLOCK)) {
			return GRASS;
		}
		if (state.is(BlockTags.DIRT)) {
			return DIRT;
		}
		if (state.is(BlockTags.SAND)) {
			return SAND;
		}
		if (state.is(BlockTags.SNOW)) {
			return SNOW;
		}
		if (state.is(BlockTags.TERRACOTTA)) {
			return TERRACOTTA;
		}
		return state.is(BlockTags.BASE_STONE_NETHER) ? NETHER_STONE : bySound(state);
	}

	/** Other mods rarely add their blocks to tags for the look, but nearly always choose what they sound like. */
	private static int bySound(BlockState state) {
		var sound = state.getSounds().orElse(null);
		if (sound != null && DEEPSLATE_SOUNDS.contains(sound)) {
			return DEEPSLATE;
		}
		if (sound != null && METAL_SOUNDS.contains(sound)) {
			return METAL;
		}
		var instrument = state.instrument();
		return instrument == NoteBlockInstrument.BASEDRUM ? STONE : instrument == NoteBlockInstrument.BASS ? WOOD : UNKNOWN;
	}
}
