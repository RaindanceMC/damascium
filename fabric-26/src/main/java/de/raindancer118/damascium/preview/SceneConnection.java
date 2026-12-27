package de.raindancer118.damascium.preview;

import com.mojang.authlib.GameProfile;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.ClientClockManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.CacheSlot;
import net.minecraft.client.multiplayer.ClientDebugSubscriber;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.protocol.Packet;
import net.minecraft.util.debug.DebugValueAccess;
import net.minecraft.world.clock.ClockNetworkState;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.scores.Scoreboard;

/**
 * A level and a player need one, even where there is no server. It is never constructed, because the game and other mods take every new
 * connection for the one that the player is on.
 */
final class SceneConnection extends ClientPacketListener {
	private RegistryAccess.Frozen registries;
	private Scoreboard scoreboard;
	private GameProfile profile;
	private ClientClockManager clocks;

	private SceneConnection() {
		super(null, null, null);
		throw new AssertionError();
	}

	static SceneConnection of(RegistryAccess.Frozen registries) {
		try {
			var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
			field.setAccessible(true);
			var connection = (SceneConnection) ((sun.misc.Unsafe) field.get(null)).allocateInstance(SceneConnection.class);
			connection.registries = registries;
			connection.scoreboard = new Scoreboard();
			connection.profile = new GameProfile(new UUID(0, 118), "Damascium");
			connection.clocks = new ClientClockManager();
			return connection;
		} catch (ReflectiveOperationException impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	@Override
	public RegistryAccess.Frozen registryAccess() {
		return registries;
	}

	@Override
	public GameProfile getLocalGameProfile() {
		return profile;
	}

	@Override
	public PlayerInfo getPlayerInfo(UUID id) {
		return null;
	}

	@Override
	public PlayerInfo getPlayerInfo(String name) {
		return null;
	}

	@Override
	public Scoreboard scoreboard() {
		return scoreboard;
	}

	@Override
	public FeatureFlagSet enabledFeatures() {
		return FeatureFlags.DEFAULT_FLAGS;
	}

	@Override
	public ClientLevel getLevel() {
		return Minecraft.getInstance().level;
	}

	void setTime(ClientLevel level, long time) {
		level.dimensionType().defaultClock()
				.ifPresent(clock -> clocks.handleUpdates(0, Map.of(clock, new ClockNetworkState(time, 0, 0))));
	}

	@Override
	public ClientClockManager clockManager() {
		return clocks;
	}

	/** Whoever waits for the ground below the player waits for that of the world. Up to 26.1.2 nobody asks. */
	public Runnable getPlayerCompiledSectionCallback() {
		return null;
	}

	@Override
	public DebugValueAccess createDebugValueAccess() {
		return new ClientDebugSubscriber(this, Minecraft.getInstance().getDebugOverlay()).createDebugValueAccess(getLevel());
	}

	@Override
	public void registerForCleaning(CacheSlot<?, ?> slot) {}

	@Override
	public void send(Packet<?> packet) {}
}
