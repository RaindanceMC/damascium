package de.raindancer118.damascium.paper;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.bootstrap.PluginProviderContext;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.util.List;
import org.bukkit.plugin.java.JavaPlugin;

/** Only here Paper takes commands, whoever comes later is ignored without a word. */
public final class DamasciumBootstrap implements PluginBootstrap {
	private DamasciumPlugin created;

	@Override
	public void bootstrap(BootstrapContext context) {
		context.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> event.registrar()
				.register(DamasciumCommand.create(() -> created), "Distant land for players with Damascium", List.of()));
	}

	@Override
	public JavaPlugin createPlugin(PluginProviderContext context) {
		created = new DamasciumPlugin();
		return created;
	}
}
