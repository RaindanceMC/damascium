package de.raindancer118.damascium.paper;

import de.raindancer118.damascium.horizon.HiddenPlaces;
import de.raindancer118.damascium.horizon.HorizonServer;
import de.raindancer118.damascium.sending.SharedEncoder;
import io.netty.buffer.Unpooled;
import io.papermc.crumple.Crumple;
import io.papermc.crumple.compression.CrumpleCompressor;
import io.papermc.crumple.compression.CrumpleCompressorFactory;
import io.papermc.paper.configuration.GlobalConfiguration;
import io.papermc.paper.connection.PlayerConnection;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.connection.PluginMessageBridgeImpl;
import io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent;
import io.papermc.paper.network.ChannelInitializeListenerHolder;
import java.io.IOException;
import java.util.logging.Level;
import net.kyori.adventure.key.Key;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.plugin.messaging.PluginMessageRecipient;

/** Gives players with Damascium the distant land of a server with Paper. */
public final class DamasciumPlugin extends JavaPlugin implements Listener, PluginMessageListener, HorizonServer.Rules {
	static final String MAY_SEE = "damascium.distantland";
	private static final String BRAND = "minecraft:brand";
	private static final Key SENDING = Key.key("damascium", "sending");
	/** Damascium asks as soon as the world is there. */
	private static final long PATIENCE_TICKS = 15 * 20;

	private final Introductions introductions = new Introductions();
	private volatile Settings settings;
	private HiddenFile hidden;
	private HorizonServer horizon;

	@Override
	public void onEnable() {
		saveDefaultConfig();
		try {
			load();
		} catch (IOException failure) {
			// Going on would show what somebody wanted to hide
			getLogger().log(Level.SEVERE, "No distant land until this file is right again", failure);
			getServer().getPluginManager().disablePlugin(this);
			return;
		}
		horizon = new HorizonServer(getDataPath().resolve("horizon"), this);
		getServer().getPluginManager().registerEvents(this, this);
		getServer().getMessenger().registerIncomingPluginChannel(this, HorizonServer.QUESTIONS, this);
		getServer().getMessenger().registerOutgoingPluginChannel(this, BRAND);
		if (settings.compressesOnce()) {
			ChannelInitializeListenerHolder.addListener(SENDING, channel -> SharedEncoder.watch(channel, DamasciumPlugin::compressor));
		}
	}

	/** As in {@link net.minecraft.network.Connection}. */
	private static CrumpleCompressor compressor() {
		return ((CrumpleCompressorFactory) Crumple.compress().factory()).create(GlobalConfiguration.get().misc.compressionLevel.or(-1));
	}

	@Override
	public void onDisable() {
		if (ChannelInitializeListenerHolder.hasListener(SENDING)) {
			ChannelInitializeListenerHolder.removeListener(SENDING);
		}
		if (horizon != null) {
			horizon.close();
			horizon = null;
		}
	}

	private void load() throws IOException {
		var places = new HiddenFile(getDataPath().resolve("hidden.yml"));
		reloadConfig();
		settings = Settings.of(getConfig());
		hidden = places;
	}

	/** @throws IOException if a file cannot be read, then everything stays as it was */
	void reload() throws IOException {
		load();
		horizon.rulesChanged();
	}

	HiddenFile hidden() {
		return hidden;
	}

	HorizonServer horizon() {
		return horizon;
	}

	int players() {
		return introductions.players();
	}

	static String key(World world) {
		return world.getKey().toString();
	}

	@Override
	public int reach(ServerLevel level) {
		return reach(level.getWorld());
	}

	private int reach(World world) {
		return settings.reach(world.getName(), key(world));
	}

	@Override
	public HiddenPlaces hidden(ServerLevel level) {
		return hidden.of(key(level.getWorld()));
	}

	@Override
	public long bytesPerSecond() {
		return settings.bytesPerSecond();
	}

	@Override
	public void onPluginMessageReceived(String channel, PlayerConnection connection, byte[] message) {
		if (connection instanceof PlayerGameConnection game) {
			onPluginMessageReceived(channel, game.getPlayer(), message);
		}
	}

	@Override
	public void onPluginMessageReceived(String channel, Player player, byte[] message) {
		introductions.asked(player.getUniqueId());
		if (!player.hasPermission(MAY_SEE)) {
			return;
		}
		try {
			horizon.ask(((CraftPlayer) player).getHandle(), message);
		} catch (RuntimeException nonsense) {
			// Paper would throw the player out
			getLogger().log(Level.FINE, "A question makes no sense", nonsense);
		}
	}

	/** Paper has just told its own name, and the last one counts. */
	@EventHandler
	void onConfigure(AsyncPlayerConnectionConfigureEvent event) {
		var connection = event.getConnection();
		var player = connection.getProfile().getId();
		if (player != null && introductions.begin(player, connection.getClientBrandName())) {
			sendName(connection, MinecraftServer.getServer().getServerModName() + " with " + HorizonServer.NAME);
		}
	}

	private void sendName(PluginMessageRecipient to, String name) {
		var bytes = new FriendlyByteBuf(Unpooled.buffer());
		bytes.writeUtf(name);
		var data = new byte[bytes.readableBytes()];
		bytes.readBytes(data);
		// Nobody listens there as far as Paper knows, and then it sends nothing and does not say so
		boolean isNew = ((PluginMessageBridgeImpl) to).addChannel(BRAND);
		to.sendPluginMessage(this, BRAND, data);
		if (isNew) {
			((PluginMessageBridgeImpl) to).removeChannel(BRAND);
		}
	}

	@EventHandler
	void onJoin(PlayerJoinEvent event) {
		waitForQuestion(event.getPlayer());
	}

	@EventHandler
	void onChangedWorld(PlayerChangedWorldEvent event) {
		waitForQuestion(event.getPlayer());
	}

	/** Under a ceiling nobody asks, so there it does not mean anything. */
	private void waitForQuestion(Player player) {
		if (!introductions.isOpen(player.getUniqueId())) {
			return;
		}
		var world = player.getWorld();
		player.getScheduler().runDelayed(this, task -> {
			if (player.getWorld().equals(world) && !world.hasCeiling() && introductions.takeBack(player.getUniqueId())) {
				sendName(player, MinecraftServer.getServer().getServerModName());
			}
		}, null, PATIENCE_TICKS);
	}

	@EventHandler
	void onQuit(PlayerQuitEvent event) {
		introductions.end(event.getPlayer().getUniqueId());
		horizon.playerLeft(event.getPlayer().getUniqueId());
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	void onUnload(WorldUnloadEvent event) {
		horizon.close(((CraftWorld) event.getWorld()).getHandle());
	}
}
