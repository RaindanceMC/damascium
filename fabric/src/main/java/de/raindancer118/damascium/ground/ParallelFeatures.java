package de.raindancer118.damascium.ground;

import de.raindancer118.damascium.ForeignMixins;
import java.util.stream.Stream;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

/**
 * Decides which chunks may get their trees, ores and structures on any processor core, where Minecraft does one chunk after the other in
 * the whole world. {@link Neighborhoods} keeps those apart that could get into each other's way. Theorem 13 of docs/proof/ground.md.
 */
public final class ParallelFeatures {
	/** Trees grow into the chunks next to theirs, and may look one further. */
	private static final Neighborhoods.Reach OF_FEATURES = new Neighborhoods.Reach(1, 2);
	/** Trees do not look at light. */
	private static final Neighborhoods.Reach OF_LIGHT = new Neighborhoods.Reach(-1, 0);
	/** For everything that remembers something from one chunk to the next: structures, and the features of other mods. */
	private static final Object MEMORY = new Object();
	private static final boolean IS_UNCHANGED = Stream.of(ChunkStatusTasks.class, ChunkStep.class, ChunkGenerator.class,
			NoiseBasedChunkGenerator.class, FlatLevelSource.class, WorldGenRegion.class).noneMatch(ForeignMixins::isIn);

	/** Whether nobody knows what a feature remembers. */
	private static final ClassValue<Boolean> IS_STRANGE = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return !type.getName().startsWith("net.minecraft.") || ForeignMixins.isIn(type);
		}
	};

	private ParallelFeatures() {}

	/** Light has to wait for trees as well: it looks for the highest blocks of a chunk while others may still put leaves there. */
	public static boolean isFor(WorldGenContext world, ChunkStatus step, ChunkAccess chunk) {
		if (step != ChunkStatus.INITIALIZE_LIGHT
				&& !(step == ChunkStatus.FEATURES && chunk.getPersistedStatus().isBefore(ChunkStatus.FEATURES))) {
			return false;
		}
		var type = world.generator().getClass();
		return IS_UNCHANGED && (type == NoiseBasedChunkGenerator.class || type == FlatLevelSource.class) && chunk instanceof ProtoChunk
				&& !(chunk instanceof ImposterProtoChunk);
	}

	public static Neighborhoods.Reach reach(ChunkStatus step) {
		return step == ChunkStatus.FEATURES ? OF_FEATURES : OF_LIGHT;
	}

	/** @return what to lock while a feature is put into this world, or null if there is no need to */
	public static Object lock(Feature<?> feature, WorldGenLevel level) {
		return level instanceof WorldGenRegion && IS_STRANGE.get(feature.getClass()) ? MEMORY : null;
	}

	/** @return what to lock while a part of a structure is put into a world. Its pieces remember whether they have their chest already */
	public static Object lockOfStructures() {
		return MEMORY;
	}
}
