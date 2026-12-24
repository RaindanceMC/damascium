package de.raindancer118.damascium.platform;

import de.raindancer118.damascium.start.ModelOven;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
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

		@Override
		public BakedModel bake(ResourceLocation id, ModelState state) {
			return oven.bake(this, id, state, sprites);
		}

		public BakedModel bakeUncached(UnbakedModel model, ModelState state) {
			return oven.bakeUncached(this, model, state, sprites);
		}
	}

	private Models() {
	}

	/** Mods can take part through the Fabric API. There is no question for whether one does, only the lists of those who told it. */
	public static boolean areUntouched() {
		if (!Platform.isLoaded("fabric-model-loading-api-v1")) {
			return true;
		}
		try {
			var manager = Class.forName("net.fabricmc.fabric.impl.client.model.loading.ModelLoadingPluginManager");
			for (var name : List.of("PLUGINS", "PREPARABLE_PLUGINS")) {
				var plugins = manager.getDeclaredField(name);
				plugins.setAccessible(true);
				if (!((List<?>) plugins.get(null)).isEmpty()) {
					return false;
				}
			}
			return true;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError changed) {
			return false;
		}
	}

	/** Whether Minecraft bakes it and no mod */
	public static boolean isPlain(BlockModel model) {
		return true;
	}

	public static Baker baker(ModelOven oven, Function<Material, TextureAtlasSprite> sprites) {
		return new Baker(oven, sprites);
	}
}
