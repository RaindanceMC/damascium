package de.raindancer118.damascium.platform;

import de.raindancer118.damascium.start.ModelOven;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;

/** What the loader adds to the making of models. */
public final class Models {
	public record Baker(ModelOven oven, Function<Material, TextureAtlasSprite> sprites) implements ModelBaker {
		@Override
		public UnbakedModel getModel(ResourceLocation id) {
			return oven.model(id);
		}

		/** Only the models of mods ask for one, and they are not baked here. */
		@Override
		public UnbakedModel getTopLevelModel(ModelResourceLocation id) {
			throw new UnsupportedOperationException(id.toString());
		}

		@Override
		public BakedModel bake(ResourceLocation id, ModelState state) {
			return oven.bake(this, id, state, sprites);
		}

		@Override
		public BakedModel bake(ResourceLocation id, ModelState state, Function<Material, TextureAtlasSprite> sprites) {
			return oven.bake(this, id, state, sprites);
		}

		public BakedModel bakeUncached(UnbakedModel model, ModelState state) {
			return oven.bakeUncached(this, model, state, sprites);
		}

		@Override
		public BakedModel bakeUncached(UnbakedModel model, ModelState state, Function<Material, TextureAtlasSprite> sprites) {
			return oven.bakeUncached(this, model, state, sprites);
		}

		@Override
		public Function<Material, TextureAtlasSprite> getModelTextureGetter() {
			return sprites;
		}
	}

	private Models() {
	}

	/** Mods only get to see the models before and after. */
	public static boolean areUntouched() {
		return true;
	}

	/** Whether Minecraft bakes it and no mod */
	public static boolean isPlain(BlockModel model) {
		return !model.customData.hasCustomGeometry();
	}

	public static Baker baker(ModelOven oven, Function<Material, TextureAtlasSprite> sprites) {
		return new Baker(oven, sprites);
	}
}
