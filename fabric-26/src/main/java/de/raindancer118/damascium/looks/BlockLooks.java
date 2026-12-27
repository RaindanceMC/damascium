package de.raindancer118.damascium.looks;

import de.raindancer118.damascium.Game;
import de.raindancer118.damascium.Settings;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FlowerBedBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.WoolCarpetBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Which blocks have another shape at the moment. The models of the resource packs are kept, and those that the settings ask for are made of
 * them, for all blocks at once whenever something changes.
 */
public final class BlockLooks {
	/** One of {@link Settings#cropShape}. */
	private static final int SOLID = 2;

	/** What the settings ask for. */
	private record Wish(boolean leaves, int crops, boolean petals, boolean wool, boolean signs) {
		static final Wish NOTHING = new Wish(false, 0, false, false, false);

		static Wish of(Settings settings) {
			return new Wish(settings.bushyLeaves, settings.cropShape, settings.fullPetals, settings.fluffyWool, settings.redstoneSigns);
		}

		boolean needsSprites() {
			return leaves || wool;
		}
	}

	/** As the resource packs have them. */
	private static Map<BlockState, BlockStateModel> plain = Map.of();
	private static Wish shown = Wish.NOTHING;
	/** Written on a thread that loads resources. */
	private static volatile boolean hasSprites;
	/** Leaves with sheets that nobody can see from inside a tree. */
	private static volatile Set<BlockStateModel> bushy = Collections.emptySet();

	private BlockLooks() {}

	/** Has to be asked each time the textures are put together. */
	public static boolean needsSprites() {
		hasSprites = Wish.of(Settings.get()).needsSprites();
		return hasSprites;
	}

	/**
	 * @param models of all states, as loaded
	 * @return those to be drawn, the same map if nothing is changed
	 */
	public static Map<BlockState, BlockStateModel> dress(Map<BlockState, BlockStateModel> models) {
		plain = models;
		shown = Wish.of(Settings.get());
		bushy = Collections.emptySet();
		if (shown.equals(Wish.NOTHING)) {
			return models;
		}
		return new Wardrobe(shown).dress(models);
	}

	/** After a change of the settings. */
	public static void update() {
		var wish = Wish.of(Settings.get());
		var game = Minecraft.getInstance();
		if (wish.equals(shown)) {
			return;
		}
		if (wish.needsSprites() && !hasSprites) {
			game.reloadResourcePacks();
			return;
		}
		Game.replaceModels(game, dress(plain));
		Game.rebuild(game);
	}

	/** @return the model of the resource packs, whatever is drawn instead */
	public static BlockStateModel plain(BlockState state, BlockStateModel drawn) {
		return plain.getOrDefault(state, drawn);
	}

	/** @return whether a block without holes has got some */
	public static boolean hasHair(BlockState state) {
		return shown.wool && isWool(state.getBlock());
	}

	/** @return whether the quads without a side belong to twigs, which cannot be seen between other leaves */
	public static boolean isBushy(BlockStateModel model) {
		return bushy.contains(model);
	}

	/** @param settings with leaves that have no holes, which would make the twigs opaque */
	public static boolean needsHoles(Settings settings) {
		return settings.bushyLeaves;
	}

	private static boolean isWool(Block block) {
		return block instanceof WoolCarpetBlock || BuiltInRegistries.BLOCK.getKey(block).getPath().endsWith("_wool");
	}

	/** Makes the models for one wish. */
	private static final class Wardrobe {
		private final Wish wish;
		private final TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
		private final Set<BlockStateModel> bushy = Collections.newSetFromMap(new IdentityHashMap<>());
		private final Tailor leaves = Tailor.changing(new BushyLeaves(sprite -> LookSprites.ragged(atlas, sprite)), BushyLeaves.VARIANTS);
		private final Tailor crops;
		private final Tailor petals = Tailor.changing(FullPlants::petals, FullPlants.VARIANTS);
		private final Tailor wool = Tailor.changing(new Fur(sprite -> LookSprites.hair(atlas, sprite)), 1);
		private final Map<Signs, Tailor> signs = new HashMap<>();

		Wardrobe(Wish wish) {
			this.wish = wish;
			crops = Tailor.changing(wish.crops == SOLID ? SolidCrops::change : FullPlants::crops, FullPlants.VARIANTS);
		}

		Map<BlockState, BlockStateModel> dress(Map<BlockState, BlockStateModel> models) {
			var result = new IdentityHashMap<>(models);
			models.forEach((state, model) -> {
				var tailor = tailor(state);
				var dressed = tailor == null ? model : tailor.dress(state, model);
				if (dressed == model) {
					return;
				}
				result.put(state, dressed);
				if (tailor == leaves) {
					bushy.add(dressed);
				}
			});
			BlockLooks.bushy = bushy;
			return result;
		}

		/** @return null if the state stays as it is */
		private Tailor tailor(BlockState state) {
			var block = state.getBlock();
			if (wish.leaves && block instanceof LeavesBlock) {
				return leaves;
			}
			if (wish.crops > 0 && (block instanceof CropBlock || block instanceof NetherWartBlock)) {
				return crops;
			}
			if (wish.petals && block instanceof FlowerBedBlock) {
				return petals;
			}
			if (wish.wool && isWool(block)) {
				return wool;
			}
			if (!wish.signs) {
				return null;
			}
			var written = Signs.of(state);
			return written.isEmpty() ? null : signs.computeIfAbsent(written, these -> Tailor.adding((quads, variant) -> {
				these.write(quads, Cards.inks(atlas));
				return true;
			}));
		}
	}
}
