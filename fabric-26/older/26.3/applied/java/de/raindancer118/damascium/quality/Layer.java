package de.raindancer118.damascium.quality;

import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeLayer;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.phys.Vec3;

/** The step in which a biome changes what the dimension says. */
final class Layer {
	private Layer() {}

	@SuppressWarnings("unchecked")
	static Object apply(EnvironmentAttribute<?> attribute, Object ofDimension, Biome biome) throws ReflectiveOperationException {
		var constructor = EnvironmentAttributeSystem.Builder.class.getDeclaredConstructor();
		constructor.setAccessible(true);
		var builder = constructor.newInstance();
		var add = EnvironmentAttributeSystem.class.getDeclaredMethod("addBiomeLayerForAttribute", EnvironmentAttributeSystem.Builder.class,
				EnvironmentAttribute.class, BiomeManager.class);
		add.setAccessible(true);
		add.invoke(null, builder, attribute, new BiomeManager((x, y, z) -> Holder.direct(biome), 0));
		var layers = EnvironmentAttributeSystem.Builder.class.getDeclaredField("layersByAttribute");
		layers.setAccessible(true);
		var added = ((Map<?, List<EnvironmentAttributeLayer.Positional<Object>>>) layers.get(builder)).get(attribute);
		return added.getFirst().applyPositional(ofDimension, Vec3.ZERO, null);
	}
}
