package de.raindancer118.damascium.duel;

import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.lighting.LevelLightEngine;

/**
 * Whether client and server of someone who plays alone have the same chunks, and how much of them is in memory only once:
 * -Dduel.sides=true.
 */
final class Sides {
	static final boolean WANTED = Boolean.getBoolean("duel.sides");

	private int chunks;
	private int sections;
	private int shared;
	private int otherBlocks;
	private int otherBiomes;
	private int lights;
	private int sharedLights;
	private int otherLights;

	/** While nothing changes. */
	static String compare(Minecraft game, int distance) {
		var server = game.getSingleplayerServer();
		return server.submit(() -> new Sides().look(game, distance)).join();
	}

	private String look(Minecraft game, int distance) {
		var client = game.level;
		var server = game.getSingleplayerServer().getLevel(client.dimension());
		var middle = game.player.chunkPosition();
		for (int x = middle.x - distance; x <= middle.x + distance; x++) {
			for (int z = middle.z - distance; z <= middle.z + distance; z++) {
				var here = client.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
				var there = server.getChunkSource().getChunkNow(x, z);
				if (here != null && there != null) {
					chunks++;
					blocks(here, there);
					for (var layer : LightLayer.values()) {
						for (int y = client.getMinSection() - 1; y <= client.getMaxSection(); y++) {
							light(layer(client.getLightEngine(), layer, x, y, z), layer(server.getLightEngine(), layer, x, y, z));
						}
					}
				}
			}
		}
		return String.format(
				"%d chunks, %d of %d sections and %d of %d layers of light only once, different: %d blocks, %d biomes, %d lights", chunks,
				shared, sections, sharedLights, lights, otherBlocks, otherBiomes, otherLights);
	}

	private void blocks(LevelChunk here, LevelChunk there) {
		for (int i = 0; i < here.getSections().length; i++) {
			var mine = here.getSection(i);
			var theirs = there.getSection(i);
			if (mine.getStates().data.storage().getBits() > 0) {
				sections++;
				shared += mine.getStates().data == theirs.getStates().data ? 1 : 0;
			}
			for (int at = 0; at < 4096; at++) {
				otherBlocks += mine.getBlockState(at & 15, at >> 8, at >> 4 & 15) == theirs.getBlockState(at & 15, at >> 8, at >> 4 & 15)
						? 0
						: 1;
			}
			for (int at = 0; at < 64; at++) {
				otherBiomes += mine.getNoiseBiome(at & 3, at >> 4, at >> 2 & 3)
						.is(theirs.getNoiseBiome(at & 3, at >> 4, at >> 2 & 3).unwrapKey().orElseThrow()) ? 0 : 1;
			}
		}
	}

	private static DataLayer layer(LevelLightEngine engine, LightLayer layer, int x, int y, int z) {
		return engine.getLayerListener(layer).getDataLayerData(SectionPos.of(x, y, z));
	}

	/** {@link DataLayer#getData} would make a copy for us. */
	private static Object bytes(DataLayer layer) {
		try {
			var bytes = Arrays.stream(DataLayer.class.getDeclaredFields())
					.filter(field -> field.getType() == byte[].class && !field.getName().contains("$")).findFirst().orElseThrow();
			bytes.setAccessible(true);
			return bytes.get(layer);
		} catch (ReflectiveOperationException impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	private void light(DataLayer here, DataLayer there) {
		if (here == null || there == null) {
			return;
		}
		if (!here.isDefinitelyHomogenous()) {
			lights++;
			sharedLights += bytes(here) == bytes(there) ? 1 : 0;
		}
		for (int at = 0; at < 4096; at++) {
			otherLights += here.get(at & 15, at >> 8, at >> 4 & 15) == there.get(at & 15, at >> 8, at >> 4 & 15) ? 0 : 1;
		}
	}
}
