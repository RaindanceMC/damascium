package de.raindancer118.damascium.world;

import de.raindancer118.damascium.ForeignMixins;
import java.io.Serializable;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.attribute.EnvironmentAttributeLayer;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;

/** Whether particles may float in the air of a section, like the ash and the spores in the Nether. Theorem 35 of docs/proof/world.md. */
public final class BiomeParticles implements AmbientDraws.Chunks {
	private interface AnimateTick extends Serializable {
		void call(ClientLevel level, int x, int y, int z, int reach, RandomSource ofBlocks, Block marker, BlockPos.MutableBlockPos pos);
	}

	private static final boolean IS_UNCHANGED = !ForeignMixins.isIn(EnvironmentAttributeSystem.class)
			&& !ForeignMixins.isChanged(ClientLevel.class, ForeignMixins.name((AnimateTick) ClientLevel::doAnimateTick));

	private final AmbientDraws.Chunks chunks;
	/** What Minecraft puts them together from, or null if nothing in this world has any. */
	private final EnvironmentAttributeSystem.ValueSampler<?> particles;
	/** Those that the answer below belongs to. */
	private List<?> knownLayers;
	private boolean isUpToBiomes;

	public BiomeParticles(EnvironmentAttributeSystem attributes, AmbientDraws.Chunks chunks) {
		this.chunks = chunks;
		particles = attributes.attributeSamplers.get(EnvironmentAttributes.AMBIENT_PARTICLES);
	}

	@Override
	public ChunkAccess at(int x, int z) {
		return chunks.at(x, z);
	}

	/** Below and above the world is the biome of the section next to it. */
	@Override
	public boolean mayHaveParticles(ChunkAccess chunk, int section) {
		// A chunk that is not there has another biome than its sections
		if (!IS_UNCHANGED || chunk.getClass() != LevelChunk.class) {
			return true;
		}
		if (particles == null) {
			return false;
		}
		var sections = chunk.getSections();
		return !isUpToBiomes() || sections[Math.clamp(section, 0, sections.length - 1)].getBiomes().maybeHas(BiomeParticles::hasSome);
	}

	/** @return false if the dimension, the time of day or another mod has a say as well */
	private boolean isUpToBiomes() {
		var layers = particles.layers;
		if (layers != knownLayers) {
			knownLayers = layers;
			isUpToBiomes = particles.baseValue instanceof List<?> always && always.isEmpty()
					&& layers.stream().allMatch(BiomeParticles::isOfBiomes);
		}
		return isUpToBiomes;
	}

	/** The one for the biomes is the only one with a place that Minecraft makes in this class, as a lambda before 26.4. */
	private static boolean isOfBiomes(EnvironmentAttributeLayer<?> layer) {
		return layer instanceof EnvironmentAttributeLayer.Positional && layer.getClass().getNestHost() == EnvironmentAttributeSystem.class;
	}

	private static boolean hasSome(Holder<Biome> biome) {
		return biome.value().getAttributes().contains(EnvironmentAttributes.AMBIENT_PARTICLES);
	}
}
