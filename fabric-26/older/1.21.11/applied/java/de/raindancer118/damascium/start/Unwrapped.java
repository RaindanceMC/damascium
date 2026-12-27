package de.raindancer118.damascium.start;

import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.DataFixerBuilder;
import net.minecraft.util.datafix.DataFixers;

/** What makes old worlds new, built the way Minecraft does it, without us. */
final class Unwrapped {
	private Unwrapped() {}

	static DataFixer build(int today) throws ReflectiveOperationException {
		var builder = new DataFixerBuilder(today);
		var add = DataFixers.class.getDeclaredMethod("addFixers", DataFixerBuilder.class);
		add.setAccessible(true);
		add.invoke(null, builder);
		return builder.build().fixer();
	}
}
