package de.raindancer118.damascium.models;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.SharedConstants;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.PigModel;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What a pack adds to a body with a texture of its own must not give away one that Minecraft hides. */
class HiddenBodyTest {
	private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/a.png");

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void whatIsAddedIsAsInvisibleAsTheBody() {
		Model model = new PigModel<>(LayerDefinitions.createRoots()
				.get(ModelLayers.PIG).bakeRoot());
		var usual = model.renderType(TEXTURE);
		assertSame(usual, PackModels.type(model, TEXTURE, true, false));
		assertSame(RenderType.outline(TEXTURE), PackModels.type(model, TEXTURE, false, false));
		var hinted = PackModels.type(model, TEXTURE, false, true);
		assertNotSame(usual, hinted);
		assertNotSame(RenderType.outline(TEXTURE), hinted);
	}
}
