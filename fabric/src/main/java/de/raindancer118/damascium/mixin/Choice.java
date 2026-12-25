package de.raindancer118.damascium.mixin;

import de.raindancer118.damascium.Extras;
import de.raindancer118.damascium.ForeignMixins;
import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.platform.Platform;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.ext.Extensions;

/**
 * Leaves out what another mod does already. For comparisons, -Ddamascium.off=memory,ui.TitleScreen leaves out mixins by the beginning of
 * their name below this package. Players have switches for whole parts in the settings.
 */
public final class Choice implements IMixinConfigPlugin {
	private static final List<String> LITHIUM = List.of("memory.PalettedContainer", "start.ClimateList", "world.ai.", "world.chunk.",
			"world.entity.", "world.poi.", "world.save.", "world.ticks.");
	private static final List<String> LIGHT = List.of("sharing.light.", "world.idle.", "world.light.");
	/** Any other mod can forbid injections into interfaces for everybody by asking for an old Java version. */
	private static final String INTERFACE = "world.entity.BlockGetterMixin";
	/** Without it nobody hears of the world, and nothing is drawn beyond the render distance. */
	private static final String HORIZON = "horizon.LevelRenderer";
	/** Which mod does which parts already, or does them so differently that ours would not fit. */
	private static final Map<String, List<String>> OTHERS = Map.ofEntries(
			Map.entry("ferritecore", List.of("memory.")),
			Map.entry("immediatelyfast", List.of("batch.")),
			Map.entry("entity_model_features", List.of("models.")),
			Map.entry("iris", List.of("shading.", "render.", HORIZON)),
			Map.entry("sodium", List.of("render.", HORIZON)),
			Map.entry("vulkanmod", List.of("render.", HORIZON)),
			Map.entry("modernfix",
					List.of("start.BlockStateCache", "start.ClimateList", "start.StructureState", "start.UnihexProvider",
							"start.WallBlock")),
			Map.entry("lazydfu", List.of("start.DataFixers")), Map.entry("lithium", LITHIUM),
			// What Lithium is called where others have ported it to
			Map.entry("canary", LITHIUM),
			Map.entry("radium", LITHIUM),
			// Makes new land with functions of its own, and loads and saves chunks and the places for villagers in threads of its own
			Map.entry("c2me",
					List.of("ground.", "memory.PalettedContainer", "sharing.", "start.ClimateList", "world.chunk.", "world.idle.",
							"world.load.", "world.poi.", "world.reach.", "world.save.ChunkSerializer", "world.ticking.", "world.unload.")),
			// Decides on its own when a connection sends, and finds out who is close to an entity
			Map.entry("vmp",
					List.of("sending.ConnectionMixin", "sending.ServerGamePacketListenerImplMixin", "sending.TrackedEntityMixin",
							"world.spawn.NearestPlayer")),
			// Writes blocks past the container
			Map.entry("noisium", List.of("ground.", "sharing.")),
			Map.entry("moonrise", List.of("sharing.")),
			// Draws particles in a way of its own, there is no list of them left to choose from. See Pipeline
			Map.entry("asyncparticles", List.of("shading.ParticleEngineMixin")),
			Map.entry("scalablelux", LIGHT),
			Map.entry("starlight", LIGHT),
			Map.entry("neoforge", List.of("world.entity.SolidEntitiesMixin")),
			Map.entry("sable", List.of(INTERFACE)));
	private static final Map<String, Predicate<Settings>> SWITCHES = Map.of("memory.", settings -> settings.memory, "sharing.",
			settings -> settings.memory, "batch.", settings -> settings.batching, "effects.", Extras::needEffects);
	private static final List<String> OFF = List.of(System.getProperty("damascium.off", "").split(","));
	private static final int BASE = Choice.class.getPackageName().length() + 1;

	@Override
	public void onLoad(String mixinPackage) {
		ForeignMixins.prepare(
				(Extensions) ((IMixinTransformer) MixinEnvironment.getCurrentEnvironment().getActiveTransformer()).getExtensions());
	}

	@Override
	public boolean shouldApplyMixin(String target, String mixin) {
		var name = mixin.substring(BASE);
		return isThere(target) && OFF.stream().noneMatch(off -> !off.isBlank() && name.startsWith(off))
				&& (!name.equals(INTERFACE) || MixinEnvironment.Feature.INJECTORS_IN_INTERFACE_MIXINS.isEnabled())
				&& SWITCHES.entrySet().stream()
						.noneMatch(entry -> name.startsWith(entry.getKey()) && !entry.getValue().test(Settings.get()))
				&& !isDoneByOthers(name, Platform::isLoaded);
	}

	/** Mixin looks for the class otherwise and puts a warning into the log of everybody who does not have the mod it belongs to. */
	public static boolean isThere(String target) {
		return target.startsWith("net.minecraft.") || target.startsWith("com.mojang.")
				|| Choice.class.getClassLoader().getResource(target.replace('.', '/') + ".class") != null;
	}

	/** @param name of a mixin, below this package */
	public static boolean isDoneByOthers(String name, Predicate<String> isLoaded) {
		return OTHERS.entrySet().stream()
				.anyMatch(other -> other.getValue().stream().anyMatch(name::startsWith) && isLoaded.test(other.getKey()));
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public void acceptTargets(Set<String> own, Set<String> others) {}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String name, ClassNode target, String mixin, IMixinInfo info) {}

	@Override
	public void postApply(String name, ClassNode target, String mixin, IMixinInfo info) {
		ForeignMixins.await(target);
	}
}
