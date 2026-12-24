package de.raindancer118.damascium.start;

import com.mojang.math.Transformation;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.memory.Baking;
import de.raindancer118.damascium.platform.Models;
import it.unimi.dsi.fastutil.objects.Reference2ObjectLinkedOpenHashMap;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.BlockModelDefinition;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.MultiVariant;
import net.minecraft.client.renderer.block.model.multipart.MultiPart;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.MultiPartBakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.WeightedBakedModel;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.LoggerFactory;

/**
 * Bakes the models of all blocks and items on all cores, where Minecraft uses one. Leaves out what it cannot do in the same way, so that
 * Minecraft bakes it afterwards. Theorem 10 of docs/proof/start.md.
 */
public final class ModelOven {
	/** What Minecraft's own cache of baked models asks for. */
	private record Key(ResourceLocation id, Transformation transformation, boolean isUvLocked) {}

	/** Looked at only when the first models are baked. A mod with its own code in one of the classes does not expect several threads. */
	private static final class Participants {
		private static final boolean ARE_UNCHANGED = areUnchanged();

		private static boolean areUnchanged() {
			var foreign = Stream
					.of(ModelBakery.class, BlockStateModelLoader.class, BlockModelDefinition.class, BlockModel.class, MultiVariant.class,
							MultiPart.class, ItemModelGenerator.class, FaceBakery.class, ItemOverrides.class, SimpleBakedModel.class,
							SimpleBakedModel.Builder.class, WeightedBakedModel.class, MultiPartBakedModel.class)
					.filter(ForeignMixins::isIn).findFirst();
			foreign.ifPresent(type -> LoggerFactory.getLogger("Damascium")
					.info("Another mod changes {}, so models are made one after the other", type.getSimpleName()));
			return foreign.isEmpty();
		}
	}

	/** Only set by tests, which compare the models with Minecraft's. */
	static boolean isOff;

	private final Map<ResourceLocation, UnbakedModel> unbakedModels;
	private final ModelBakery.TextureGetter textures;
	private final Map<Material, TextureAtlasSprite> sprites = new ConcurrentHashMap<>();
	private final Map<Key, BakedModel> baked = new ConcurrentHashMap<>();
	private final ItemModelGenerator itemModels = new ItemModelGenerator();

	private ModelOven(Map<ResourceLocation, UnbakedModel> unbakedModels, ModelBakery.TextureGetter textures) {
		this.unbakedModels = unbakedModels;
		this.textures = textures;
	}

	/** @return whether no other mod has a say in how models are made */
	public static boolean isSafe() {
		return !isOff && Models.areUntouched() && Participants.ARE_UNCHANGED;
	}

	/**
	 * @param models to bake, by the state or item that they are for
	 * @param unbakedModels all models that others are made of
	 * @return those that came out well. Minecraft has to bake the others, which also logs what is wrong with them.
	 */
	public static Map<UnbakedModel, BakedModel> bake(Map<ModelResourceLocation, UnbakedModel> models,
			Map<ResourceLocation, UnbakedModel> unbakedModels, ModelBakery.TextureGetter textures) {
		var oven = new ModelOven(unbakedModels, textures);
		// Thousands of states have the same model
		var names = new Reference2ObjectLinkedOpenHashMap<UnbakedModel, ModelResourceLocation>();
		models.forEach((name, model) -> names.putIfAbsent(model, name));
		// The helpers do not know the pool of this thread
		var pool = Baking.pool();
		var done = Collections.synchronizedMap(new IdentityHashMap<UnbakedModel, BakedModel>(names.size() * 2));
		List.copyOf(names.reference2ObjectEntrySet()).parallelStream().forEach(entry -> Baking.runWith(pool, () -> {
			try {
				var model = Models.baker(oven, material -> oven.sprite(entry.getValue(), material)).bakeUncached(entry.getKey(),
						BlockModelRotation.X0_Y0);
				if (model != null) {
					done.put(entry.getKey(), model);
				}
			} catch (RuntimeException ignored) {
				// The model is missing in the result, so Minecraft tries again and logs what is wrong
			}
		}));
		return done;
	}

	/** Minecraft notes models that miss a texture in a list that is made for one thread, so only one at a time may ask. */
	private TextureAtlasSprite sprite(ModelResourceLocation model, Material material) {
		var sprite = sprites.get(material);
		if (sprite == null) {
			synchronized (textures) {
				sprite = textures.get(model, material);
			}
			// Not remembered if it is missing, because each model that misses it has to be noted
			if (!sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation())) {
				sprites.put(material, sprite);
			}
		}
		return sprite;
	}

	/** For the baker of {@link Models}, like the two methods below. */
	public UnbakedModel model(ResourceLocation id) {
		var model = unbakedModels.get(id);
		if (model == null) {
			throw new IllegalStateException("Nobody has loaded " + id);
		}
		return model;
	}

	/** Bakes a part of other models, or returns it if somebody has done so before. */
	public BakedModel bake(ModelBaker baker, ResourceLocation id, ModelState state, Function<Material, TextureAtlasSprite> sprites) {
		var key = new Key(id, state.getRotation(), state.isUvLocked());
		var model = baked.get(key);
		if (model == null) {
			model = bakeUncached(baker, model(id), state, sprites);
			if (model != null) {
				// Another thread may have been faster, and everybody gets the same one
				var first = baked.putIfAbsent(key, model);
				model = first == null ? model : first;
			}
		}
		return model;
	}

	public BakedModel bakeUncached(ModelBaker baker, UnbakedModel model, ModelState state, Function<Material, TextureAtlasSprite> sprites) {
		if (model instanceof BlockModel block && block.getClass() == BlockModel.class && Models.isPlain(block)) {
			return block.getRootModel() == ModelBakery.GENERATION_MARKER
					? itemModels.generateBlockModel(sprites, block).bake(baker, block, sprites, state, false)
					: block.bake(baker, sprites, state);
		}
		if (model.getClass() != MultiVariant.class && model.getClass() != MultiPart.class) {
			throw new IllegalStateException("Only its mod knows what " + model + " can stand");
		}
		return model.bake(baker, sprites, state);
	}
}
