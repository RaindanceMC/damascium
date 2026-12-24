package de.raindancer118.damascium.start;

import com.mojang.datafixers.DSL.TypeReference;
import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.DataFixerBuilder;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.serialization.Dynamic;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Knows how to turn data of older versions into today's. Minecraft builds this at every start: some 200 descriptions of what the
 * game looked like in the past and every block of the time before 1.13. Data of today's version it hands back untouched, so it is
 * built when the first older one turns up. docs/proof/start.md, theorem 1.
 */
public final class LazyDataFixer implements DataFixer {
	private final Supplier<DataFixerBuilder.Result> build;
	private volatile DataFixerBuilder.Result built;

	public LazyDataFixer(Supplier<DataFixerBuilder.Result> build) {
		this.build = build;
	}

	@Override
	public <T> Dynamic<T> update(TypeReference type, Dynamic<T> input, int version, int newVersion) {
		return version < newVersion ? built().fixer().update(type, input, version, newVersion) : input;
	}

	@Override
	public Schema getSchema(int key) {
		return built().fixer().getSchema(key);
	}

	/** What Minecraft does at every start, so that the first old world opens faster. */
	public CompletableFuture<?> optimize(Set<TypeReference> types) {
		var executor = Executors
				.newSingleThreadExecutor(Thread.ofPlatform().name("Datafixer Bootstrap").daemon().priority(Thread.MIN_PRIORITY).factory());
		return built().optimize(types, executor).whenComplete((done, failure) -> executor.shutdown());
	}

	public boolean isBuilt() {
		return built != null;
	}

	/** Builds it if nobody has needed it yet. */
	public DataFixerBuilder.Result built() {
		if (built == null) {
			synchronized (this) {
				if (built == null) {
					built = build.get();
				}
			}
		}
		return built;
	}
}
