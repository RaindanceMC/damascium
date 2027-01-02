package de.raindancer118.damascium.paper;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import de.raindancer118.damascium.horizon.HiddenPlaces.Place;
import de.raindancer118.damascium.sending.SharedEncoder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import java.io.IOException;
import java.util.function.Supplier;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** /damascium, for those who run the server. */
final class DamasciumCommand {
	private static final String NAME = "name";
	private static final String RADIUS = "radius";

	private interface Action {
		void run(CommandContext<CommandSourceStack> context, DamasciumPlugin plugin) throws IOException;
	}

	private final Supplier<DamasciumPlugin> plugin;

	private DamasciumCommand(Supplier<DamasciumPlugin> plugin) {
		this.plugin = plugin;
	}

	/** @param plugin may still be null when this is called */
	static LiteralCommandNode<CommandSourceStack> create(Supplier<DamasciumPlugin> plugin) {
		var command = new DamasciumCommand(plugin);
		return Commands.literal("damascium").requires(source -> source.getSender().hasPermission("damascium.admin"))
				.executes(command.does(DamasciumCommand::status))
				.then(Commands.literal("hide").then(Commands.argument(NAME, StringArgumentType.string()).then(
						Commands.argument(RADIUS, IntegerArgumentType.integer(1, 100_000)).executes(command.does(DamasciumCommand::hide)))))
				.then(Commands.literal("unhide").then(Commands.argument(NAME, StringArgumentType.string()).suggests((context, builder) -> {
					var world = DamasciumPlugin.key(context.getSource().getLocation().getWorld());
					plugin.get().hidden().of(world).places().stream().map(Place::name).map(StringArgumentType::escapeIfRequired)
							.filter(name -> name.startsWith(builder.getRemaining())).forEach(builder::suggest);
					return builder.buildFuture();
				}).executes(command.does(DamasciumCommand::unhide))))
				.then(Commands.literal("hidden").executes(command.does(DamasciumCommand::list)))
				.then(Commands.literal("reload").executes(command.does(DamasciumCommand::reload))).build();
	}

	private Command<CommandSourceStack> does(Action action) {
		return context -> {
			var damascium = plugin.get();
			if (damascium == null || !damascium.isEnabled()) {
				say(context, "Damascium is not running, the log says why.", NamedTextColor.RED);
				return 0;
			}
			try {
				action.run(context, damascium);
				return Command.SINGLE_SUCCESS;
			} catch (IOException failure) {
				damascium.getLogger().log(Level.SEVERE, "A file of Damascium", failure);
				say(context, "That did not work: " + failure.getMessage(), NamedTextColor.RED);
				return 0;
			}
		};
	}

	private static void say(CommandContext<CommandSourceStack> context, String text, NamedTextColor color) {
		context.getSource().getSender().sendMessage(Component.text(text, color));
	}

	private static void say(CommandContext<CommandSourceStack> context, String text) {
		say(context, text, NamedTextColor.GRAY);
	}

	private static void status(CommandContext<CommandSourceStack> context, DamasciumPlugin plugin) {
		say(context, "Players with distant land: " + plugin.players());
		say(context, "Packets that did not have to be compressed again: " + SharedEncoder.hits());
		var worlds = plugin.horizon().describe(land -> (land.isComplete() ? "complete" : "still reading the world") + ", "
				+ land.sentTiles() + " tiles sent");
		worlds.forEach((level, text) -> say(context, level.getWorld().getName() + ": " + text));
		if (worlds.isEmpty()) {
			say(context, "Nobody has asked for a world yet.");
		}
	}

	private static void hide(CommandContext<CommandSourceStack> context, DamasciumPlugin plugin) throws IOException {
		var here = context.getSource().getLocation();
		var place = new Place(StringArgumentType.getString(context, NAME), here.getBlockX(), here.getBlockZ(),
				IntegerArgumentType.getInteger(context, RADIUS));
		plugin.hidden().add(DamasciumPlugin.key(here.getWorld()), place);
		plugin.horizon().rulesChanged();
		say(context, "Hidden from far away: " + text(place) + ". There is a gap in the distant land now.", NamedTextColor.GREEN);
	}

	private static void unhide(CommandContext<CommandSourceStack> context, DamasciumPlugin plugin) throws IOException {
		var name = StringArgumentType.getString(context, NAME);
		if (plugin.hidden().remove(DamasciumPlugin.key(context.getSource().getLocation().getWorld()), name)) {
			plugin.horizon().rulesChanged();
			say(context, name + " can be seen from far away again.", NamedTextColor.GREEN);
		} else {
			say(context, "Nothing in this world is hidden as " + name + ".", NamedTextColor.RED);
		}
	}

	private static void list(CommandContext<CommandSourceStack> context, DamasciumPlugin plugin) {
		var places = plugin.hidden().of(DamasciumPlugin.key(context.getSource().getLocation().getWorld())).places();
		if (places.isEmpty()) {
			say(context, "Nothing is hidden in this world.");
		}
		places.forEach(place -> say(context, text(place)));
	}

	private static void reload(CommandContext<CommandSourceStack> context, DamasciumPlugin plugin) throws IOException {
		plugin.reload();
		say(context, "Settings and hidden places are read again.", NamedTextColor.GREEN);
	}

	private static String text(Place place) {
		return "%s, %d blocks around %d %d".formatted(place.name(), place.radius(), place.x(), place.z());
	}
}
