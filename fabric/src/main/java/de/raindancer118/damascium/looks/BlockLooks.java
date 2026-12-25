package de.raindancer118.damascium.looks;

import de.raindancer118.damascium.Settings;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.PinkPetalsBlock;
import net.minecraft.world.level.block.WoolCarpetBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Which blocks have another shape at the moment. The models of the resource packs are kept, and those that the settings ask for are made of
 * them, for all blocks at once whenever something changes.
 */
public final class BlockLooks {
	private static final int UNCHANGED_FIRE = 100;
	/** Has one color everywhere, and that is nearly white. */
	private static final ResourceLocation PLAIN = ResourceLocation.withDefaultNamespace("block/white_concrete");

	/** What the settings ask for. */
	private record Wish(boolean leaves, boolean crops, boolean petals, boolean wool, int fire, boolean signs) {
		static final Wish NOTHING = new Wish(false, false, false, false, UNCHANGED_FIRE, false);

		static Wish of(Settings settings) {
			return new Wish(settings.bushyLeaves, settings.fullCrops, settings.fullPetals, settings.fluffyWool, settings.fireHeight,
					settings.redstoneSigns);
		}

		boolean needsSprites() {
			return leaves || wool;
		}
	}

	/** As the resource packs have them. */
	private static Map<BlockState, BakedModel> plain = Map.of();
	private static Wish shown = Wish.NOTHING;
	/** Written on a thread that loads resources. */
	private static volatile boolean hasSprites;
	/** Leaves with sheets that nobody can see from inside a tree. */
	private static volatile Set<BakedModel> bushy = Collections.emptySet();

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
	public static Map<BlockState, BakedModel> dress(Map<BlockState, BakedModel> models) {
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
		game.getModelManager().getBlockModelShaper().replaceCache(plain);
		game.levelRenderer.allChanged();
	}

	/** @return the model of the resource packs, whatever is drawn instead */
	public static BakedModel plain(BlockState state, BakedModel drawn) {
		return plain.getOrDefault(state, drawn);
	}

	/** @return whether a block without holes has got some */
	public static boolean hasHair(BlockState state) {
		return shown.wool && isWool(state.getBlock());
	}

	/** @return whether the quads without a side belong to twigs, which cannot be seen between other leaves */
	public static boolean isBushy(BakedModel model) {
		return bushy.contains(model);
	}

	/** @param settings with leaves that have no holes, which would make the twigs opaque */
	public static boolean needsHoles(Settings settings) {
		return settings.bushyLeaves;
	}

	private static boolean isWool(Block block) {
		return block instanceof WoolCarpetBlock || BuiltInRegistries.BLOCK.getKey(block).getPath().endsWith("_wool");
	}

	/** Makes the models for one wish. Many states share one, and still do afterwards. */
	private static final class Wardrobe {
		private final Wish wish;
		private final Map<BakedModel, BakedModel> changed = new IdentityHashMap<>();
		private final Map<BakedModel, Map<Signs, BakedModel>> signed = new IdentityHashMap<>();
		private final Set<BakedModel> bushy = Collections.newSetFromMap(new IdentityHashMap<>());
		private final Dress leaves;
		private final Dress wool;
		private final Dress fire;
		private final UnaryOperator<BakedModel> none = model -> model;

		Wardrobe(Wish wish) {
			this.wish = wish;
			var atlas = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS);
			leaves = new BushyLeaves(sprite -> LookSprites.ragged(atlas, sprite));
			wool = new Fur(sprite -> LookSprites.hair(atlas, sprite));
			fire = new LowFire(wish.fire / (float) UNCHANGED_FIRE);
		}

		Map<BlockState, BakedModel> dress(Map<BlockState, BakedModel> models) {
			var result = new IdentityHashMap<>(models);
			models.forEach((state, model) -> {
				var dressed = wish.signs ? sign(state, model) : model;
				var change = change(state);
				if (change != none) {
					dressed = changed.computeIfAbsent(dressed, change);
				}
				if (dressed != model) {
					result.put(state, dressed);
				}
			});
			BlockLooks.bushy = bushy;
			return result;
		}

		private UnaryOperator<BakedModel> change(BlockState state) {
			var block = state.getBlock();
			if (wish.leaves && block instanceof LeavesBlock) {
				return model -> {
					var dressed = leaves.on(state, model, BushyLeaves.VARIANTS, true);
					if (dressed != model) {
						bushy.add(dressed);
					}
					return dressed;
				};
			}
			if (wish.crops && (block instanceof CropBlock || block instanceof NetherWartBlock)) {
				Dress crops = FullPlants::crops;
				return model -> crops.on(state, model, FullPlants.VARIANTS, false);
			}
			if (wish.petals && block instanceof PinkPetalsBlock) {
				Dress petals = FullPlants::petals;
				return model -> petals.on(state, model, FullPlants.VARIANTS, false);
			}
			if (wish.wool && isWool(block)) {
				return model -> wool.on(state, model, 1, true);
			}
			if (wish.fire < UNCHANGED_FIRE && block instanceof BaseFireBlock) {
				return model -> fire.on(state, model, 1, false);
			}
			return none;
		}

		private BakedModel sign(BlockState state, BakedModel model) {
			var signs = Signs.of(state);
			if (signs.isEmpty()) {
				return model;
			}
			var atlas = Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS);
			return signed.computeIfAbsent(model, same -> new HashMap<>()).computeIfAbsent(signs,
					same -> Dress.add(state, model, quads -> signs.write(quads, atlas.getSprite(PLAIN))));
		}
	}
}
