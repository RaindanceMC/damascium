package de.raindancer118.damascium.ui;

import java.util.function.Consumer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

/** The window of the system to choose a text file in. */
final class FileWindow {
	private FileWindow() {}

	/**
	 * It holds up whoever opens it, so it gets a thread of its own.
	 *
	 * @param start the file that is suggested, or a folder with a separator at the end
	 * @param then gets the path on any thread, and nothing at all if the player closes the window
	 */
	static void open(boolean isSaving, String title, String start, Consumer<String> then) {
		Thread.ofPlatform().daemon().name("Damascium file window").start(() -> {
			String chosen;
			try (var stack = MemoryStack.stackPush()) {
				var filter = stack.pointers(stack.UTF8("*.txt"));
				chosen = isSaving ? TinyFileDialogs.tinyfd_saveFileDialog(title, start, filter, null)
						: TinyFileDialogs.tinyfd_openFileDialog(title, start, filter, null, false);
			}
			if (chosen != null) {
				then.accept(chosen);
			}
		});
	}
}
