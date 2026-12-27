package de.raindancer118.damascium.ui;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryUtil;

/** The window of the system to choose a text file in. */
final class FileWindow {
	private FileWindow() {}

	/**
	 * Only on the render thread. The game goes on behind it.
	 *
	 * @param title nothing, SDL has its own
	 * @param start the file that is suggested, or a folder with a separator at the end
	 * @param then gets the path on any thread, and nothing at all if the player closes the window
	 */
	static void open(boolean isSaving, String title, String start, Consumer<String> then) {
		// SDL reads the filter until the player has chosen
		var filter = SDL_DialogFileFilter.calloc(1);
		var name = MemoryUtil.memUTF8("*.txt");
		var ending = MemoryUtil.memUTF8("txt");
		filter.name(name).pattern(ending);
		var callback = new SDL_DialogFileCallback() {
			@Override
			public void invoke(long unused, long files, int which) {
				// Null after an error, and an empty list if nothing was chosen
				long first = files == 0 ? 0 : MemoryUtil.memGetAddress(files);
				if (first != 0) {
					then.accept(MemoryUtil.memUTF8(first));
				}
				filter.free();
				MemoryUtil.memFree(name);
				MemoryUtil.memFree(ending);
				// It must not free itself while it runs
				Minecraft.getInstance().execute(this::free);
			}
		};
		long window = Minecraft.getInstance().getWindow().handle();
		if (isSaving) {
			SDLDialog.SDL_ShowSaveFileDialog(callback, 0, window, filter, start);
		} else {
			SDLDialog.SDL_ShowOpenFileDialog(callback, 0, window, filter, start, false);
		}
	}
}
