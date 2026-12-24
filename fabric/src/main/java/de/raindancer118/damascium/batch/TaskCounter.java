package de.raindancer118.damascium.batch;

/**
 * Counts the tasks that the client has done between its ticks, for example with what the server sent. After each of them a block may look
 * different, see {@link StaticBlockEntities#beginFrame}.
 */
public final class TaskCounter {
	/** Only for the render thread. */
	public static int count;

	private TaskCounter() {}
}
