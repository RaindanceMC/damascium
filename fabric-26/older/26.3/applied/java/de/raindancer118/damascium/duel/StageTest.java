package de.raindancer118.damascium.duel;

import static org.junit.jupiter.api.Assertions.assertFalse;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import de.raindancer118.damascium.Given;
import net.minecraft.SharedConstants;
import net.minecraft.commands.Commands;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.permissions.PermissionSet;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** A command with a mistake would only leave an empty stage, and everybody would be fast there. */
class StageTest {
	@ParameterizedTest
	@ValueSource(strings = {"mobs", "storage", "farm"})
	void minecraftUnderstandsEveryCommand(String name) throws CommandSyntaxException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var dispatcher = new Commands(Commands.CommandSelection.INTEGRATED, Commands.createValidationContext(Given.registries()))
				.getDispatcher();
		var everything = Commands.createCompilationContext(PermissionSet.ALL_PERMISSIONS);
		var commands = Stage.commands(name, 1300, 986);
		assertFalse(commands.isEmpty());
		for (var command : commands) {
			Commands.validateParseResults(dispatcher.parse(command, everything));
		}
	}
}
