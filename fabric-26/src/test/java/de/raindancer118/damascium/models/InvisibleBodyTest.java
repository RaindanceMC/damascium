package de.raindancer118.damascium.models;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.SharedConstants;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What a pack adds to a body with a texture of its own must not give away one that Minecraft hides. */
class InvisibleBodyTest {
	private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/a.png");

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void whatIsAddedIsAsInvisibleAsTheBody() {
		var model = new Model.Simple(Toy.minecrafts(), RenderTypes::entityCutout);
		var usual = RenderTypes.entityCutout(TEXTURE);
		assertSame(usual, PackModels.type(model, TEXTURE, true, false));
		assertSame(RenderTypes.outline(TEXTURE), PackModels.type(model, TEXTURE, false, false));
		var hinted = PackModels.type(model, TEXTURE, false, true);
		assertNotSame(usual, hinted);
		assertNotSame(RenderTypes.outline(TEXTURE), hinted);
	}
}
