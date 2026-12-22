package de.raindancer118.damascium.duel.check;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** The checks cost more than what they check, so they are only there if somebody wants them. */
public final class Asked implements IMixinConfigPlugin {
	@Override
	public void onLoad(String mixinPackage) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String target, String mixin) {
		return Boolean.getBoolean("duel.check");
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
