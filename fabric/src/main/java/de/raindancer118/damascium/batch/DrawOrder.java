package de.raindancer118.damascium.batch;

import java.util.ArrayList;
import java.util.List;

/**
 * Sorts draws into batches of the same type, which are drawn one after the other. What one thing draws stays in the order it
 * was drawn in, because layers on top of each other share the same depth and the last one wins. The same goes for everything
 * see-through, whoever draws it. Apart from that the order does not matter: solid surfaces are sorted out by depth.
 *
 * <p>So each draw joins the first batch of its type that does not come before the ones it has to follow. If there is none, a solid
 * one gets a new batch as early as possible, so that whatever this thing draws next still finds the others behind it. One that
 * blends goes to the end, over everything solid.
 */
final class DrawOrder<T> {
	private final List<T> types = new ArrayList<>();
	/** Batches the next draw must not come before: the last one of this thing, and the last one that blends. -1 if there is none. */
	private int ofThing = -1;
	private int blended = -1;
	private boolean isNew;

	/** From now on another entity or block draws. */
	void next() {
		ofThing = -1;
	}

	/** Which batch to draw to. If it {@link #isNew}, all from there on have moved up by one. */
	int pick(T type, boolean blends, boolean joins) {
		int last = blends ? Math.max(ofThing, blended) : ofThing;
		int at = joins ? Math.max(last, 0) : types.size();
		while (at < types.size() && types.get(at) != type) {
			at++;
		}
		isNew = at == types.size();
		if (isNew) {
			at = blends ? types.size() : last + 1;
			types.add(at, type);
			if (blended >= at) {
				blended++;
			}
		}
		ofThing = at;
		if (blends) {
			blended = at;
		}
		return at;
	}

	/** Whether the last draw got a batch of its own. */
	boolean isNew() {
		return isNew;
	}

	T type(int batch) {
		return types.get(batch);
	}

	int size() {
		return types.size();
	}

	void clear() {
		types.clear();
		ofThing = -1;
		blended = -1;
	}
}
