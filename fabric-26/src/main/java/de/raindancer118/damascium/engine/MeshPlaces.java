package de.raindancer118.damascium.engine;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import de.raindancer118.damascium.vulkan.ComputeDevice;
import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * Tells the shaders of a pack where the mesh stands that a face of far terrain belongs to. A draw could say that as well, but not for a
 * pixel that only knows the number of its face. See docs/proof/far.md, 5.
 */
final class MeshPlaces {
	/** Three for the corner, and what {@link FarTerrain#list} says about it. */
	private static final int NUMBERS = 4;
	private static final int USAGE = GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER;

	private final GpuDevice device;
	private final Uploads uploads;
	/** The number of a mesh for each block of faces. */
	private final GrowingBuffer owners;
	private GpuBuffer places;
	private int[] numbers = new int[NUMBERS << 10];
	/** What {@link #places} does not know yet. */
	private int changedFrom = Integer.MAX_VALUE;
	private int changedTo;
	private final ArrayDeque<Integer> free = new ArrayDeque<>();
	private int meshes;

	MeshPlaces(GpuDevice device, Uploads uploads, int mostEntries) {
		this.device = device;
		this.uploads = uploads;
		owners = new GrowingBuffer("Damascium far owners", device, null, bytes(mostEntries), USAGE);
	}

	private static long bytes(int entries) {
		return (long) entries / Quads.BLOCK * Integer.BYTES;
	}

	/**
	 * Everything that was sent before has to be there already.
	 * @return false if there is no memory left
	 */
	boolean grow(int entries) {
		return owners.grow(bytes(entries));
	}

	/** @return the number of a mesh that has these entries from now on, whole blocks of them */
	int add(int first, int count) {
		int id = free.isEmpty() ? meshes++ : free.pop();
		if (numbers.length < meshes * NUMBERS) {
			numbers = Arrays.copyOf(numbers, 2 * numbers.length);
		}
		var all = new int[count / Quads.BLOCK];
		Arrays.fill(all, id);
		uploads.add(all, 0, all.length, owners.get(), bytes(first));
		return id;
	}

	void remove(int id) {
		free.push(id);
	}

	/** Before each draw, but it only costs something if anything is new. */
	void put(int id, int x, int y, int z, int about) {
		int at = id * NUMBERS;
		if (numbers[at] != x || numbers[at + 1] != y || numbers[at + 2] != z || numbers[at + 3] != about) {
			numbers[at] = x;
			numbers[at + 1] = y;
			numbers[at + 2] = z;
			numbers[at + 3] = about;
			changedFrom = Math.min(changedFrom, at);
			changedTo = Math.max(changedTo, at + NUMBERS);
		}
	}

	/** Hands everything new to the uploads. */
	void send() {
		long bytes = (long) numbers.length * Integer.BYTES;
		if (places == null || places.size() < bytes) {
			var larger = ComputeDevice.buffer(device, "Damascium far places", USAGE | GpuBuffer.USAGE_COPY_DST, bytes);
			if (places != null) {
				uploads.flush();
				places.close();
			}
			places = larger;
			sendAll();
		}
		if (changedFrom < changedTo) {
			uploads.add(numbers, changedFrom, changedTo - changedFrom, places, (long) changedFrom * Integer.BYTES);
			changedFrom = Integer.MAX_VALUE;
			changedTo = 0;
		}
	}

	/** What was sent so far may be lost. */
	void sendAll() {
		changedFrom = 0;
		changedTo = numbers.length;
	}

	GpuBuffer owners() {
		return owners.get();
	}

	GpuBuffer places() {
		return places;
	}

	void close() {
		owners.close();
	}

	long bytes() {
		return owners.bytes() + (places == null ? 0 : places.size());
	}
}
