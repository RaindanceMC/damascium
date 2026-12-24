package de.raindancer118.damascium.batch;

import java.util.ArrayList;
import java.util.List;

/**
 * Sorts draws into batches of the same type, which are drawn one after the other. What one thing draws stays in the order it was drawn in,
 * because layers on top of each other share the same depth and the last one wins. The same goes for everything see-through, whoever draws
 * it. Apart from that the order does not matter, because solid surfaces are sorted out by depth. Lemma 5 of docs/PROOF.md.
 *
 * <p>So each draw joins the first batch of its type that does not come before the ones it has to follow. If there is none, a solid draw
 * gets a new batch as early as possible, so that whatever this thing draws next still finds the others behind it. A draw that blends goes
 * to the end, over everything solid.
 */
final class DrawOrder<T> {
	/** Of each batch, compared by identity. */
	private final List<T> types = new ArrayList<>();
	/**
	 * The batches that the next draw must not come before: the last one of this thing, and the last one that blends. -1 if there is none.
	 */
	private int lastOfThing = -1;
	private int lastBlended = -1;
	private boolean isNew;

	/** Has to be called before the next entity or block entity draws. */
	void next() {
		lastOfThing = -1;
	}

	/**
	 * @param joins whether the draw may share a batch with others at all
	 * @return the index of the batch to draw to. If it {@link #isNew}, all from there on have moved up by one.
	 */
	int pick(T type, boolean blends, boolean joins) {
		int last = blends ? Math.max(lastOfThing, lastBlended) : lastOfThing;
		int index = joins ? Math.max(last, 0) : types.size();
		while (index < types.size() && types.get(index) != type) {
			index++;
		}
		isNew = index == types.size();
		if (isNew) {
			index = blends ? types.size() : last + 1;
			types.add(index, type);
			if (lastBlended >= index) {
				lastBlended++;
			}
		}
		lastOfThing = index;
		if (blends) {
			lastBlended = index;
		}
		return index;
	}

	/** @return whether the last draw got a batch of its own */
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
		lastOfThing = -1;
		lastBlended = -1;
	}
}
