package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Bare;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.block.LiquidBlockRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.SpriteGetter;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.ClientNeoForgeMod;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.textures.FluidSpriteCache;
import org.junit.jupiter.api.Assertions;

/** Minecraft's builder for water and lava. On NeoForge it takes the textures out of a running game, and tests have none. */
final class Liquids {
	private static final Map<String, Material> FIELDS = Map.of("lavaStill", ModelBakery.LAVA_STILL, "lavaFlowing", ModelBakery.LAVA_FLOW,
			"waterStill", ModelBakery.WATER_STILL, "waterFlowing", ModelBakery.WATER_FLOW, "waterOverlay", ModelBakery.WATER_OVERLAY);

	/** Whether NeoForge knows which textures belong to which liquid. Without a window it does not say so by itself. */
	private static boolean isTold;

	private Liquids() {}

	static LiquidBlockRenderer of(SpriteGetter textures) {
		var renderer = Bare.make(LiquidBlockRenderer.class);
		var known = new HashMap<Identifier, TextureAtlasSprite>();
		FIELDS.forEach((field, material) -> {
			var sprite = textures.get(material, () -> "liquid");
			Bare.put(renderer, LiquidBlockRenderer.class, field, sprite);
			known.put(material.texture(), sprite);
		});
		try {
			// Its static block would overwrite what is put there before
			var field = Class.forName(FluidSpriteCache.class.getName()).getDeclaredField("textureLookup");
			Bare.UNSAFE.putObject(Bare.UNSAFE.staticFieldBase(field), Bare.UNSAFE.staticFieldOffset(field), known);
			if (!isTold) {
				isTold = true;
				var tell = ClientNeoForgeMod.class.getDeclaredMethod("onRegisterClientExtensions", RegisterClientExtensionsEvent.class);
				tell.setAccessible(true);
				tell.invoke(null, Bare.make(RegisterClientExtensionsEvent.class));
			}
		} catch (ReflectiveOperationException impossible) {
			throw new IllegalStateException(impossible);
		}
		for (var liquid : List.of(Fluids.WATER, Fluids.LAVA)) {
			var looks = IClientFluidTypeExtensions.of(liquid);
			for (var texture : Arrays.asList(looks.getStillTexture(), looks.getFlowingTexture())) {
				Assertions.assertNotNull(FluidSpriteCache.getSprite(texture), () -> liquid + " wants " + texture + " of " + known);
			}
		}
		return renderer;
	}
}
