package de.raindancer118.damascium.shading;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.function.BooleanSupplier;

/** -Dduel.rehearse=true prepares two packs in the main menu and then changes between them, and between dimensions, in the world. */
public final class Rehearsal {
	public static final boolean IS_WANTED = Boolean.getBoolean("duel.rehearse");
	private static final List<String> PACKS = List.of("pack.zip", "second.zip");
	private static long start;

	private Rehearsal() {}

	/**
	 * Asked again before each frame of the menu.
	 * @return whether everything is ready
	 */
	public static boolean isDone() {
		if (start == 0) {
			start = System.nanoTime();
			try {
				Files.copy(Shading.folder().resolve(PACKS.getFirst()), Shading.folder().resolve(PACKS.get(1)),
						StandardCopyOption.REPLACE_EXISTING);
				Files.writeString(Shading.folder().resolve(PACKS.get(1) + ".txt"),
						"SHADOW_QUALITY=1\nWATER_REFLECT_QUALITY=0\nBLOCK_REFLECT_QUALITY=0\n");
			} catch (IOException broken) {
				throw new UncheckedIOException(broken);
			}
			Shading.setPrepared(PACKS.get(1), true);
		}
		if (!PACKS.stream().map(Preparation::of).allMatch(progress -> progress != null && progress.stage() != Preparation.Stage.WAITING
				&& progress.stage() != Preparation.Stage.WORKING)) {
			return false;
		}
		System.out.println("DUEL packs prepared %.2f s after the title: %s".formatted((System.nanoTime() - start) / 1e9,
				PACKS.stream().map(Preparation::of).toList()));
		return true;
	}

	/** @return what to wait for, the pack with this number */
	public static BooleanSupplier select(int number) {
		Shading.select(PACKS.get(number));
		return () -> Shading.isOn() && !Shading.isLoading();
	}
}
