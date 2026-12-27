package de.raindancer118.damascium.card;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.device.BackendCreationException;
import de.raindancer118.damascium.Bare;
import de.raindancer118.damascium.Given;
import de.raindancer118.damascium.vulkan.Software;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CubeMap;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TitlePictureTest {
	private static final int SIZE = 64;

	private static MultiPackResourceManager files;

	@BeforeAll
	static void open() throws BackendCreationException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		Software.open();
		files = Given.files();
		Given.menus(files);
	}

	@AfterAll
	static void close() {
		files.close();
	}

	@AfterEach
	void leave() throws ReflectiveOperationException {
		play(null);
	}

	private static void play(Minecraft game) throws ReflectiveOperationException {
		var instance = Minecraft.class.getDeclaredField("instance");
		instance.setAccessible(true);
		instance.set(null, game);
	}

	/** Nothing can be sent to the graphics card in the middle of drawing. */
	@Test
	void isThereBeforeTheDrawingStarts() throws ReflectiveOperationException {
		var game = Bare.make(Minecraft.class);
		var renderer = Bare.make(GameRenderer.class);
		var state = new GameRenderState();
		state.windowRenderState.width = SIZE;
		state.windowRenderState.height = SIZE;
		Bare.put(renderer, GameRenderer.class, GameRenderState.class, state);
		Bare.put(renderer, GameRenderer.class, RenderTarget.class, Given.window(SIZE));
		var textures = new TextureManager(files);
		Bare.put(game, Minecraft.class, TextureManager.class, textures);
		Bare.put(game, Minecraft.class, GameRenderer.class, renderer);
		play(game);

		var picture = new CubeMap(Identifier.withDefaultNamespace("textures/gui/title/background/panorama"));
		picture.registerTextures(textures);
		assertDoesNotThrow(() -> picture.render(10, 0));
		// As after a world
		picture.registerTextures(textures);
		assertDoesNotThrow(() -> picture.render(10, 0));
		Software.submit();
	}
}
