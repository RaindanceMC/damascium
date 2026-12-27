package de.raindancer118.damascium.engine;

import de.raindancer118.damascium.Given;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.ClientBootstrap;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceList;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelDiscovery;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.cuboid.CuboidModel;
import net.minecraft.client.resources.model.cuboid.MissingCuboidModel;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;

/** All models of blocks that come with the game, loaded like the game does it but without a graphics card. */
final class Looks {
	private static final Identifier BLOCKS = Identifier.withDefaultNamespace("blocks");
	/** Room for the largest texture, on an atlas with 64 of them in a row. */
	private static final int TILE = 64;
	private static final int ROW = 64;
	static final int ATLAS_WIDTH = TILE * ROW;
	/** Known once the models are loaded. */
	static int atlasHeight;

	private static final class Sprite extends TextureAtlasSprite {
		Sprite(SpriteContents contents, int number) {
			super(TextureAtlas.LOCATION_BLOCKS, contents, ATLAS_WIDTH, atlasHeight, number % ROW * TILE, number / ROW * TILE, 4);
		}
	}

	private Looks() {}

	/** @param holes whether leaves have some */
	static BlockModels load(boolean holes) throws IOException {
		// Knows the kinds of texture lists
		ClientBootstrap.bootstrap();
		try (var files = Given.files()) {
			var atlas = atlas(files);
			var states = BlockStateModelLoader.loadBlockStates(files, Runnable::run).join().models();
			var discovery = new ModelDiscovery(models(files), MissingCuboidModel.missingModel());
			states.values().forEach(discovery::addRoot);
			var bakery = new ModelBakery(null, null, null, states, Map.of(), discovery.resolve(), discovery.missingModel());
			var materials = Textures.materials(atlas);
			return Loaded.of(bakery.bakeModels(materials, Runnable::run).join(), materials, holes);
		}
	}

	private static SpriteLoader.Preparations atlas(ResourceManager files) throws IOException {
		var loader = SpriteResourceLoader.create(Set.of());
		var contents = new ArrayList<SpriteContents>();
		for (var sprite : SpriteSourceList.load(files, BLOCKS).list(files)) {
			var loaded = sprite.get(loader);
			if (loaded != null) {
				contents.add(loaded);
			}
		}
		// Minecraft only writes into the log if it cannot load them, and everything gets the same opaque texture
		if (contents.size() < 1000) {
			throw new IOException("Only " + contents.size() + " textures");
		}
		atlasHeight = Mth.smallestEncompassingPowerOfTwo((contents.size() / ROW + 1) * TILE);
		var sprites = new HashMap<Identifier, TextureAtlasSprite>();
		for (int i = 0; i < contents.size(); i++) {
			sprites.put(contents.get(i).name(), new Sprite(contents.get(i), i));
		}
		return new SpriteLoader.Preparations(ATLAS_WIDTH, atlasHeight, 0, sprites.get(MissingTextureAtlasSprite.getLocation()), sprites,
				CompletableFuture.completedFuture(null));
	}

	private static Map<Identifier, UnbakedModel> models(ResourceManager files) throws IOException {
		var names = FileToIdConverter.json("models");
		var models = new HashMap<Identifier, UnbakedModel>();
		for (var file : names.listMatchingResources(files).entrySet()) {
			try (var reader = file.getValue().openAsReader()) {
				models.put(names.fileToId(file.getKey()), CuboidModel.fromStream(reader));
			}
		}
		return models;
	}
}
