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
 * Turns data of older versions into today's, and is only built when the first older data turn up. Minecraft builds this at every start:
 * some 200 descriptions of what the game looked like in the past, and every block of the time before 1.13. Data of today's version come
 * back untouched, without any of it. Theorem 1 of docs/proof/start.md.
 */
public final class LazyDataFixer implements DataFixer {
	private final Supplier<DataFixerBuilder.Result> build;
	/** Null until somebody needs it. */
	private volatile DataFixerBuilder.Result built;

	public LazyDataFixer(Supplier<DataFixerBuilder.Result> build) {
		this.build = build;
	}

	@Override
	public <T> Dynamic<T> update(TypeReference type, Dynamic<T> input, int version, int newVersion) {
		return version < newVersion ? getOrBuild().fixer().update(type, input, version, newVersion) : input;
	}

	@Override
	public Schema getSchema(int key) {
		return getOrBuild().fixer().getSchema(key);
	}

	/** Does what Minecraft does at every start, so that the first old world opens faster. */
	public CompletableFuture<?> optimize(Set<TypeReference> types) {
		var executor = Executors
				.newSingleThreadExecutor(Thread.ofPlatform().name("Datafixer Bootstrap").daemon().priority(Thread.MIN_PRIORITY).factory());
		return getOrBuild().optimize(types, executor).whenComplete((done, failure) -> executor.shutdown());
	}

	public boolean isBuilt() {
		return built != null;
	}

	public DataFixerBuilder.Result getOrBuild() {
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
