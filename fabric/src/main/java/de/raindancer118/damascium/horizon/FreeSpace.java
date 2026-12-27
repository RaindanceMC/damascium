package de.raindancer118.damascium.horizon;

import java.io.IOException;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.LongSupplier;

/** How many bytes are free on the disk with this folder. If nobody can tell, as many as one likes. */
final class FreeSpace implements LongSupplier {
	private final Path folder;
	/** To find it takes a hundred times as long as to ask it. */
	private FileStore disk;

	/** @param folder has to exist once somebody asks */
	FreeSpace(Path folder) {
		this.folder = folder;
	}

	@Override
	public synchronized long getAsLong() {
		try {
			if (disk == null) {
				disk = Files.getFileStore(folder);
			}
			// Some file systems do not know their size and say 0 to everything
			return disk.getTotalSpace() == 0 ? Long.MAX_VALUE : disk.getUsableSpace();
		} catch (IOException unknown) {
			return Long.MAX_VALUE;
		}
	}
}
