package de.raindancer118.damascium.mixin;

import de.raindancer118.damascium.Settings;
import de.raindancer118.damascium.platform.Platform;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Leaves out what another mod does already. For comparisons, -Ddamascium.off=memory,ui.TitleScreen leaves out mixins by the
 * beginning of their name below this package. Players have switches for whole parts in the settings.
 */
public final class Choice implements IMixinConfigPlugin {
	/** Which mod does which parts already. */
	private static final Map<String, List<String>> OTHERS = Map.of(
		"ferritecore", List.of("memory."),
		"immediatelyfast", List.of("batch."),
		"iris", List.of("shading."),
		"modernfix", List.of("start.BlockStateCache", "start.ClimateList", "start.StructureState", "start.UnihexProvider", "start.WallBlock"),
		"lazydfu", List.of("start.DataFixers"),
		"lithium", List.of("memory.PalettedContainer", "start.ClimateList", "world.ai.", "world.chunk.", "world.entity.", "world.poi.", "world.save."),
		"c2me", List.of("memory.PalettedContainer", "start.ClimateList"),
		"scalablelux", List.of("world.light."),
		"starlight", List.of("world.light."),
		"neoforge", List.of("world.entity.SolidEntitiesMixin"));
	private static final Map<String, Predicate<Settings>> SWITCHES = Map.of("memory.", settings -> settings.memory, "batch.", settings -> settings.batching);
	private static final List<String> OFF = List.of(System.getProperty("damascium.off", "").split(","));
	private static final int BASE = Choice.class.getPackageName().length() + 1;

	@Override
	public void onLoad(String mixinPackage) {
	}

	@Override
	public boolean shouldApplyMixin(String target, String mixin) {
		var name = mixin.substring(BASE);
		return OFF.stream().noneMatch(off -> !off.isBlank() && name.startsWith(off))
			&& SWITCHES.entrySet().stream().noneMatch(entry -> name.startsWith(entry.getKey()) && !entry.getValue().test(Settings.get()))
			&& OTHERS.entrySet().stream().noneMatch(other -> Platform.isLoaded(other.getKey()) && other.getValue().stream().anyMatch(name::startsWith));
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public void acceptTargets(Set<String> own, Set<String> others) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String name, ClassNode target, String mixin, IMixinInfo info) {
	}

	@Override
	public void postApply(String name, ClassNode target, String mixin, IMixinInfo info) {
	}
}
