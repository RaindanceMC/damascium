package other.mixin;

import de.raindancer118.damascium.ForeignMixins;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Does for the toy what Damascium's plugin does for classes of the game. */
public final class Awaiting implements IMixinConfigPlugin {
	@Override
	public void onLoad(String mixinPackage) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String target, String mixin) {
		return true;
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
		ForeignMixins.await(target);
	}
}
