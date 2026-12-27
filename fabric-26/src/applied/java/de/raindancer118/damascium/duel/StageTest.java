package de.raindancer118.damascium.duel;

import static org.junit.jupiter.api.Assertions.assertFalse;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseBox;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.arguments.ValidationWrapper;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.flag.FeatureFlags;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** A command with a mistake would only leave an empty stage, and everybody would be fast there. */
class StageTest {
	@ParameterizedTest
	@ValueSource(strings = {"mobs", "storage", "farm"})
	void minecraftUnderstandsEveryCommand(String name) throws CommandSyntaxException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var dispatcher = new CommandDispatcher<CommandSourceStack>();
		Commands.registerVanillaCommands(dispatcher, Commands.CommandSelection.INTEGRATED, Commands.createValidationContext());
		var parser = ParseBox.fromFullTree(dispatcher);
		var everything = new ParseContext.Simple(PermissionSet.ALL_PERMISSIONS,
				RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY),
				FeatureFlags.REGISTRY.allFlags(), ValidationWrapper.Provider.LAZY);
		var commands = Stage.commands(name, 1300, 986);
		assertFalse(commands.isEmpty());
		for (var command : commands) {
			parser.parse(command, everything).unpack();
		}
	}
}
