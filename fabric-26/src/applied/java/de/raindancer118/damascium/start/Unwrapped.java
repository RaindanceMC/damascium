package de.raindancer118.damascium.start;

import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.DataFixerBuilder;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.filefix.FileFixerUpper;

/** What makes old worlds new, built the way Minecraft does it, without us. */
final class Unwrapped {
	static FileFixerUpper files;

	private Unwrapped() {}

	static DataFixer build(int today) {
		var dataBuilder = new DataFixerBuilder(today);
		var fileBuilder = new FileFixerUpper.Builder(today);
		long start = System.nanoTime();
		DataFixers.addFixers(dataBuilder, fileBuilder);
		var result = dataBuilder.build();
		files = fileBuilder.build(result);
		System.out.println("building takes " + (System.nanoTime() - start) / 1_000_000 + " ms");
		return result.fixer();
	}
}
