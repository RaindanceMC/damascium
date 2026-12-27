package de.raindancer118.damascium.quality;

import net.minecraft.core.Holder;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.phys.Vec3;

/** The step in which a biome changes what the dimension says. */
final class Layer {
	private Layer() {}

	@SuppressWarnings("unchecked")
	static Object apply(EnvironmentAttribute<?> attribute, Object ofDimension, Biome biome) throws ReflectiveOperationException {
		var constructor = Class.forName("net.minecraft.world.attribute.EnvironmentAttributeSystem$BiomeLayer")
				.getDeclaredConstructor(EnvironmentAttribute.class, BiomeResolver.class);
		constructor.setAccessible(true);
		BiomeResolver everywhere = (x, y, z) -> Holder.direct(biome);
		return ((EnvironmentAttributeLayer.Positional<Object>) constructor.newInstance(attribute, everywhere)).applyPositional(ofDimension,
				Vec3.ZERO, null);
	}
}
